#!/usr/bin/env python3
"""JWT/RBAC integration checks for a disposable FUTA stack with seed data."""

import argparse
import json
import os
import unittest
from urllib.error import HTTPError
from urllib.parse import quote
from urllib.request import Request, urlopen


class JwtSecurityTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.admin = cls.login("admin", "FUTA_TEST_ADMIN_PASSWORD")
        cls.owner = cls.login("member1", "FUTA_TEST_MEMBER1_PASSWORD")
        cls.other = cls.login("member2", "FUTA_TEST_MEMBER2_PASSWORD")
        cls.assigned = cls.login("driver1", "FUTA_TEST_DRIVER_PASSWORD")
        cls.unassigned = cls.login("driver3", "FUTA_TEST_DRIVER_PASSWORD")

    @classmethod
    def login(cls, username, password_variable):
        status, _, payload = cls.request(
            cls.gateway, "/auth/login", method="POST",
            body={"username": username, "password": os.environ[password_variable]},
        )
        if status != 200 or not payload.get("success"):
            raise AssertionError(f"Seed login for {username} failed (HTTP {status}).")
        return payload["data"]

    @staticmethod
    def request(base, path, *, method="GET", token=None, body=None, headers=None):
        headers = dict(headers or {})
        data = None
        if token is not None:
            headers["Authorization"] = f"Bearer {token}"
        if body is not None:
            headers["Content-Type"] = "application/json"
            data = json.dumps(body).encode()
        request = Request(base + path, data=data, headers=headers, method=method)
        try:
            response = urlopen(request, timeout=15)
        except HTTPError as error:
            response = error
        with response:
            raw = response.read()
            payload = json.loads(raw) if raw and "json" in response.headers.get("Content-Type", "") else {}
            return response.status, response.headers, payload

    def expect(self, status, base, path, **kwargs):
        actual, headers, payload = self.request(base, path, **kwargs)
        self.assertEqual(actual, status, f"{kwargs.get('method', 'GET')} {base}{path}")
        return headers, payload

    @staticmethod
    def access(session):
        return session["accessToken"]

    @classmethod
    def booking_targets(cls):
        return [(cls.gateway, ""), (cls.booking, "/api")]

    @classmethod
    def transport_targets(cls):
        return [(cls.gateway, ""), (cls.transport, "/api/transport-service")]

    def test_public_catalog_and_protected_management(self):
        for base, prefix in self.transport_targets():
            with self.subTest(base=base):
                self.expect(200, base, prefix + "/trips")
                path = prefix + "/trips/management"
                self.expect(401, base, path)
                self.expect(401, base, path, token="invalid")
                self.expect(403, base, path, token=self.access(self.owner))
                self.expect(200, base, path, token=self.access(self.admin))
                self.expect(401, base, prefix + "/stations/segments")
                self.expect(200, base, prefix + "/stations/segments", token=self.access(self.admin))
        for base, prefix in self.booking_targets():
            self.expect(200, base, prefix + "/bookings/catalog/stations")

    def test_auth_account_apis_and_refresh_logout(self):
        for base, prefix in [(self.gateway, ""), (self.auth, "/api")]:
            self.expect(401, base, prefix + "/auth/logout", method="POST")
            self.expect(401, base, prefix + "/user/profile", token="invalid")
            _, profile = self.expect(200, base, prefix + "/user/profile", token=self.access(self.other))
            self.assertEqual(profile["data"]["id"], self.other["userId"])

        self.expect(401, self.gateway, "/logout", method="POST")
        self.expect(401, self.booking, "/logout", method="POST")
        self.expect(401, self.transport, "/api/transport-service/logout", method="POST")

        refresh = {"refreshToken": self.other["refreshToken"]}
        _, payload = self.expect(200, self.gateway, "/auth/refresh-token", method="POST", body=refresh)
        renewed = payload["data"]
        self.expect(401, self.gateway, "/auth/refresh-token", method="POST", body=refresh)
        self.expect(200, self.gateway, "/tickets/my", token=self.access(renewed))
        self.expect(200, self.gateway, "/auth/logout", method="POST", token=self.access(renewed))
        self.expect(401, self.gateway, "/auth/refresh-token", method="POST",
                    body={"refreshToken": renewed["refreshToken"]})

    def test_booking_checks_role_and_ticket_owner(self):
        for base, prefix in self.booking_targets():
            with self.subTest(base=base):
                path = prefix + "/tickets/my"
                self.expect(401, base, path)
                self.expect(401, base, path, token="invalid")
                self.expect(403, base, path, token=self.access(self.admin))
                _, owned = self.expect(200, base, path, token=self.access(self.owner))
                self.assertTrue(owned["data"], "Seed tickets must belong to member1.")
                code = quote(owned["data"][0]["code"], safe="")
                detail = prefix + "/tickets/" + code
                self.expect(200, base, detail, token=self.access(self.owner))
                _, error = self.expect(404, base, detail, token=self.access(self.other))
                self.assertEqual(error["code"], "TICKET_NOT_FOUND")

    def test_booking_checks_driver_assignment(self):
        for base, prefix in self.booking_targets():
            with self.subTest(base=base):
                path = prefix + "/driver/trips/SEED-01"
                _, passengers = self.expect(200, base, path + "/passengers", token=self.access(self.assigned))
                self.assertTrue(passengers["data"], "Seed trip needs a paid ticket.")
                self.expect(200, base, path + "/passengers", token=self.access(self.admin))
                self.expect(403, base, path + "/passengers", token=self.access(self.owner))
                self.expect(401, base, path + "/passengers")
                self.expect(401, base, path + "/passengers", token="invalid")
                _, error = self.expect(403, base, path + "/check-in", method="POST",
                                       token=self.access(self.unassigned), body={})
                self.assertEqual(error["message"], "Bạn không được phân công phụ trách chuyến xe SEED-01!")

    def test_driver_can_check_in_only_a_ticket_for_the_assigned_trip(self):
        base, path = self.gateway, "/driver/trips/SEED-01"
        driver = self.access(self.assigned)
        _, owned = self.expect(200, base, "/tickets/my", token=self.access(self.owner))
        other_code = next(ticket["code"] for ticket in owned["data"] if ticket["tripCode"] != "SEED-01")
        _, error = self.expect(400, base, path + "/tickets/" + quote(other_code, safe=""), token=driver)
        self.assertEqual(error["message"], "Vé không thuộc chuyến này!")
        _, passengers = self.expect(200, base, path + "/passengers", token=driver)
        code = next(passenger["ticketCode"] for passenger in passengers["data"] if not passenger["boarded"])
        _, checked_in = self.expect(200, base, path + "/check-in", method="POST",
                                    token=driver, body={"ticketCode": code})
        self.assertTrue(checked_in["success"])
        toggle = path + "/passengers/" + quote(code, safe="") + "/toggle"
        _, reverted = self.expect(200, base, toggle, method="POST", token=self.access(self.admin))
        self.assertFalse(reverted["data"]["boarded"])

    def test_transport_checks_driver_assignment(self):
        for base, prefix in self.transport_targets():
            with self.subTest(base=base):
                path = prefix + "/driver/trips/SEED-01/status?status=RUNNING"
                self.expect(401, base, path, method="PUT")
                self.expect(403, base, path, method="PUT", token=self.access(self.owner))
                _, error = self.expect(403, base, path, method="PUT", token=self.access(self.unassigned))
                self.assertEqual(error["errorCode"], "COMMON_REQUEST_FAILED")
                self.assertEqual(error["detail"], "Không thể xử lý yêu cầu.")

    def test_driver_cannot_change_phone_used_for_assignment(self):
        _, own = self.expect(200, self.auth, "/api/user/profile", token=self.access(self.unassigned))
        _, other = self.expect(200, self.auth, "/api/user/profile", token=self.access(self.assigned))
        profile = {name: own["data"][name] for name in ("fullName", "email", "phoneNumber")}
        self.expect(200, self.auth, "/api/user/profile", method="PUT",
                    token=self.access(self.unassigned), body=profile)
        profile["phoneNumber"] = other["data"]["phoneNumber"]
        self.expect(400, self.auth, "/api/user/profile", method="PUT",
                    token=self.access(self.unassigned), body=profile)

    def test_cors_and_webhook(self):
        origin = "http://localhost:5173"
        headers, _ = self.expect(200, self.gateway, "/auth/logout", method="OPTIONS", headers={
            "Origin": origin,
            "Access-Control-Request-Method": "POST",
            "Access-Control-Request-Headers": "authorization,content-type",
        })
        self.assertEqual(headers.get("Access-Control-Allow-Origin"), origin)
        for base, path in [
            (self.gateway, "/bookings/payments/payos/webhook"),
            (self.booking, "/api/bookings/payments/payos/webhook"),
            (self.booking, "/payos/webhook"),
        ]:
            self.expect(204, base, path, method="POST", body={"signature": "invalid"})
            self.expect(401, base, path, method="GET")

    def test_internal_api_requires_its_key_and_is_blocked_at_gateway(self):
        path = "/internal/bookings/booked-counts"
        params = {"method": "POST", "body": ["SEED-01"]}
        self.expect(403, self.booking, path, **params)
        self.expect(403, self.booking, path, token=self.access(self.admin), **params)
        self.expect(403, self.booking, path, headers={"X-Internal-Key": "invalid"}, **params)
        headers = {"X-Internal-Key": os.environ["BOOKING_INTERNAL_KEY"]}
        self.expect(200, self.booking, path, headers=headers, **params)
        self.expect(403, self.gateway, path, headers=headers, token=self.access(self.admin), **params)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for service, port in [("gateway", 8080), ("auth", 5001), ("booking", 8082), ("transport", 8081)]:
        parser.add_argument(f"--{service}", default=f"http://127.0.0.1:{port}")
    for service, base_url in vars(parser.parse_args()).items():
        setattr(JwtSecurityTests, service, base_url.rstrip("/"))
    unittest.main(argv=[__file__], verbosity=2)

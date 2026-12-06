package com.futabus.gateway;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.springframework.http.HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN;
import static org.springframework.http.HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.HttpHeaders.ORIGIN;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayApplicationTests {
    private static final String SECRET = UUID.randomUUID().toString();
    private static final HttpServer UPSTREAM = startUpstream();

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) {
        registry.add("AUTH_JWT_SECRET", () -> SECRET);
        for (String service : List.of("AUTH", "TRANSPORT", "BOOKING")) {
            registry.add(service + "_SERVICE_URL", () -> url(UPSTREAM.getAddress().getPort()));
        }
    }

    @AfterAll
    static void stopUpstream() {
        UPSTREAM.stop(0);
    }

    @Test
    void permitsOnlyEstablishedAnonymousRoutesAndMethods() {
        var client = client();
        client.get().uri("/trips").exchange().expectStatus().isOk()
                .expectHeader().valueEquals("X-Test-Upstream-Path", "/api/transport-service/trips");
        client.get().uri("/bookings/catalog/trips").exchange().expectStatus().isOk();
        client.post().uri("/auth/login").exchange().expectStatus().isOk();
        client.post().uri("/auth/refresh-token").exchange().expectStatus().isOk();
        client.post().uri("/bookings/payments/payos/webhook").exchange().expectStatus().isOk();
        client.post().uri("/auth/logout").exchange().expectStatus().isUnauthorized();
        client.post().uri("/logout").exchange().expectStatus().isUnauthorized();
        client.get().uri("/trips/management").exchange().expectStatus().isUnauthorized();
        client.get().uri("/stations/segments").exchange().expectStatus().isUnauthorized();
        client.get().uri("/bookings/payments/payos/webhook").exchange().expectStatus().isUnauthorized();
        client.post().uri("/bookings/payments/unlisted").exchange().expectStatus().isUnauthorized();
        client.post().uri("/internal/bookings/booked-counts").exchange().expectStatus().isForbidden();
    }

    @Test
    void checksJwtAndForwardsTheOriginalBearerToken() throws JOSEException {
        var client = client();
        String member = bearer("Member", SECRET);
        String admin = bearer(List.of("Admin"), SECRET);
        client.get().uri("/trips/management").header(AUTHORIZATION, member)
                .exchange().expectStatus().isForbidden();
        client.get().uri("/trips/management").header(AUTHORIZATION, bearer("Admin", UUID.randomUUID().toString()))
                .exchange().expectStatus().isUnauthorized();
        client.get().uri("/trips/management").header(AUTHORIZATION, admin)
                .exchange().expectStatus().isOk()
                .expectHeader().valueEquals("X-Test-Upstream-Path", "/api/transport-service/trips/management")
                .expectBody(String.class).isEqualTo(admin);
        client.get().uri("/driver/trips/TRIP-01/passengers").header(AUTHORIZATION, member)
                .exchange().expectStatus().isForbidden();
        client.get().uri("/driver/trips/TRIP-01/passengers").header(AUTHORIZATION, admin)
                .exchange().expectStatus().isOk()
                .expectHeader().valueEquals("X-Test-Upstream-Path", "/api/driver/trips/TRIP-01/passengers");
        client.get().uri("/tickets/my").header(AUTHORIZATION, member).exchange().expectStatus().isOk()
                .expectHeader().valueEquals("X-Test-Upstream-Path", "/api/tickets/my");
    }

    @Test
    void forwardsTransportResourcesWithTheTransportPrefix() throws JOSEException {
        var client = client();
        String admin = bearer("Admin", SECRET);
        for (String path : List.of("/routes", "/routes/1", "/route-stops", "/route-stops/1",
                "/vehicles", "/vehicles/1", "/drivers", "/drivers/1",
                "/trips", "/trips/1", "/trip-drivers", "/trip-drivers/1")) {
            client.get().uri(path).header(AUTHORIZATION, admin)
                    .exchange().expectStatus().isOk()
                    .expectHeader().valueEquals("X-Test-Upstream-Path", "/api/transport-service" + path);
        }
    }

    @Test
    void answersBrowserPreflightBeforeAuthentication() {
        client().options().uri("/auth/logout")
                .header(ORIGIN, "http://localhost:5173")
                .header(ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .exchange().expectStatus().isOk()
                .expectHeader().valueEquals(ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173");
    }

    private WebTestClient client() {
        return WebTestClient.bindToServer().baseUrl(url(port)).build();
    }

    private static String bearer(Object role, String key) throws JOSEException {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer("FutaBusAuthApi")
                .audience("FutaBusClient")
                .subject("42")
                .expirationTime(Date.from(Instant.now().plusSeconds(120)))
                .claim("role", role)
                .build();
        SignedJWT token = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        token.sign(new MACSigner(key));
        return "Bearer " + token.serialize();
    }

    private static HttpServer startUpstream() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                exchange.getResponseHeaders().set("X-Test-Upstream-Path", exchange.getRequestURI().getPath());
                String bearer = exchange.getRequestHeaders().getFirst(AUTHORIZATION);
                byte[] body = (bearer == null ? "" : bearer).getBytes(StandardCharsets.UTF_8);
                try (exchange) {
                    exchange.sendResponseHeaders(200, body.length);
                    exchange.getResponseBody().write(body);
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException("Could not start the test upstream", e);
        }
    }

    private static String url(int port) {
        return "http://127.0.0.1:" + port;
    }
}

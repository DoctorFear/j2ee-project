package com.futa.booking.service;

import com.futa.booking.client.PayOSClient;
import com.futa.booking.client.TransportClient;
import com.futa.booking.dto.Journey;
import com.futa.booking.entity.PaymentMethod;
import com.futa.booking.exception.BusinessException;
import com.futa.booking.repository.BookingRepository;
import com.futa.booking.repository.MailOutboxRepository;
import com.futa.booking.repository.PaymentRepository;
import com.futa.booking.repository.RefundRepository;
import com.futa.booking.repository.SeatReservationRepository;
import com.futa.booking.repository.TicketRepository;
import com.futa.booking.repository.TicketTripStatusRepository;
import com.futa.booking.scheduler.BookingJobs;
import com.futa.booking.seed.DatabaseSeeder;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import vn.payos.crypto.CryptoProviderImpl;
import vn.payos.model.webhooks.WebhookData;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=${FUTA_BOOKING_TEST_DB_URL:jdbc:h2:mem:ticket_methods;MODE=MySQL;DB_CLOSE_DELAY=-1}",
    "spring.datasource.username=${FUTA_BOOKING_TEST_DB_USER:sa}",
    "spring.datasource.password=${FUTA_BOOKING_TEST_DB_PASSWORD:}",
    "booking.seed.enabled=false",
    "booking.payos.client-id=test-client",
    "booking.payos.api-key=test-api",
    "booking.internal-key=booking-test-key",
    "booking.jwt-issuer=test-issuer",
    "booking.jwt-audience=test-audience"
})
class TicketApiTests {
    private static final String JWT_SECRET = UUID.randomUUID().toString();
    private static final String CHECKSUM_KEY = UUID.randomUUID().toString();
    private static final long AMOUNT = 250000;

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private BookingRepository bookings;

    @Autowired
    private BookingService bookingService;

    @Autowired
    private RefundRepository refunds;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private PaymentRepository payments;

    @Autowired
    private MailOutboxRepository outbox;

    @Autowired
    private SeatReservationRepository reservations;

    @Autowired
    private TicketRepository tickets;

    @Autowired
    private TicketTripStatusRepository tripStatuses;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private RefundService refundService;

    @MockitoSpyBean
    private CatalogService catalog;

    @MockitoBean
    private BookingJobs jobs;

    @MockitoSpyBean
    private PayOSClient payOS;

    @MockitoSpyBean
    private TransportClient transport;

    @MockitoSpyBean
    private InventoryService inventory;

    private final HttpClient client = HttpClient.newHttpClient();
    private String token;

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) {
        registry.add("booking.jwt-secret", () -> JWT_SECRET);
        registry.add("booking.payos.checksum-key", () -> CHECKSUM_KEY);
    }

    @BeforeEach
    void setUp() throws Exception {
        String userId = UUID.randomUUID().toString();
        token = signedToken(userId, "Member");

        var trip = mockBookableTrip("TRIP-" + userId);
        doReturn(List.of(trip)).when(catalog).all();
        doReturn(trip.vehicle().seats()).when(catalog).currentSeatLayout(any());
        doReturn(trip.stops().stream().map(this::transportStop).toList())
            .when(transport).list("route-stops?routeId=1");
        exposeStations(null);
        exposeTripStatus("SCHEDULED");
        doReturn(new PayOSClient.PayLink("https://example.test/checkout", "test-qr"))
            .when(payOS).create(any(), anyLong());
    }

    private Journey mockBookableTrip(String tripCode) {
        var trip = new Journey(
            tripCode, "Tuyến kiểm thử", Instant.now().plusSeconds(21600), Instant.now().plusSeconds(25200),
            "SCHEDULED", "OPEN", BigDecimal.valueOf(AMOUNT),
            List.of(
                new Journey.Stop("ORIGIN", 1, BigDecimal.ZERO, 0, true, true, false, null),
                new Journey.Stop("MIDDLE", 2, BigDecimal.ONE, 30, true, true, true, null),
                new Journey.Stop("DESTINATION", 3, BigDecimal.TEN, 60, true, false, true, null)),
            List.of(), new Journey.Vehicle("BUS", "Xe kiểm thử", List.of(
                new Journey.Seat("A01", "A", 1, "front"),
                new Journey.Seat("A02", "A", 1, "front"))),
            List.of(), List.of(), true, null, null);
        doReturn(trip).when(catalog).get(tripCode);
        return trip;
    }

    private String signedToken(String userId, String role) throws Exception {
        var claims = new JWTClaimsSet.Builder().subject(userId).claim("role", role)
            .issuer("test-issuer").audience("test-audience")
            .expirationTime(Date.from(Instant.now().plusSeconds(300))).build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(JWT_SECRET));
        return jwt.serialize();
    }

    @Test
    void returnsPayOSAfterSignedCallbackAndPreservesItOnRetry() throws Exception {
        String bookingPath = startPayment();
        confirmPayOS(bookingId(bookingPath));
        request("POST", bookingPath + "/simulate-pay", "", true, 200);
        assertPaidTicket(bookingPath, PaymentMethod.PAYOS);
    }

    @ParameterizedTest
    @CsvSource({
        "CANCELLED, TRIP_CANCELLED",
        "COMPLETED, TRIP_COMPLETED",
        "SCHEDULED, TRIP_NOT_DISPATCHABLE"
    })
    void rejectsCheckoutAndRecordsProviderPaymentForUnavailableTripAsReview(String tripStatus, String errorCode)
        throws Exception {
        String path = startPayment();
        String bookingId = bookingId(path);
        String withoutPayment = holdSeats(List.of("A02"));
        exposeTrip(tripStatus, false);

        for (String endpoint : List.of(path + "/pay", path + "/simulate-pay", withoutPayment + "/pay")) {
            var reply = send("POST", endpoint, "", token, null);
            assertThat(reply.statusCode()).isEqualTo(409);
            assertThat(mapper.readTree(reply.body()).path("code").asText()).isEqualTo(errorCode);
        }
        assertThat(payments.findByBookingId(bookingId(withoutPayment))).isEmpty();
        assertThat(payments.findByBookingId(bookingId).orElseThrow().getStatus()).isEqualTo("PENDING");
        assertThat(reservations.findByBookingId(bookingId)).hasSize(1)
            .allSatisfy(seat -> assertThat(seat.getStatus()).isEqualTo("HELD"));

        confirmPayOS(bookingId);
        confirmPayOS(bookingId);
        assertThat(request("GET", path, "", true, 200).path("status").asText()).isEqualTo("PAYMENT_REVIEW");
        assertThat(payments.findByBookingId(bookingId).orElseThrow().getStatus()).isEqualTo("REVIEW_REQUIRED");
        assertThat(reservations.findByBookingId(bookingId)).isEmpty();
        assertThat(tickets.findByBookingId(bookingId)).isEmpty();
        assertThat(outbox.existsById(bookingId)).isFalse();
    }

    @Test
    void rejectsChangedSeatLayoutAndRecordsCapturedPaymentForReview() throws Exception {
        String path = startPayment(List.of("A02"));
        String id = bookingId(path);
        var layout = catalog.all().getFirst().vehicle().seats();
        doReturn(List.of(layout.getFirst())).when(catalog).currentSeatLayout(any());

        for (String endpoint : List.of(path + "/pay", path + "/simulate-pay")) {
            var reply = send("POST", endpoint, "", token, null);
            assertThat(reply.statusCode()).isEqualTo(409);
            assertThat(mapper.readTree(reply.body()).path("code").asText()).isEqualTo("SEAT_LAYOUT_CHANGED");
        }
        assertThat(payments.findByBookingId(id).orElseThrow().getStatus()).isEqualTo("PENDING");
        assertThat(reservations.findByBookingId(id)).hasSize(1);
        confirmPayOS(id);
        assertThat(payments.findByBookingId(id).orElseThrow().getStatus()).isEqualTo("REVIEW_REQUIRED");
        assertThat(request("GET", path, "", true, 200).path("status").asText()).isEqualTo("PAYMENT_REVIEW");
        assertThat(tickets.findByBookingId(id)).isEmpty();
        assertThat(reservations.findByBookingId(id)).isEmpty();
        assertThat(outbox.existsById(id)).isFalse();
    }

    @ParameterizedTest
    @CsvSource({
        "DEPARTED, PICKUP_PASSED",
        "ORIGIN, INVALID_SEGMENT",
        "DESTINATION, INVALID_SEGMENT"
    })
    void rejectsCheckoutForUnavailableSegmentAndRecordsCapturedPaymentForReview(String change, String errorCode)
        throws Exception {
        String path = startPayment();
        String id = bookingId(path);
        String withoutPayment = holdSeats(List.of("A02"));
        if ("DEPARTED".equals(change)) {
            exposeRunningTrip();
        } else {
            exposeStations(change);
        }

        for (String endpoint : List.of(path + "/pay", path + "/simulate-pay", withoutPayment + "/pay")) {
            var reply = send("POST", endpoint, "", token, null);
            assertThat(reply.statusCode()).isEqualTo(409);
            assertThat(mapper.readTree(reply.body()).path("code").asText()).isEqualTo(errorCode);
        }
        assertThat(payments.findByBookingId(bookingId(withoutPayment))).isEmpty();
        assertThat(payments.findByBookingId(id).orElseThrow().getStatus()).isEqualTo("PENDING");
        assertThat(reservations.findByBookingId(id)).hasSize(1)
            .allSatisfy(seat -> assertThat(seat.getStatus()).isEqualTo("HELD"));
        assertThat(tickets.findByBookingId(id)).isEmpty();
        assertThat(outbox.existsById(id)).isFalse();

        confirmPayOS(id);
        confirmPayOS(id);
        assertThat(request("GET", path, "", true, 200).path("status").asText()).isEqualTo("PAYMENT_REVIEW");
        assertThat(payments.findByBookingId(id).orElseThrow().getStatus()).isEqualTo("REVIEW_REQUIRED");
        assertThat(reservations.findByBookingId(id)).isEmpty();
        assertThat(tickets.findByBookingId(id)).isEmpty();
        assertThat(outbox.existsById(id)).isFalse();
    }

    @Test
    void allowsHeldBookingForLaterPickupWhenTripHasDepartedAndOtherStationIsInactive() throws Exception {
        var body = (tools.jackson.databind.node.ObjectNode) mapper.readTree(holdBody(List.of("A01")));
        body.put("originId", "MIDDLE");
        var held = request("POST", "/api/bookings/hold", body.toString(), true, 200);
        String path = "/api/bookings/" + held.path("id").asText();
        exposeRunningTrip();
        exposeStations("ORIGIN");

        openUnconfiguredCheckout(path);
        request("POST", path + "/simulate-pay", "", true, 200);
        assertThat(request("GET", path, "", true, 200).path("status").asText()).isEqualTo("PAID");
        assertThat(payments.findByBookingId(bookingId(path)).orElseThrow().getStatus()).isEqualTo("SUCCESS");
        assertThat(tickets.findByBookingId(bookingId(path))).hasSize(1);
    }

    @Test
    void sellsSegmentEndingAtSecondVisitToTheSameStation() throws Exception {
        var departure = Instant.now().plusSeconds(7200).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        var stops = List.of(
            new Journey.Stop("ORIGIN", 1, BigDecimal.ZERO, 0, true, true, false, null),
            new Journey.Stop("MIDDLE", 2, BigDecimal.ONE, 30, true, true, true, null),
            new Journey.Stop("ORIGIN", 3, BigDecimal.TEN, 60, true, false, true, null));
        String path = holdLoopSegment(departure, stops, "MIDDLE", "ORIGIN");

        openUnconfiguredCheckout(path);
        request("POST", path + "/simulate-pay", "", true, 200);
        var ticket = request("GET", "/api/tickets/my", "", true, 200).get(0);
        assertThat(Instant.parse(ticket.path("pickupAt").asText())).isEqualTo(departure.plusSeconds(1800));
        assertThat(Instant.parse(ticket.path("arrivalAt").asText())).isEqualTo(departure.plusSeconds(3600));
        assertThat(ticket.path("pickupStopOrder").asInt()).isEqualTo(2);
        assertThat(ticket.path("dropOffStopOrder").asInt()).isEqualTo(3);

        String internalPath = "/internal/trips/" + catalog.all().getFirst().code() + "/stop-counts";
        var stopCounts = request("GET", internalPath, "", false, 200, "booking-test-key");
        assertThat(stopCounts.size()).isEqualTo(2);
        assertThat(stopCounts.get(0).path("stopOrder").asInt()).isEqualTo(2);
        assertThat(stopCounts.get(0).path("pickupCount").asInt()).isEqualTo(1);
        assertThat(stopCounts.get(1).path("stopOrder").asInt()).isEqualTo(3);
        assertThat(stopCounts.get(1).path("dropOffCount").asInt()).isEqualTo(1);
    }

    @Test
    void usesNextFuturePickupButDoesNotMoveItAfterHolding() throws Exception {
        var departure = Instant.now().minusSeconds(60).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        var stops = List.of(
            new Journey.Stop("ORIGIN", 1, BigDecimal.ZERO, 0, true, true, false, null),
            new Journey.Stop("ORIGIN", 2, BigDecimal.ONE, 30, true, true, false, null),
            new Journey.Stop("ORIGIN", 3, BigDecimal.valueOf(2), 60, true, true, false, null),
            new Journey.Stop("DESTINATION", 4, BigDecimal.TEN, 90, true, false, true, null));
        String path = holdLoopSegment(departure, stops, "ORIGIN", "DESTINATION");
        assertThat(bookings.findById(bookingId(path)).orElseThrow().getPickupAt())
            .isEqualTo(departure.plusSeconds(1800));
        openUnconfiguredCheckout(path);

        exposeRunningTrip(Instant.now().minusSeconds(1860));
        var reply = send("POST", path + "/simulate-pay", "", token, null);
        assertThat(reply.statusCode()).isEqualTo(409);
        assertThat(mapper.readTree(reply.body()).path("code").asText()).isEqualTo("PICKUP_PASSED");
        assertThat(tickets.findByBookingId(bookingId(path))).isEmpty();
    }

    private String holdLoopSegment(Instant departure, List<Journey.Stop> stops, String origin, String destination)
        throws Exception {
        var original = catalog.all().getFirst();
        var loop = new Journey(original.code(), original.routeName(), departure, departure.plusSeconds(5400),
            original.status(), original.saleStatus(), original.ticketPrice(), stops, original.stations(),
            original.vehicle(), original.soldSeats(), original.heldSeats(), true, null, null);
        doReturn(loop).when(catalog).get(loop.code());
        doReturn(List.of(loop)).when(catalog).all();
        doReturn(stops.stream().map(this::transportStop).toList()).when(transport).list("route-stops?routeId=1");
        exposeStations(null);
        var body = (tools.jackson.databind.node.ObjectNode) mapper.readTree(holdBody(List.of("A01")));
        body.put("originId", origin).put("destinationId", destination);
        var held = request("POST", "/api/bookings/hold", body.toString(), true, 200);
        return "/api/bookings/" + held.path("id").asText();
    }

    @Test
    void retriesProviderConfirmationWhenTransportRecovers() throws Exception {
        String path = startPayment();
        unavailableTransport();

        confirmPayOS(bookingId(path), 503);
        assertThat(payments.findByBookingId(bookingId(path)).orElseThrow().getStatus()).isEqualTo("PENDING");
        assertThat(request("GET", "/api/tickets/my", "", true, 200)).isEmpty();

        exposeTripStatus("SCHEDULED");
        confirmPayOS(bookingId(path));
        assertPaidTicket(path, PaymentMethod.PAYOS);
    }

    @Test
    void cancellationGuardCountsHeldAndPaidSeatsThroughInternalApi() throws Exception {
        String path = "/internal/bookings/has-reservations?tripCode=" + catalog.all().getFirst().code();
        request("POST", path, "", false, 403);
        assertThat(request("POST", path, "", false, 200, "booking-test-key").booleanValue()).isFalse();

        String held = startPayment();
        assertThat(request("POST", path, "", false, 200, "booking-test-key").booleanValue()).isTrue();
        request("DELETE", held + "/hold", "", true, 200);
        assertThat(request("POST", path, "", false, 200, "booking-test-key").booleanValue()).isFalse();

        String paid = startSimulatedPayment();
        request("POST", paid + "/simulate-pay", "", true, 200);
        assertThat(request("POST", path, "", false, 200, "booking-test-key").booleanValue()).isTrue();
    }

    @Test
    void onlyOneConcurrentRequestCanHoldTheSameSeat() throws Exception {
        var replies = concurrentRequests(6, index -> "/api/bookings/hold", index -> holdBody(List.of("A01")));

        assertThat(replies).extracting(HttpResponse::statusCode)
            .containsExactlyInAnyOrder(200, 409, 409, 409, 409, 409);
        for (var reply : replies) {
            if (reply.statusCode() == 409) {
                assertThat(mapper.readTree(reply.body()).path("code").asText()).isEqualTo("SEAT_UNAVAILABLE");
            }
        }
        assertThat(reservations.findByTripCode(catalog.all().getFirst().code())).hasSize(1);
    }

    @Test
    void concurrentRequestsForDifferentSeatsBothSucceed() throws Exception {
        var replies = concurrentRequests(2, index -> "/api/bookings/hold",
            index -> holdBody(List.of(index == 0 ? "A01" : "A02")));

        assertThat(replies).extracting(HttpResponse::statusCode).containsOnly(200);
        assertThat(reservations.findByTripCode(catalog.all().getFirst().code()))
            .extracting(seat -> seat.getSeatCode())
            .containsExactlyInAnyOrder("A01", "A02");
    }

    @Test
    void concurrentCheckoutRequestsReturnTheSamePaymentLink() throws Exception {
        String path = holdSeats(List.of("A01"));
        awaitBeforeAcquiringInventoryLock(3);

        var replies = concurrentRequests(3, index -> path + "/pay", index -> "");

        assertThat(replies).extracting(HttpResponse::statusCode).containsOnly(200);
        assertThat(replies).extracting(HttpResponse::body).containsOnly(replies.getFirst().body());
        verify(payOS).create(any(), anyLong());
    }

    @Test
    void missingPayOSKeepsDistinctOrderCodesAcrossConcurrentRetriesOnDifferentTrips() throws Exception {
        var paths = holdSeatsOnDifferentTrips();
        doThrow(new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_NOT_CONFIGURED", "PayOS chưa cấu hình"))
            .when(payOS).create(any(), anyLong());

        var first = concurrentRequests(paths.size(), index -> paths.get(index) + "/pay", index -> "");
        assertThat(first).extracting(HttpResponse::statusCode).containsOnly(503);
        var orderCodes = paths.stream()
            .map(path -> payments.findByBookingId(bookingId(path)).orElseThrow().getRequestId())
            .toList();
        assertThat(orderCodes).doesNotHaveDuplicates();

        var retries = concurrentRequests(paths.size(), index -> paths.get(index) + "/pay", index -> "");
        assertThat(retries).extracting(HttpResponse::statusCode).containsOnly(503);
        for (int index = 0; index < paths.size(); index++) {
            var payment = payments.findByBookingId(bookingId(paths.get(index))).orElseThrow();
            assertThat(payment.getRequestId()).isEqualTo(orderCodes.get(index));
        }

        var confirmations = concurrentRequests(paths.size(), index -> paths.get(index) + "/simulate-pay", index -> "");
        assertThat(confirmations).extracting(HttpResponse::statusCode).containsOnly(200);
        for (String path : paths) {
            assertSimulatedPaymentAndTicket(path);
        }
    }

    @Test
    void duplicateProviderOrderCodesCannotSettleEitherBooking() throws Exception {
        var paths = holdSeatsOnDifferentTrips();
        for (String path : paths) {
            request("POST", path + "/pay", "", true, 200);
        }
        String firstId = bookingId(paths.getFirst());
        var first = payments.findByBookingId(firstId).orElseThrow();
        var second = payments.findByBookingId(bookingId(paths.getLast())).orElseThrow();
        second.setRequestId(first.getRequestId());
        payments.saveAndFlush(second);

        confirmPayOS(firstId);
        paymentService.reconcile(first.getId());
        verify(payOS, never()).getPaymentLinkInformation(anyLong());
        for (String path : paths) {
            String bookingId = bookingId(path);
            assertThat(tickets.findByBookingId(bookingId)).isEmpty();
            assertThat(payments.findByBookingId(bookingId).orElseThrow().getStatus()).isEqualTo("PENDING");
            assertCheckoutBlocksSimulation(path);
            assertThat(tickets.findByBookingId(bookingId)).isEmpty();
        }
    }

    private List<String> holdSeatsOnDifferentTrips() throws Exception {
        var first = catalog.all().getFirst();
        var second = mockBookableTrip("TRIP-" + UUID.randomUUID());
        doReturn(List.of(
            mapper.createObjectNode().put("code", first.code()).put("status", "SCHEDULED").put("routeId", 1).put("dispatchReady", true),
            mapper.createObjectNode().put("code", second.code()).put("status", "SCHEDULED").put("routeId", 1).put("dispatchReady", true)))
            .when(transport).list("trips");
        return List.of(holdSeats(List.of("A01")), holdSeats(second.code(), List.of("A01")));
    }

    private void assertSimulatedPaymentAndTicket(String path) {
        String id = bookingId(path);
        var payment = payments.findByBookingId(id).orElseThrow();
        assertThat(payment.getStatus()).isEqualTo("SUCCESS");
        assertThat(payment.getPaymentMethod()).isEqualTo(PaymentMethod.SIMULATED);
        assertThat(payment.getProviderTxnId()).isEqualTo("SIM-" + id);
        assertThat(tickets.findByBookingId(id)).hasSize(1);
        assertThat(reservations.findByBookingId(id)).hasSize(1)
            .allSatisfy(seat -> assertThat(seat.getStatus()).isEqualTo("SOLD"));
        assertThat(outbox.existsById(id)).isTrue();
    }

    @Test
    void concurrentConfirmationsIssueOneTicketPerSeat() throws Exception {
        String path = startSimulatedPayment(List.of("A01", "A02"));
        awaitBeforeAcquiringInventoryLock(3);

        var replies = concurrentRequests(3, index -> path + "/simulate-pay", index -> "");

        assertThat(replies).extracting(HttpResponse::statusCode).containsOnly(200);
        for (var reply : replies) {
            assertThat(mapper.readTree(reply.body()).path("data").path("status").asText()).isEqualTo("PAID");
        }
        assertThat(request("GET", "/api/tickets/my", "", true, 200)).hasSize(2);
        assertThat(payments.findByBookingId(bookingId(path)).orElseThrow().getStatus()).isEqualTo("SUCCESS");
        assertThat(reservations.findByBookingId(bookingId(path))).hasSize(2)
            .allSatisfy(seat -> assertThat(seat.getStatus()).isEqualTo("SOLD"));
        assertThat(outbox.existsById(bookingId(path))).isTrue();
    }

    @Test
    void onlyOneConcurrentCheckInSucceedsForTheSameTicket() throws Exception {
        String path = startSimulatedPayment();
        request("POST", path + "/simulate-pay", "", true, 200);
        var ticket = tickets.findByBookingId(bookingId(path)).getFirst();
        String checkInPath = "/api/driver/trips/" + ticket.getTripCode() + "/check-in";
        String admin = signedToken("test-admin", "Admin");
        var inputs = List.of(
            Map.of("ticketCode", ticket.getCode()),
            Map.of("qrToken", ticket.getQrToken()),
            Map.of("last4Phone", "0000"),
            Map.of("ticketCode", ticket.getCode())
        );

        var replies = concurrentRequests(inputs.size(), index -> checkInPath,
            index -> mapper.writeValueAsString(inputs.get(index)), admin);

        assertThat(replies).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(200, 400, 400, 400);
        for (var reply : replies) {
            var payload = mapper.readTree(reply.body());
            if (reply.statusCode() == 400) {
                assertThat(payload.path("message").asText()).contains("Vé đã được soát");
            } else {
                assertThat(payload.path("ticketCode").asText()).isEqualTo(ticket.getCode());
            }
        }
        var saved = tickets.findById(ticket.getCode()).orElseThrow();
        assertThat(saved.isBoarded()).isTrue();
        assertThat(saved.getBoardedAt()).isNotNull();
        assertThat(saved.getBoardedBy()).isEqualTo("test-admin");
    }

    @Test
    void concurrentManualTogglesApplyInOrderAndAllowAnotherScan() throws Exception {
        String path = startSimulatedPayment();
        request("POST", path + "/simulate-pay", "", true, 200);
        var ticket = tickets.findByBookingId(bookingId(path)).getFirst();
        String tripPath = "/api/driver/trips/" + ticket.getTripCode();
        String togglePath = tripPath + "/passengers/" + ticket.getCode() + "/toggle";
        String admin = signedToken("test-admin", "Admin");

        var replies = concurrentRequests(2, index -> togglePath, index -> "", admin);

        assertThat(replies).extracting(HttpResponse::statusCode).containsOnly(200);
        assertThat(replies)
            .extracting(reply -> mapper.readTree(reply.body()).path("data").path("boarded").asBoolean())
            .containsExactlyInAnyOrder(true, false);
        var saved = tickets.findById(ticket.getCode()).orElseThrow();
        assertThat(saved.isBoarded()).isFalse();
        assertThat(saved.getBoardedAt()).isNull();
        assertThat(saved.getBoardedBy()).isNull();

        var body = mapper.writeValueAsString(Map.of("ticketCode", ticket.getCode()));
        assertThat(send("POST", tripPath + "/check-in", body, admin, null).statusCode()).isEqualTo(200);
    }

    @Test
    void driverOperationsPreserveTransportUnavailableStatus() throws Exception {
        String path = startSimulatedPayment();
        request("POST", path + "/simulate-pay", "", true, 200);
        var ticket = tickets.findByBookingId(bookingId(path)).getFirst();
        String tripPath = "/api/driver/trips/" + ticket.getTripCode();
        String driver = signedToken("test-driver", "Driver");
        String scan = mapper.writeValueAsString(Map.of("ticketCode", ticket.getCode()));
        doThrow(new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "TRANSPORT_UNAVAILABLE", "Transport stopped"))
            .when(transport).isDriverAssignedToTrip(anyString(), anyString());

        for (var reply : List.of(
                send("GET", tripPath + "/tickets/" + ticket.getCode(), "", driver, null),
                send("POST", tripPath + "/check-in", scan, driver, null),
                send("POST", tripPath + "/passengers/" + ticket.getCode() + "/toggle", "", driver, null))) {
            assertThat(reply.statusCode()).isEqualTo(503);
            assertThat(mapper.readTree(reply.body()).path("code").asText()).isEqualTo("TRANSPORT_UNAVAILABLE");
        }
        assertThat(tickets.findById(ticket.getCode()).orElseThrow().isBoarded()).isFalse();

        doReturn(true).when(transport).isDriverAssignedToTrip(anyString(), anyString());
        assertThat(send("POST", tripPath + "/check-in", scan, driver, null).statusCode()).isEqualTo(200);
    }

    @Test
    void rejectsMalformedPhoneSuffixWithoutBoarding() throws Exception {
        String path = startSimulatedPayment();
        request("POST", path + "/simulate-pay", "", true, 200);
        var ticket = tickets.findByBookingId(bookingId(path)).getFirst();
        String admin = signedToken("test-admin", "Admin");

        for (String suffix : List.of("0", "000", "", "00000", "00A0", "００００")) {
            var result = checkIn(ticket.getTripCode(), Map.of("last4Phone", suffix), admin, 400);
            assertThat(result.path("message").asText()).contains("đúng 4 chữ số");
        }

        assertThat(tickets.findById(ticket.getCode()).orElseThrow().isBoarded()).isFalse();
    }

    @Test
    void requiresAnExplicitTicketWhenPhoneSuffixMatchesSeveralPaidTickets() throws Exception {
        String path = startSimulatedPayment(List.of("A01", "A02"));
        request("POST", path + "/simulate-pay", "", true, 200);
        var orderTickets = tickets.findByBookingId(bookingId(path));
        var first = orderTickets.getFirst();
        var second = orderTickets.getLast();
        String tripCode = first.getTripCode();
        String admin = signedToken("test-admin", "Admin");
        var suffix = Map.of("last4Phone", "0000");

        var ambiguous = checkIn(tripCode, suffix, admin, 400);
        assertThat(ambiguous.path("message").asText()).contains("mã vé đầy đủ hoặc quét QR");
        assertThat(tickets.findByBookingId(bookingId(path)))
            .allSatisfy(ticket -> assertThat(ticket.isBoarded()).isFalse());

        checkIn(tripCode, Map.of("ticketCode", first.getCode()), admin, 200);
        checkIn(tripCode, suffix, admin, 400);
        assertThat(tickets.findById(second.getCode()).orElseThrow().isBoarded()).isFalse();

        var explicit = checkIn(tripCode, Map.of("qrToken", second.getQrToken()), admin, 200);
        assertThat(explicit.path("ticketCode").asText()).isEqualTo(second.getCode());
    }

    @Test
    void boardsTheOnlyPaidTicketThatMatchesThePhoneSuffix() throws Exception {
        String path = startSimulatedPayment(List.of("A01", "A02"));
        request("POST", path + "/simulate-pay", "", true, 200);
        var orderTickets = tickets.findByBookingId(bookingId(path));
        var cancelled = orderTickets.getFirst();
        var valid = orderTickets.getLast();
        request("POST", "/api/tickets/" + cancelled.getCode() + "/cancel", "", true, 200);
        refundService.process(cancelled.getCode());
        String admin = signedToken("test-admin", "Admin");

        checkIn(valid.getTripCode(), Map.of("last4Phone", "1234"), admin, 400);
        var result = checkIn(valid.getTripCode(), Map.of("last4Phone", "0000"), admin, 200);

        assertThat(result.path("ticketCode").asText()).isEqualTo(valid.getCode());
        assertThat(tickets.findById(cancelled.getCode()).orElseThrow().isBoarded()).isFalse();
        assertThat(tickets.findById(valid.getCode()).orElseThrow().isBoarded()).isTrue();
        checkIn(valid.getTripCode(), Map.of("last4Phone", "0000"), admin, 400);
    }

    private JsonNode checkIn(String tripCode, Map<String, String> input, String bearerToken, int status)
        throws Exception {
        var reply = send("POST", "/api/driver/trips/" + tripCode + "/check-in",
            mapper.writeValueAsString(input), bearerToken, null);
        assertThat(reply.statusCode()).as("Check-in response (%s)", reply.body()).isEqualTo(status);
        return mapper.readTree(reply.body());
    }

    private void awaitBeforeAcquiringInventoryLock(int count) {
        String tripCode = catalog.all().getFirst().code();
        var beforeInventoryLock = new CyclicBarrier(count);
        doAnswer(invocation -> {
            beforeInventoryLock.await(10, TimeUnit.SECONDS);
            return invocation.callRealMethod();
        }).when(inventory).lock(tripCode);
    }

    private List<HttpResponse<String>> concurrentRequests(
        int count, IntFunction<String> path, IntFunction<String> body
    ) throws Exception {
        return concurrentRequests(count, path, body, token);
    }

    private List<HttpResponse<String>> concurrentRequests(
        int count, IntFunction<String> path, IntFunction<String> body, String bearerToken
    ) throws Exception {
        var ready = new CyclicBarrier(count);
        try (var executor = Executors.newFixedThreadPool(count)) {
            var pending = new ArrayList<Future<HttpResponse<String>>>();
            for (int i = 0; i < count; i++) {
                String requestPath = path.apply(i);
                String requestBody = body.apply(i);
                pending.add(executor.submit(() -> {
                    ready.await(10, TimeUnit.SECONDS);
                    return send("POST", requestPath, requestBody, bearerToken, null);
                }));
            }
            var replies = new ArrayList<HttpResponse<String>>();
            for (var future : pending) {
                replies.add(future.get(30, TimeUnit.SECONDS));
            }
            return replies;
        }
    }

    private void confirmPayOS(String bookingId) throws Exception {
        confirmPayOS(bookingId, 204);
    }

    private void confirmPayOS(String bookingId, int status) throws Exception {
        long orderCode = Long.parseLong(payments.findByBookingId(bookingId).orElseThrow().getRequestId());
        var data = mapper.createObjectNode()
            .put("orderCode", orderCode).put("amount", AMOUNT).put("description", "Test booking")
            .put("accountNumber", "0000000000").put("reference", bookingId)
            .put("transactionDateTime", "2026-12-07 08:00:00").put("currency", "VND")
            .put("paymentLinkId", "test-link").put("code", "00").put("desc", "Success");
        var values = new com.fasterxml.jackson.databind.ObjectMapper().readValue(data.toString(), WebhookData.class);
        String signature = new CryptoProviderImpl().createSignatureFromObj(values, CHECKSUM_KEY);
        var callback = mapper.createObjectNode().put("code", "00").put("desc", "Success").put("signature", signature);
        callback.set("data", data);

        request("POST", "/api/bookings/payments/payos/webhook", callback.toString(), false, status);
    }

    @ParameterizedTest
    @CsvSource({"CANCELLED", "EXPIRED"})
    void simulatedPaymentRejectsClosedBookingButPayOSCanStillBeReconciled(String closedStatus) throws Exception {
        String path = startPayment();
        String id = bookingId(path);
        doReturn(false).when(payOS).cancelPaymentLink(anyLong(), anyString());
        if ("CANCELLED".equals(closedStatus)) {
            request("DELETE", path + "/hold", "", true, 200);
        } else {
            var booking = bookings.findById(id).orElseThrow();
            booking.setExpiresAt(Instant.now().minusSeconds(1));
            bookings.saveAndFlush(booking);
            bookingService.expire(id);
        }

        var pending = payments.findByBookingId(id).orElseThrow();
        assertThat(payments.findPayosReconciliationIds(PaymentMethod.SIMULATED)).contains(pending.getId());
        request("POST", path + "/simulate-pay", "", true, 409);
        assertThat(request("GET", path, "", true, 200).path("status").asText()).isEqualTo(closedStatus);
        assertThat(payments.findByBookingId(id).orElseThrow().getStatus()).isEqualTo("PENDING");

        doReturn(new PayOSClient.PaymentInfo("PAID", AMOUNT)).when(payOS).getPaymentLinkInformation(anyLong());
        paymentService.reconcile(pending.getId());
        paymentService.reconcile(pending.getId());
        request("POST", path + "/simulate-pay", "", true, 409);
        assertThat(request("GET", path, "", true, 200).path("status").asText()).isEqualTo("PAYMENT_REVIEW");
        var reviewed = payments.findByBookingId(id).orElseThrow();
        assertThat(reviewed.getStatus()).isEqualTo("REVIEW_REQUIRED");
        assertThat(reviewed.getPaymentMethod()).isEqualTo(PaymentMethod.PAYOS);
        assertThat(reservations.findByBookingId(id)).isEmpty();
        assertThat(tickets.findByBookingId(id)).isEmpty();
        assertThat(outbox.existsById(id)).isFalse();
    }

    @Test
    void simulatedPaymentRejectsOverdueHoldBeforeExpiryJobRuns() throws Exception {
        String path = startSimulatedPayment();
        String id = bookingId(path);
        var booking = bookings.findById(id).orElseThrow();
        booking.setExpiresAt(Instant.now().minusSeconds(1));
        bookings.saveAndFlush(booking);

        request("POST", path + "/simulate-pay", "", true, 409);
        assertThat(bookings.findById(id).orElseThrow().getStatus()).isEqualTo("HELD");
        assertThat(payments.findByBookingId(id).orElseThrow().getStatus()).isEqualTo("PENDING");
        assertThat(tickets.findByBookingId(id)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"PAYMENT_NOT_CONFIGURED, 503, CANCELLED", "PAYOS_REJECTED, 502, PENDING"})
    void keepsTrackingCheckoutOnlyIfProviderCreationMayHaveRun(String code, int status, String afterRelease)
        throws Exception {
        String path = holdSeats(List.of("A01"));
        String id = bookingId(path);
        doThrow(new BusinessException(HttpStatus.valueOf(status), code, "Checkout unavailable"))
            .when(payOS).create(any(), anyLong());
        request("POST", path + "/pay", "", true, status);
        doReturn(false).when(payOS).cancelPaymentLink(anyLong(), anyString());
        request("DELETE", path + "/hold", "", true, 200);

        var payment = payments.findByBookingId(id).orElseThrow();
        assertThat(payment.getPayUrl()).isNull();
        assertThat(payment.getStatus()).isEqualTo(afterRelease);
        assertThat(reservations.findByBookingId(id)).isEmpty();
        if ("PENDING".equals(afterRelease)) {
            doReturn(new PayOSClient.PaymentInfo("CANCELLED", AMOUNT))
                .when(payOS).getPaymentLinkInformation(anyLong());
            paymentService.reconcile(payment.getId());
            assertThat(payments.findByBookingId(id).orElseThrow().getStatus()).isEqualTo("CANCELLED");
        } else {
            verify(payOS, never()).cancelPaymentLink(anyLong(), anyString());
        }
    }

    @Test
    void seedRestartKeepsExistingBoardingAndBackfillsMissingBooking() {
        var template = catalog.all().getFirst();
        var journeys = List.of("01", "09", "17", "11", "12").stream()
            .map(suffix -> seedJourney("SEED-" + suffix, template))
            .toList();
        doReturn(journeys).when(catalog).all();
        doReturn(List.of(mapper.createObjectNode().put("code", "SEED-01"))).when(transport).list("trips");
        newSeeder("6").seed();

        var ticket = tickets.findById("SEED-T01-A01").orElseThrow();
        var boardedAt = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        ticket.setBoarded(true);
        ticket.setBoardedAt(boardedAt);
        ticket.setBoardedBy("driver");
        tickets.saveAndFlush(ticket);
        String missing = "SEED-BOOKING-02";
        tickets.deleteAll(tickets.findByBookingId(missing));
        reservations.deleteAll(reservations.findByBookingId(missing));
        payments.delete(payments.findByBookingId(missing).orElseThrow());
        bookings.deleteById(missing);

        newSeeder("7").seed();

        var preserved = tickets.findById(ticket.getCode()).orElseThrow();
        assertThat(preserved.isBoarded()).isTrue();
        assertThat(preserved.getBoardedAt()).isEqualTo(boardedAt);
        assertThat(preserved.getBoardedBy()).isEqualTo("driver");
        assertThat(preserved.getQrToken()).isEqualTo(ticket.getQrToken());
        assertThat(preserved.getUserId()).isEqualTo("6");
        assertThat(tickets.findByBookingId(missing)).hasSize(1);
        assertThat(bookings.findByIdStartingWith("SEED-")).hasSize(5);
    }

    @Test
    void datedDemoBookingsKeepSeatsAndBoardingAcrossRestarts() {
        var template = catalog.all().getFirst();
        var seedTrips = new java.util.ArrayList<>(List.of("01", "09", "17", "11", "12").stream()
                .map(suffix -> seedJourney("SEED-" + suffix, template))
                .toList());
        Instant future = Instant.now().plusSeconds(86400);
        Instant past = Instant.now().minusSeconds(2 * 86400);
        var dateFormat = java.time.format.DateTimeFormatter.BASIC_ISO_DATE;
        var zone = java.time.ZoneId.of("Asia/Ho_Chi_Minh");
        String futureCode = dateFormat.format(future.atZone(zone).toLocalDate()) + "-BD-DI";
        String pastCode = dateFormat.format(past.atZone(zone).toLocalDate()) + "-CT-VE";
        String timetableFutureCode = dateFormat.format(future.atZone(zone).toLocalDate()) + "-BD1-DI";
        String timetablePastCode = dateFormat.format(past.atZone(zone).toLocalDate()) + "-CT2-VE";
        seedTrips.add(datedJourney("DEMO-" + futureCode, template, future, "SCHEDULED", true));
        seedTrips.add(datedJourney("DEMO-" + pastCode, template, past, "COMPLETED", false));
        seedTrips.add(datedJourney("FUTA-" + timetableFutureCode, template, future, "SCHEDULED", true));
        seedTrips.add(datedJourney("FUTA-" + timetablePastCode, template, past, "COMPLETED", false));
        doReturn(seedTrips).when(catalog).all();
        Instant published = Instant.now().minusSeconds(7200).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        doReturn(List.of(mapper.createObjectNode().put("code", "SEED-01"),
                mapper.createObjectNode().put("code", "FUTA-" + timetableFutureCode)
                        .put("publishedAt", LocalDateTime.ofInstant(published, zone).toString())))
                .when(transport).list("trips");
        newSeeder("6").seed();

        var upcoming = bookings.findById("DEMO-BOOKING-" + futureCode + "-1").orElseThrow();
        assertThat(upcoming.getFare()).isEqualByComparingTo("385000");
        assertThat(upcoming.getCreatedAt()).isBefore(Instant.now());
        assertThat(reservations.findByBookingId(upcoming.getId()))
                .isNotEmpty().allMatch(seat -> "SOLD".equals(seat.getStatus()));
        var historicalTicket = tickets.findByBookingId("DEMO-BOOKING-" + pastCode + "-1").getFirst();
        assertThat(historicalTicket.isBoarded()).isTrue();
        assertThat(historicalTicket.getBoardedAt()).isBefore(Instant.now());
        var timetableUpcoming = bookings.findById("FUTA-BOOKING-" + timetableFutureCode + "-1").orElseThrow();
        assertThat(timetableUpcoming.getTripCode()).isEqualTo("FUTA-" + timetableFutureCode);
        assertThat(timetableUpcoming.getCreatedAt()).isAfterOrEqualTo(published);
        assertThat(reservations.findByBookingId(timetableUpcoming.getId()))
                .isNotEmpty().allMatch(seat -> "SOLD".equals(seat.getStatus()));
        assertThat(reservations.findByTripCode("FUTA-" + timetablePastCode))
                .hasSizeGreaterThanOrEqualTo(template.vehicle().seats().size() / 2);
        var timetableHistoricalTicket = tickets.findByBookingId("FUTA-BOOKING-" + timetablePastCode + "-1").getFirst();
        assertThat(timetableHistoricalTicket.isBoarded()).isTrue();
        var before = bookings.findByIdStartingWith("DEMO-BOOKING-");
        var timetableBefore = bookings.findByIdStartingWith("FUTA-BOOKING-");

        newSeeder("7").seed();

        assertThat(bookings.findByIdStartingWith("DEMO-BOOKING-")).hasSameSizeAs(before);
        var after = tickets.findById(historicalTicket.getCode()).orElseThrow();
        assertThat(after.getQrToken()).isEqualTo(historicalTicket.getQrToken());
        assertThat(after.getBoardedAt()).isEqualTo(historicalTicket.getBoardedAt());
        assertThat(after.getUserId()).isEqualTo("6");
        assertThat(bookings.findByIdStartingWith("FUTA-BOOKING-")).hasSameSizeAs(timetableBefore);
        var timetableAfter = tickets.findById(timetableHistoricalTicket.getCode()).orElseThrow();
        assertThat(timetableAfter.getQrToken()).isEqualTo(timetableHistoricalTicket.getQrToken());
        assertThat(timetableAfter.getBoardedAt()).isEqualTo(timetableHistoricalTicket.getBoardedAt());
        assertThat(timetableAfter.getUserId()).isEqualTo("6");
    }

    private Journey datedJourney(String code, Journey template, Instant departure, String status, boolean bookable) {
        Journey journey = seedJourney(code, template);
        return new Journey(code, journey.routeName(), departure, departure.plusSeconds(3600), status,
                bookable ? "OPEN" : "CLOSED", BigDecimal.valueOf(385000), journey.stops(), journey.stations(),
                journey.vehicle(), List.of(), List.of(), bookable, null, null);
    }

    private DatabaseSeeder newSeeder(String userId) {
        var seeder = new DatabaseSeeder(
            transport, catalog, bookings, tickets, payments, reservations, refunds, inventory,
            transactionManager, mapper);
        ReflectionTestUtils.setField(seeder, "userId", userId);
        ReflectionTestUtils.setField(seeder, "name", "Test Seed");
        ReflectionTestUtils.setField(seeder, "phone", "0900000000");
        ReflectionTestUtils.setField(seeder, "email", "seed@example.test");
        return seeder;
    }

    private Journey seedJourney(String code, Journey template) {
        var stops = java.util.stream.IntStream.rangeClosed(1, 8)
            .mapToObj(order -> new Journey.Stop(
                "STOP-" + order, order, BigDecimal.valueOf(order), order * 5, true, true, true, null))
            .toList();
        var seats = java.util.stream.IntStream.rangeClosed(1, 16)
            .boxed()
            .flatMap(number -> java.util.stream.Stream.of("A", "B")
                .map(deck -> new Journey.Seat(deck + "%02d".formatted(number), deck, 1, "front")))
            .toList();
        return new Journey(
            code, template.routeName(), template.departureAt(), template.arrivalAt(), "SCHEDULED", "OPEN",
            template.ticketPrice(), stops, List.of(), new Journey.Vehicle("BUS", "Xe kiểm thử", seats),
            List.of(), List.of(), true, null, null);
    }

    @Test
    void blocksSimulationAfterOpeningPayosCheckoutAndAcceptsProviderPayment() throws Exception {
        String path = startPayment();
        assertCheckoutBlocksSimulation(path);
        assertThat(tickets.findByBookingId(bookingId(path))).isEmpty();

        confirmPayOS(bookingId(path));
        assertPaidTicket(path, PaymentMethod.PAYOS);
    }

    @Test
    void blocksSimulationWhenPayosMightHaveOpenedCheckoutWithoutReturningLink() throws Exception {
        String path = holdSeats(List.of("A01"));
        doThrow(new BusinessException(HttpStatus.BAD_GATEWAY, "PAYOS_REJECTED", "PayOS chưa phản hồi"))
            .when(payOS).create(any(), anyLong());
        request("POST", path + "/pay", "", true, 502);

        assertCheckoutBlocksSimulation(path);
        assertThat(reservations.findByBookingId(bookingId(path))).hasSize(1);
        assertThat(tickets.findByBookingId(bookingId(path))).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"WEBHOOK", "POLL"})
    void routesLegacySimulatedPaymentWithPayosCheckoutToReview(String confirmation) throws Exception {
        String path = startSimulatedPayment();
        String id = bookingId(path);
        request("POST", path + "/simulate-pay", "", true, 200);
        var legacy = payments.findByBookingId(id).orElseThrow();
        legacy.setPayUrl("https://example.test/old-checkout");
        payments.saveAndFlush(legacy);
        assertThat(payments.findPayosReconciliationIds(PaymentMethod.SIMULATED)).contains(legacy.getId());

        var issued = tickets.findByBookingId(id).getFirst();
        String ticketPath = "/api/tickets/" + issued.getCode();
        request("POST", ticketPath + "/cancel", "", true, 200);
        refundService.process(issued.getCode());
        assertThat(request("GET", ticketPath + "/refund", "", true, 200)
            .path("status").asText()).isEqualTo("REVIEW_REQUIRED");

        if ("WEBHOOK".equals(confirmation)) {
            confirmPayOS(id);
        } else {
            doReturn(new PayOSClient.PaymentInfo("PAID", AMOUNT)).when(payOS).getPaymentLinkInformation(anyLong());
            paymentService.reconcile(legacy.getId());
        }
        confirmPayOS(id);
        var payment = payments.findByBookingId(id).orElseThrow();
        assertThat(payment.getStatus()).isEqualTo("REVIEW_REQUIRED");
        assertThat(payment.getPaymentMethod()).isEqualTo(PaymentMethod.PAYOS);
        assertThat(payment.getProviderTxnId()).doesNotStartWith("SIM-");
        assertThat(payments.findPayosReconciliationIds(PaymentMethod.SIMULATED)).doesNotContain(legacy.getId());
        assertThat(request("GET", path, "", true, 200).path("status").asText()).isEqualTo("PAID");
        assertThat(tickets.findByBookingId(id)).extracting(ticket -> ticket.getCode()).containsExactly(issued.getCode());
        assertThat(reservations.findByBookingId(id)).hasSize(1)
            .allSatisfy(seat -> assertThat(seat.getStatus()).isEqualTo("SOLD"));
    }

    @Test
    void recordsLegacyPayosReceiptEvenAfterSimulatedRefund() throws Exception {
        String path = startSimulatedPayment();
        String id = bookingId(path);
        request("POST", path + "/simulate-pay", "", true, 200);
        var issued = tickets.findByBookingId(id).getFirst();
        String ticketPath = "/api/tickets/" + issued.getCode();
        request("POST", ticketPath + "/cancel", "", true, 200);
        refundService.process(issued.getCode());
        assertThat(reservations.findByBookingId(id)).isEmpty();

        confirmPayOS(id);
        var payment = payments.findByBookingId(id).orElseThrow();
        assertThat(payment.getStatus()).isEqualTo("REVIEW_REQUIRED");
        assertThat(payment.getPaymentMethod()).isEqualTo(PaymentMethod.PAYOS);
        assertThat(tickets.findByBookingId(id)).hasSize(1)
            .allSatisfy(ticket -> assertThat(ticket.getStatus()).isEqualTo("CANCELLED"));
        assertThat(reservations.findByBookingId(id)).isEmpty();
    }

    private void assertCheckoutBlocksSimulation(String path) throws Exception {
        var result = send("POST", path + "/simulate-pay", "", token, null);
        assertThat(result.statusCode()).isEqualTo(409);
        assertThat(mapper.readTree(result.body()).path("code").asText()).isEqualTo("PAYOS_CHECKOUT_STARTED");
    }

    @Test
    void returnsPayOSAfterReconciliation() throws Exception {
        String bookingPath = startPayment();
        doReturn(new PayOSClient.PaymentInfo("PAID", AMOUNT)).when(payOS).getPaymentLinkInformation(anyLong());
        paymentService.reconcile("PAY-" + bookingPath.substring(bookingPath.lastIndexOf('/') + 1));
        assertPaidTicket(bookingPath, PaymentMethod.PAYOS);
    }

    @Test
    void returnsSimulatedForSimulatedPaymentAndUnknownWithoutPayment() throws Exception {
        String bookingPath = startSimulatedPayment();
        request("POST", bookingPath + "/simulate-pay", "", true, 200);
        assertPaidTicket(bookingPath, PaymentMethod.SIMULATED);

        payments.deleteById("PAY-" + bookingPath.substring(bookingPath.lastIndexOf('/') + 1));
        assertPaidTicket(bookingPath, PaymentMethod.UNKNOWN);
    }

    @Test
    void keepsPayOSTicketAndSoldSeatWhenRefundNeedsReview() throws Exception {
        String bookingPath = startPayment();
        String bookingId = bookingId(bookingPath);
        confirmPayOS(bookingId);

        var ticket = request("GET", "/api/tickets/my", "", true, 200).get(0);
        assertThat(ticket.path("paymentMethod").asText()).isEqualTo("PAYOS");
        String code = ticket.path("code").asText();
        String path = "/api/tickets/" + code;
        assertThat(request("POST", path + "/cancel", "", true, 200).path("status").asText())
            .isEqualTo("PENDING");
        refundService.process(code);

        var refund = request("GET", path + "/refund", "", true, 200);
        assertThat(refund.path("status").asText()).isEqualTo("REVIEW_REQUIRED");
        assertThat(refund.path("providerTxnId").isNull()).isTrue();
        assertThat(request("GET", path, "", true, 200).path("status").asText()).isEqualTo("PAID");
        assertThat(reservations.findByBookingIdAndSeatCodeAndStatus(bookingId, "A01", "SOLD")).isPresent();
        assertThat(payments.findByBookingId(bookingId).orElseThrow().getStatus()).isEqualTo("SUCCESS");
        request("GET", path + "/qr", "", true, 200);
        verify(payOS, never()).cancelPaymentLink(anyLong(), anyString());
    }

    @Test
    void simulatedRefundCancelsOnlyItsTicketAndReleasesOnlyItsSeat() throws Exception {
        String bookingPath = startSimulatedPayment(List.of("A01", "A02"));
        String bookingId = bookingId(bookingPath);
        request("POST", bookingPath + "/simulate-pay", "", true, 200);
        var ticketViews = request("GET", "/api/tickets/my", "", true, 200);
        String code = ticketCode(ticketViews, "A01");
        String otherCode = ticketCode(ticketViews, "A02");
        String path = "/api/tickets/" + code;
        String tripCode = catalog.all().getFirst().code();
        String admin = signedToken("test-admin", "Admin");
        checkIn(tripCode, Map.of("ticketCode", code), admin, 200);
        awaitBeforeAcquiringInventoryLock(4);

        var replies = concurrentRequests(4, ignored -> path + "/cancel", ignored -> "");
        assertThat(replies).extracting(HttpResponse::statusCode).containsOnly(200);
        var first = mapper.readTree(replies.getFirst().body()).path("data");
        assertThat(first.path("status").asText()).isEqualTo("PENDING");
        for (var reply : replies) {
            assertThat(mapper.readTree(reply.body()).path("data")).isEqualTo(first);
        }
        doCallRealMethod().when(inventory).lock(tripCode);
        assertThat(reservations.findByBookingId(bookingId)).hasSize(2);

        refundService.process(code);
        refundService.process(code);
        var refund = request("GET", path + "/refund", "", true, 200);
        assertThat(refund.path("status").asText()).isEqualTo("SUCCESS");
        assertThat(refund.path("providerTxnId").isNull()).isTrue();
        assertThat(refund.path("attempts").asInt()).isEqualTo(1);
        assertThat(request("POST", path + "/cancel", "", true, 200)).isEqualTo(refund);
        assertThat(request("GET", path, "", true, 200).path("status").asText()).isEqualTo("CANCELLED");
        request("GET", path + "/qr", "", true, 409);
        request("GET", "/api/tickets/" + otherCode + "/qr", "", true, 200);
        assertThat(reservations.findByBookingId(bookingId))
            .singleElement()
            .satisfies(seat -> {
                assertThat(seat.getSeatCode()).isEqualTo("A02");
                assertThat(seat.getStatus()).isEqualTo("SOLD");
            });
        var cancelled = tickets.findById(code).orElseThrow();
        assertThat(cancelled.isBoarded()).isFalse();
        assertThat(cancelled.getBoardedAt()).isNull();
        assertThat(cancelled.getBoardedBy()).isNull();

        var laterScan = checkIn(tripCode, Map.of("ticketCode", otherCode), admin, 200);
        var summary = send("GET", "/api/driver/trips/" + tripCode + "/summary", "", admin, null);
        assertThat(summary.statusCode()).isEqualTo(200);
        var summaryData = mapper.readTree(summary.body()).path("data");
        for (var result : List.of(laterScan, summaryData)) {
            assertThat(result.path("totalBoarded").asInt()).isEqualTo(1);
            assertThat(result.path("totalPassengers").asInt()).isEqualTo(1);
        }
        verify(payOS, never()).cancelPaymentLink(anyLong(), anyString());
    }

    @Test
    void doesNotCompleteSimulatedRefundWithoutItsSoldSeat() throws Exception {
        String bookingPath = startSimulatedPayment();
        request("POST", bookingPath + "/simulate-pay", "", true, 200);
        String code = request("GET", "/api/tickets/my", "", true, 200).get(0).path("code").asText();
        String path = "/api/tickets/" + code;
        request("POST", path + "/cancel", "", true, 200);
        reservations.deleteAll(reservations.findByBookingId(bookingId(bookingPath)));

        refundService.process(code);
        assertThat(request("GET", path + "/refund", "", true, 200).path("status").asText())
            .isEqualTo("REVIEW_REQUIRED");
        assertThat(request("GET", path, "", true, 200).path("status").asText()).isEqualTo("PAID");
    }

    @Test
    void existingTicketExposesRescheduledEstimatesAlongsideOriginalTimes() throws Exception {
        String bookingPath = startSimulatedPayment();
        request("POST", bookingPath + "/simulate-pay", "", true, 200);
        var original = request("GET", "/api/tickets/my", "", true, 200).get(0);
        var trip = catalog.all().getFirst();
        var departure = trip.departureAt().plusSeconds(3600);
        var arrival = trip.arrivalAt().plusSeconds(5400);
        doReturn(List.of(mapper.createObjectNode()
                .put("code", trip.code())
                .put("status", "SCHEDULED")
                .put("estimatedDepartureAt", departure.toString())
                .put("estimatedArrivalAt", arrival.toString())))
                .when(transport).list("trips");

        var updated = request("GET", "/api/tickets/" + original.path("code").asText(), "", true, 200);
        assertThat(updated.path("pickupAt")).isEqualTo(original.path("pickupAt"));
        assertThat(updated.path("arrivalAt")).isEqualTo(original.path("arrivalAt"));
        assertThat(Instant.parse(updated.path("estimatedPickupAt").asText())).isEqualTo(departure);
        assertThat(Instant.parse(updated.path("estimatedDropOffAt").asText())).isEqualTo(arrival);

        unavailableTransport();
        var offline = request("GET", "/api/tickets/my", "", true, 200).get(0);
        assertThat(offline.path("pickupAt")).isEqualTo(original.path("pickupAt"));
        assertThat(offline.path("estimatedPickupAt").isNull()).isTrue();
    }

    @Test
    void preservesCompletedJourneyWhenTransportStopsAndVerifiesItAgainAfterRecovery() throws Exception {
        String bookingPath = startSimulatedPayment();
        request("POST", bookingPath + "/simulate-pay", "", true, 200);
        var first = request("GET", "/api/tickets/my", "", true, 200).get(0);
        String ticketPath = "/api/tickets/" + first.path("code").asText();
        assertJourney(first, "PAID", "SCHEDULED", true);
        request("GET", ticketPath + "/qr", "", true, 200);

        exposeTripStatus("COMPLETED");
        var completed = request("GET", ticketPath, "", true, 200);
        assertJourney(completed, "COMPLETED", "COMPLETED", true);
        var observedAt = completed.path("tripStatusObservedAt");
        assertThat(observedAt.asText()).isNotBlank();

        unavailableTransport();
        var offlineDetail = request("GET", ticketPath, "", true, 200);
        var offlineList = request("GET", "/api/tickets/my", "", true, 200).get(0);
        for (var ticket : List.of(offlineDetail, offlineList)) {
            assertJourney(ticket, "COMPLETED", "COMPLETED", false);
            assertThat(ticket.path("tripStatusObservedAt")).isEqualTo(observedAt);
        }
        request("GET", ticketPath + "/qr", "", true, 409);
        assertThat(request("GET", bookingPath, "", true, 200).path("status").asText()).isEqualTo("PAID");

        exposeTripStatus("COMPLETED");
        assertJourney(request("GET", ticketPath, "", true, 200), "COMPLETED", "COMPLETED", true);
    }

    @Test
    void reportsUnknownJourneyWhenTransportStopsBeforeTheFirstObservation() throws Exception {
        String bookingPath = startSimulatedPayment();
        request("POST", bookingPath + "/simulate-pay", "", true, 200);
        unavailableTransport();

        var listed = request("GET", "/api/tickets/my", "", true, 200).get(0);
        var detail = request("GET", "/api/tickets/" + listed.path("code").asText(), "", true, 200);
        for (var ticket : List.of(listed, detail)) {
            assertJourney(ticket, "PAID", "UNKNOWN", false);
            assertThat(ticket.path("tripStatusObservedAt").isNull()).isTrue();
        }
    }

    @Test
    void ignoresOlderTripObservationsThatArriveAfterNewerOnes() {
        var code = catalog.all().getFirst().code();
        var newer = Instant.parse("2026-12-07T01:20:00Z");
        tripStatuses.saveObservations(Map.of(code, "COMPLETED"), newer);
        tripStatuses.saveObservations(Map.of(code, "RUNNING"), newer.minusSeconds(10));
        assertThat(tripStatuses.findByTripCodes(java.util.Set.of(code)).get(code))
            .isEqualTo(new TicketTripStatusRepository.Observation(code, "COMPLETED", newer));
    }

    private void exposeTripStatus(String status) {
        exposeTrip(status, true);
    }

    private void exposeTrip(String status, boolean dispatchReady) {
        var trip = mapper.createObjectNode().put("code", catalog.all().getFirst().code()).put("routeId", 1)
            .put("status", status).put("dispatchReady", dispatchReady);
        doReturn(List.of(trip)).when(transport).list("trips");
    }

    private JsonNode transportStop(Journey.Stop stop) {
        return mapper.createObjectNode()
            .put("routeId", 1).put("stationId", stop.stationId()).put("stopOrder", stop.order())
            .put("distanceKm", stop.distanceKm()).put("offsetMinutes", stop.offsetMinutes())
            .put("allowPickup", stop.allowPickup()).put("allowDropOff", stop.allowDropOff());
    }

    private void exposeStations(String inactiveStation) {
        var stations = catalog.all().getFirst().stops().stream()
            .map(Journey.Stop::stationId)
            .distinct()
            .<JsonNode>map(stationId -> mapper.createObjectNode()
                .put("id", stationId).put("status", stationId.equals(inactiveStation)
                    ? "INACTIVE" : "ACTIVE"))
            .toList();
        doReturn(stations).when(transport).list("stations");
    }

    private void exposeRunningTrip() {
        exposeRunningTrip(Instant.now().minusSeconds(60));
    }

    private void exposeRunningTrip(Instant actualDeparture) {
        var departure = LocalDateTime.ofInstant(actualDeparture, ZoneId.of("Asia/Ho_Chi_Minh"));
        var trip = mapper.createObjectNode()
            .put("code", catalog.all().getFirst().code()).put("routeId", 1)
            .put("status", "RUNNING").put("saleStatus", "CLOSED").put("dispatchReady", true)
            .put("actualDepartureAt", departure.toString());
        doReturn(List.of(trip)).when(transport).list("trips");
    }

    private void unavailableTransport() {
        doThrow(new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "TRANSPORT_UNAVAILABLE", "Transport stopped"))
            .when(transport).list("trips");
    }

    private void assertJourney(JsonNode ticket, String status, String tripStatus, boolean verified) {
        assertThat(ticket.path("status").asText()).isEqualTo(status);
        assertThat(ticket.path("paymentStatus").asText()).isEqualTo("SUCCESS");
        assertThat(ticket.path("tripStatus").asText()).isEqualTo(tripStatus);
        assertThat(ticket.path("tripStatusVerified").asBoolean()).isEqualTo(verified);
    }

    private String startPayment() throws Exception {
        return startPayment(List.of("A01"));
    }

    private String startPayment(List<String> seatCodes) throws Exception {
        String bookingPath = holdSeats(seatCodes);
        request("POST", bookingPath + "/pay", "", true, 200);
        assertThat(payments.findByBookingId(bookingId(bookingPath)).orElseThrow().getPaymentMethod())
            .isEqualTo(PaymentMethod.PAYOS);
        return bookingPath;
    }

    private String startSimulatedPayment() throws Exception {
        return startSimulatedPayment(List.of("A01"));
    }

    private String startSimulatedPayment(List<String> seatCodes) throws Exception {
        String path = holdSeats(seatCodes);
        openUnconfiguredCheckout(path);
        return path;
    }

    private void openUnconfiguredCheckout(String path) throws Exception {
        doThrow(new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_NOT_CONFIGURED", "PayOS chưa cấu hình"))
            .when(payOS).create(any(), anyLong());
        request("POST", path + "/pay", "", true, 503);
    }

    private String holdSeats(List<String> seatCodes) throws Exception {
        return holdSeats(catalog.all().getFirst().code(), seatCodes);
    }

    private String holdSeats(String tripCode, List<String> seatCodes) throws Exception {
        String bookingId = request("POST", "/api/bookings/hold", holdBody(tripCode, seatCodes), true, 200)
            .path("id").asText();
        return "/api/bookings/" + bookingId;
    }

    private String holdBody(List<String> seatCodes) {
        return holdBody(catalog.all().getFirst().code(), seatCodes);
    }

    private String holdBody(String tripCode, List<String> seatCodes) {
        var hold = mapper.createObjectNode()
            .put("tripCode", tripCode)
            .put("originId", "ORIGIN").put("destinationId", "DESTINATION")
            .put("name", "Test Passenger").put("phone", "0900000000").put("email", "passenger@example.test");
        var seats = hold.putArray("seatCodes");
        seatCodes.forEach(seats::add);
        return hold.toString();
    }

    private String bookingId(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private String ticketCode(JsonNode tickets, String seatCode) {
        for (var ticket : tickets) {
            if (ticket.path("seatCode").asText().equals(seatCode)) {
                return ticket.path("code").asText();
            }
        }
        throw new AssertionError("Missing ticket for " + seatCode);
    }

    private void assertPaidTicket(String bookingPath, PaymentMethod method) throws Exception {
        assertThat(request("GET", bookingPath, "", true, 200).path("status").asText()).isEqualTo("PAID");
        var tickets = request("GET", "/api/tickets/my", "", true, 200);
        assertThat(tickets.size()).isEqualTo(1);
        var ticket = tickets.get(0);
        assertThat(ticket.path("paymentMethod").asText()).isEqualTo(method.name());
        var detail = request("GET", "/api/tickets/" + ticket.path("code").asText(), "", true, 200);
        assertThat(detail.path("paymentMethod").asText()).isEqualTo(method.name());
    }

    private JsonNode request(String method, String path, String body, boolean member, int status) throws Exception {
        return request(method, path, body, member, status, null);
    }

    private JsonNode request(
        String method, String path, String body, boolean member, int status, String internalKey
    ) throws Exception {
        var reply = send(method, path, body, member ? token : null, internalKey);
        assertThat(reply.statusCode()).as("%s %s (%s)", method, path, reply.body()).isEqualTo(status);
        return reply.body().isEmpty() ? mapper.missingNode() : mapper.readTree(reply.body()).path("data");
    }

    private HttpResponse<String> send(
        String method, String path, String body, String bearerToken, String internalKey
    ) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .timeout(Duration.ofSeconds(20))
            .header("Content-Type", "application/json")
            .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (bearerToken != null) {
            builder.header("Authorization", "Bearer " + bearerToken);
        }
        if (internalKey != null) {
            builder.header("X-Internal-Key", internalKey);
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}

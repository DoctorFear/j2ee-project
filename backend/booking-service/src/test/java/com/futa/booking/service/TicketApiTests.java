package com.futa.booking.service;

import com.futa.booking.client.PayOSClient;
import com.futa.booking.client.TransportClient;
import com.futa.booking.dto.Journey;
import com.futa.booking.entity.PaymentMethod;
import com.futa.booking.exception.BusinessException;
import com.futa.booking.repository.PaymentRepository;
import com.futa.booking.repository.TicketTripStatusRepository;
import com.futa.booking.scheduler.BookingJobs;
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
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import vn.payos.crypto.CryptoProviderImpl;
import vn.payos.model.webhooks.WebhookData;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:ticket_methods;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "booking.seed.enabled=false",
    "booking.payos.client-id=test-client",
    "booking.payos.api-key=test-api",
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
    private PaymentRepository payments;

    @Autowired
    private TicketTripStatusRepository tripStatuses;

    @Autowired
    private PaymentService paymentService;

    @MockitoBean
    private CatalogService catalog;

    @MockitoBean
    private BookingJobs jobs;

    @MockitoSpyBean
    private PayOSClient payOS;

    @MockitoSpyBean
    private TransportClient transport;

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
        var claims = new JWTClaimsSet.Builder().subject(userId).claim("role", "Member")
            .issuer("test-issuer").audience("test-audience")
            .expirationTime(Date.from(Instant.now().plusSeconds(300))).build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(JWT_SECRET));
        token = jwt.serialize();

        String tripCode = "TRIP-" + userId;
        var trip = new Journey(
            tripCode, "Tuyến kiểm thử", Instant.now().plusSeconds(3600), Instant.now().plusSeconds(7200),
            "SCHEDULED", "OPEN", BigDecimal.valueOf(AMOUNT),
            List.of(
                new Journey.Stop("ORIGIN", 1, BigDecimal.ZERO, 0, true, true, false),
                new Journey.Stop("DESTINATION", 2, BigDecimal.TEN, 60, true, false, true)),
            List.of(), new Journey.Vehicle("BUS", "Xe kiểm thử", List.of(new Journey.Seat("A01", "A", 1, "front"))),
            List.of(), List.of(), true);
        when(catalog.get(tripCode)).thenReturn(trip);
        when(catalog.all()).thenReturn(List.of(trip));
        exposeTripStatus("SCHEDULED");
        doReturn(new PayOSClient.PayLink("https://example.test/checkout", "test-qr"))
            .when(payOS).create(any(), anyLong());
    }

    @Test
    void returnsPayOSAfterSignedCallbackAndPreservesItOnRetry() throws Exception {
        String bookingPath = startPayment();
        String bookingId = bookingPath.substring(bookingPath.lastIndexOf('/') + 1);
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

        request("POST", "/api/bookings/payments/payos/webhook", callback.toString(), false, 204);
        request("POST", bookingPath + "/simulate-pay", "", true, 200);
        assertPaidTicket(bookingPath, PaymentMethod.PAYOS);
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
        String bookingPath = startPayment();
        request("POST", bookingPath + "/simulate-pay", "", true, 200);
        assertPaidTicket(bookingPath, PaymentMethod.SIMULATED);

        payments.deleteById("PAY-" + bookingPath.substring(bookingPath.lastIndexOf('/') + 1));
        assertPaidTicket(bookingPath, PaymentMethod.UNKNOWN);
    }

    @Test
    void preservesCompletedJourneyWhenTransportStopsAndVerifiesItAgainAfterRecovery() throws Exception {
        String bookingPath = startPayment();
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
        String bookingPath = startPayment();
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
        var trip = mapper.createObjectNode().put("code", catalog.all().getFirst().code()).put("status", status);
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
        var hold = mapper.createObjectNode()
            .put("tripCode", catalog.all().getFirst().code())
            .put("originId", "ORIGIN").put("destinationId", "DESTINATION")
            .put("name", "Test Passenger").put("phone", "0900000000").put("email", "passenger@example.test");
        hold.putArray("seatCodes").add("A01");
        String bookingId = request("POST", "/api/bookings/hold", hold.toString(), true, 200).path("id").asText();
        String bookingPath = "/api/bookings/" + bookingId;
        request("POST", bookingPath + "/pay", "", true, 200);
        assertThat(payments.findByBookingId(bookingId).orElseThrow().getPaymentMethod()).isEqualTo(PaymentMethod.PAYOS);
        return bookingPath;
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
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("Content-Type", "application/json")
            .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (member) {
            builder.header("Authorization", "Bearer " + token);
        }
        var reply = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(reply.statusCode()).as("%s %s (%s)", method, path, reply.body()).isEqualTo(status);
        return reply.body().isEmpty() ? mapper.missingNode() : mapper.readTree(reply.body()).path("data");
    }
}

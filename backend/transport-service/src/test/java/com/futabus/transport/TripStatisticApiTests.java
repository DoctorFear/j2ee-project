package com.futabus.transport;

import com.futabus.transport.resource.entity.Vehicle;
import com.futabus.transport.resource.enums.ServiceType;
import com.futabus.transport.resource.enums.VehicleStatus;
import com.futabus.transport.resource.repository.VehicleRepository;
import com.futabus.transport.route.entity.Route;
import com.futabus.transport.route.enums.RouteStatus;
import com.futabus.transport.route.repository.RouteRepository;
import com.futabus.transport.statistics.dto.BookingTripSales;
import com.futabus.transport.statistics.entity.TripStatistic;
import com.futabus.transport.statistics.repository.TripStatisticRepository;
import com.futabus.transport.statistics.service.TripStatisticService;
import com.futabus.transport.trip.client.BookingCountsClient;
import com.futabus.transport.trip.entity.Trip;
import com.futabus.transport.trip.enums.SaleStatus;
import com.futabus.transport.trip.enums.TripStatus;
import com.futabus.transport.trip.repository.TripRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class TripStatisticApiTests {
    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Autowired
    WebApplicationContext context;

    @Autowired
    TripStatisticRepository tripStatisticRepository;

    @Autowired
    TripRepository tripRepository;

    @Autowired
    RouteRepository routeRepository;

    @Autowired
    VehicleRepository vehicleRepository;

    @Autowired
    TripStatisticService tripStatisticService;

    @MockitoBean
    BookingCountsClient bookingClient;

    MockMvc mvc;
    Trip trip;
    Route route;
    Vehicle vehicle;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        route = routeRepository.save(Route.builder().code("STATISTIC-TEST-ROUTE").versionNo(1).name("HCM - Da Lat")
                .basePrice(new BigDecimal("250000")).effectiveFromAt(LocalDateTime.of(2026, 10, 22, 0, 0))
                .status(RouteStatus.INACTIVE).build());
        vehicle = vehicleRepository.save(Vehicle.builder().licensePlate("51B-67890").type(ServiceType.SEAT).capacity(45)
                .status(VehicleStatus.INACTIVE).build());
        trip = tripRepository.save(Trip.builder().code("STATISTIC-TEST-TRIP").route(route).vehicle(vehicle)
                .departureAt(LocalDateTime.of(2026, 10, 23, 8, 0)).arrivalAt(LocalDateTime.of(2026, 10, 23, 14, 0))
                .publishedAt(LocalDateTime.of(2026, 10, 22, 8, 0))
                .ticketPrice(new BigDecimal("250000")).capacitySnapshot(45).status(TripStatus.SCHEDULED)
                .saleStatus(SaleStatus.NOT_OPEN).build());
    }

    @AfterEach
    void cleanUp() {
        tripStatisticRepository.deleteById(trip.getId());
        tripRepository.deleteById(trip.getId());
        routeRepository.deleteById(route.getId());
        vehicleRepository.deleteById(vehicle.getId());
    }

    @Test
    void manualEditorRejectsStaleChangesAndReturnsTheSavedRevision() throws Exception {
        String path = "/trip-statistics/" + trip.getId() + "/manual";
        String body = """
                {"expectedRevision":"0","validTicketCount":2,"collectedAmount":500000,"refundedAmount":0}
                """;
        mvc.perform(put(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.revisionToken").value("1"))
                .andExpect(jsonPath("$.data.source").value("MANUAL"));
        mvc.perform(put(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_STATISTIC_STALE"));
        mvc.perform(put(path).contentType(MediaType.APPLICATION_JSON).content(body.replace("\"0\"", "\"1\"")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.revisionToken").value("2"));
    }

    @Test
    void createAndReadUseTripIdAndPreserveTrip() throws Exception {
        mvc.perform(get("/trip-statistics")).andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").isEmpty());

        String location = createStatistic();
        assertEquals("/trip-statistics/" + trip.getId(), location);
        assertTrue(tripStatisticRepository.existsById(trip.getId()));

        mvc.perform(get(location)).andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.tripId").value(trip.getId()))
                .andExpect(jsonPath("$.data.validTicketCount").value(10))
                .andExpect(jsonPath("$.data.collectedAmount").value(2500000))
                .andExpect(jsonPath("$.data.refundedAmount").value(0))
                .andExpect(jsonPath("$.data.updatedAt").isNotEmpty()).andExpect(jsonPath("$.data.trip").doesNotExist());
        mvc.perform(get("/trip-statistics")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].tripId").value(trip.getId()));

        mvc.perform(delete(location)).andExpect(status().isMethodNotAllowed());
        assertTrue(tripStatisticRepository.existsById(trip.getId()));
        assertTrue(tripRepository.existsById(trip.getId()));
    }

    @Test
    void acceptsOnlyNewerRevisionsAndReplacesTheEntireSnapshot() throws Exception {
        String location = createStatistic();
        String revisionTwo = body(trip.getId()).replace("\"sourceRevision\":1", "\"sourceRevision\":2")
                .replace("\"validTicketCount\":10", "\"validTicketCount\":4").replace("2500000", "1000000")
                .replace("\"refundedAmount\":0", "\"refundedAmount\":250000");
        LocalDateTime beforeUpdate = LocalDateTime.now(VIETNAM_ZONE).truncatedTo(ChronoUnit.MICROS);
        MvcResult updated = mvc.perform(post("/trip-statistics").contentType(MediaType.APPLICATION_JSON)
                        .content(revisionTwo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sourceRevision").value(2))
                .andExpect(jsonPath("$.data.refundedAmount").value(250000))
                .andReturn();
        LocalDateTime acceptedAt = assertAuditTimestamp(updated, beforeUpdate);
        for (String stale : List.of(body(trip.getId()), revisionTwo.replace("1000000", "999"))) {
            mvc.perform(post("/trip-statistics").contentType(MediaType.APPLICATION_JSON).content(stale))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.sourceRevision").value(2))
                    .andExpect(jsonPath("$.data.collectedAmount").value(1000000));
        }
        mvc.perform(get(location)).andExpect(status().isOk()).andExpect(jsonPath("$.data.validTicketCount").value(4));
        assertEquals(acceptedAt, tripStatisticRepository.findById(trip.getId()).orElseThrow().getUpdatedAt());
        assertEquals(1, tripStatisticRepository.count());
    }

    @Test
    void filtersByRouteAndInclusiveDepartureDatesAndReportsOccupancy() throws Exception {
        trip.setDepartureAt(LocalDateTime.of(2026, 10, 23, 23, 59, 59));
        trip.setArrivalAt(trip.getDepartureAt().plusHours(6));
        tripRepository.save(trip);
        createStatistic();

        mvc.perform(get("/trip-statistics")
                        .param("routeId", route.getId().toString())
                        .param("fromDate", "2026-10-23")
                        .param("toDate", "2026-10-23"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].tripCode").value(trip.getCode()))
                .andExpect(jsonPath("$.data[0].routeName").value(route.getName()))
                .andExpect(jsonPath("$.data[0].departureAt").value("2026-10-23T23:59:59"))
                .andExpect(jsonPath("$.data[0].capacitySnapshot").value(45))
                .andExpect(jsonPath("$.data[0].occupancyPercent").value(22.22));

        mvc.perform(get("/trip-statistics").param("routeId", "999999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(get("/trip-statistics").param("toDate", "2026-10-22"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(get("/trip-statistics").param("fromDate", "2026-10-24"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(get("/trip-statistics").param("fromDate", "2026-10-24").param("toDate", "2026-10-23"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

        trip.setCapacitySnapshot(2);
        tripRepository.save(trip);
        mvc.perform(get("/trip-statistics/{tripId}", trip.getId()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/trip-statistics")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(post("/trip-statistics").contentType(MediaType.APPLICATION_JSON).content(body(trip.getId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_STATISTIC_CAPACITY_EXCEEDED"));
    }

    @Test
    void rejectsStatisticsForDraftAndAllowsDeletingDraftWithLegacyStatistics() throws Exception {
        trip.setStatus(TripStatus.DRAFT);
        trip.setPublishedAt(null);
        trip = tripRepository.save(trip);
        when(bookingClient.bookedSeats(List.of(trip.getCode()))).thenReturn(Map.of(trip.getCode(), 0));

        mvc.perform(post("/trip-statistics").contentType(MediaType.APPLICATION_JSON).content(body(trip.getId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_STATISTIC_UNPUBLISHED_TRIP"));
        assertFalse(tripStatisticRepository.existsById(trip.getId()));

        tripStatisticRepository.save(TripStatistic.builder()
                .trip(trip)
                .validTicketCount(0)
                .collectedAmount(BigDecimal.ZERO)
                .refundedAmount(BigDecimal.ZERO)
                .sourceRevision(BigInteger.ONE)
                .sourceAsOfAt(trip.getDepartureAt())
                .build());
        mvc.perform(get("/trip-statistics/{tripId}", trip.getId())).andExpect(status().isNotFound());
        mvc.perform(get("/trip-statistics")).andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(delete("/trips/{tripId}", trip.getId())).andExpect(status().isNoContent());
        assertFalse(tripStatisticRepository.existsById(trip.getId()));
        assertFalse(tripRepository.existsById(trip.getId()));
    }

    @Test
    void rejectsSalesAboveCapacityAndRefundsAboveCollections() throws Exception {
        trip.setCapacitySnapshot(2);
        tripRepository.save(trip);
        String valid = body(trip.getId()).replace("\"validTicketCount\":10", "\"validTicketCount\":2");
        mvc.perform(post("/trip-statistics").contentType(MediaType.APPLICATION_JSON).content(valid))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.occupancyPercent").value(100));

        String newer = valid.replace("\"sourceRevision\":1", "\"sourceRevision\":2");
        mvc.perform(post("/trip-statistics").contentType(MediaType.APPLICATION_JSON)
                        .content(newer.replace("\"validTicketCount\":2", "\"validTicketCount\":3")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_STATISTIC_CAPACITY_EXCEEDED"));
        mvc.perform(post("/trip-statistics").contentType(MediaType.APPLICATION_JSON)
                        .content(newer.replace("\"refundedAmount\":0", "\"refundedAmount\":2500001")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_STATISTIC_REFUND_EXCEEDS_COLLECTION"));
        mvc.perform(get("/trip-statistics/{tripId}", trip.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sourceRevision").value(1))
                .andExpect(jsonPath("$.data.occupancyPercent").value(100));
    }

    @Test
    void bookingTakesOverManualSnapshotAndIgnoresOlderObservations() throws Exception {
        String manual = body(trip.getId()).replace("\"sourceRevision\":1", "\"sourceRevision\":5");
        mvc.perform(post("/trip-statistics").contentType(MediaType.APPLICATION_JSON).content(manual))
                .andExpect(status().isCreated());
        LocalDateTime firstObservation = trip.getDepartureAt().plusMinutes(1);
        var purchased = new BookingTripSales(trip.getCode(), 1, BigDecimal.valueOf(250000), BigDecimal.ZERO);
        tripStatisticService.synchronizeFromBooking(trip.getId(), purchased, firstObservation);
        TripStatistic first = tripStatisticRepository.findById(trip.getId()).orElseThrow();
        assertEquals(BigInteger.ONE, first.getSourceRevision());
        assertEquals(1, first.getValidTicketCount());

        var refunded = new BookingTripSales(trip.getCode(), 0, BigDecimal.valueOf(250000), BigDecimal.valueOf(250000));
        tripStatisticService.synchronizeFromBooking(trip.getId(), purchased, firstObservation.plusMinutes(2));
        tripStatisticService.synchronizeFromBooking(trip.getId(), refunded, firstObservation.plusMinutes(1));
        TripStatistic unchanged = tripStatisticRepository.findById(trip.getId()).orElseThrow();
        assertEquals(first.getUpdatedAt(), unchanged.getUpdatedAt());
        assertEquals(firstObservation, unchanged.getSourceAsOfAt());
        assertEquals(1, unchanged.getValidTicketCount());

        tripStatisticService.synchronizeFromBooking(trip.getId(), refunded, firstObservation.plusMinutes(3));
        mvc.perform(get("/trip-statistics/{tripId}", trip.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sourceRevision").value(2))
                .andExpect(jsonPath("$.data.validTicketCount").value(0))
                .andExpect(jsonPath("$.data.refundedAmount").value(250000));
        mvc.perform(post("/trip-statistics").contentType(MediaType.APPLICATION_JSON).content(manual))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_STATISTIC_BOOKING_MANAGED"));
    }

    @Test
    void invalidInputIsRejectedWithoutSaving() throws Exception {
        String valid = body(trip.getId());
        for (String invalid : List.of("{}", valid.replace("\"tripId\":" + trip.getId(), "\"tripId\":0"),
                valid.replace("\"validTicketCount\":10", "\"validTicketCount\":null"),
                valid.replace("\"validTicketCount\":10", "\"validTicketCount\":-1"), valid.replace("2500000", "null"),
                valid.replace("2500000", "-1"), valid.replace("2500000", "1.5"),
                valid.replace("2500000", "1000000000000000"),
                valid.replace("\"refundedAmount\":0", "\"refundedAmount\":null"),
                valid.replace("\"refundedAmount\":0", "\"refundedAmount\":-1"),
                valid.replace("\"refundedAmount\":0", "\"refundedAmount\":1.5"),
                valid.replace("\"refundedAmount\":0", "\"refundedAmount\":1000000000000000"))) {
            mvc.perform(post("/trip-statistics").contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        }
        assertEquals(0, tripStatisticRepository.count());
    }

    @Test
    void missingResourcesReturnNotFoundAndUpdatesAreNotSupported() throws Exception {
        mvc.perform(post("/trip-statistics").contentType(MediaType.APPLICATION_JSON).content(body(999999L)))
                .andExpect(status().isNotFound()).andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(get("/trip-statistics/999999")).andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(delete("/trip-statistics/999999")).andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(put("/trip-statistics/{tripId}", trip.getId()).contentType(MediaType.APPLICATION_JSON)
                .content(body(trip.getId()))).andExpect(status().isMethodNotAllowed());
        mvc.perform(patch("/trip-statistics/{tripId}", trip.getId()).contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isMethodNotAllowed());
        assertEquals(0, tripStatisticRepository.count());
    }

    private String createStatistic() throws Exception {
        LocalDateTime beforeCreate = LocalDateTime.now(VIETNAM_ZONE).truncatedTo(ChronoUnit.MICROS);
        MvcResult created = mvc.perform(post("/trip-statistics").contentType(MediaType.APPLICATION_JSON)
                        .content(body(trip.getId())))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/trip-statistics/" + trip.getId()))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.tripId").value(trip.getId()))
                .andReturn();
        assertAuditTimestamp(created, beforeCreate);
        return created.getResponse().getHeader("Location");
    }

    private LocalDateTime assertAuditTimestamp(MvcResult result, LocalDateTime beforeRequest) throws Exception {
        LocalDateTime afterRequest = LocalDateTime.now(VIETNAM_ZONE);
        String responseTimestamp = JsonPath.read(result.getResponse().getContentAsString(), "$.data.updatedAt");
        LocalDateTime updatedAt = LocalDateTime.parse(responseTimestamp);

        assertFalse(updatedAt.isBefore(beforeRequest));
        assertFalse(updatedAt.isAfter(afterRequest));
        assertEquals(updatedAt, tripStatisticRepository.findById(trip.getId()).orElseThrow().getUpdatedAt());
        return updatedAt;
    }

    private String body(Long tripId) {
        return """
                {"tripId":%d,"validTicketCount":10,"collectedAmount":2500000,"refundedAmount":0,
                 "sourceRevision":1,"sourceAsOfAt":"2026-10-23T08:00:00"}
                """.formatted(tripId);
    }
}

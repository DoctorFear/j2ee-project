package com.futabus.transport;

import com.futabus.transport.common.exception.BusinessException;
import com.futabus.transport.resource.entity.Driver;
import com.futabus.transport.resource.entity.Vehicle;
import com.futabus.transport.resource.enums.DriverStatus;
import com.futabus.transport.resource.enums.ServiceType;
import com.futabus.transport.resource.enums.VehicleStatus;
import com.futabus.transport.resource.repository.DriverRepository;
import com.futabus.transport.resource.repository.VehicleRepository;
import com.futabus.transport.route.entity.Route;
import com.futabus.transport.route.entity.RouteStop;
import com.futabus.transport.route.entity.Station;
import com.futabus.transport.route.enums.StationStatus;
import com.futabus.transport.route.enums.StationType;
import com.futabus.transport.route.repository.RouteStopRepository;
import com.futabus.transport.route.repository.StationRepository;
import com.futabus.transport.route.enums.RouteStatus;
import com.futabus.transport.route.repository.RouteRepository;
import com.futabus.transport.trip.client.BookingCountsClient;
import com.futabus.transport.trip.exception.TripErrorCode;
import com.futabus.transport.trip.repository.TripDriverRepository;
import com.futabus.transport.trip.repository.TripRepository;
import com.futabus.transport.trip.entity.Trip;
import com.futabus.transport.trip.enums.SaleStatus;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class TripApiTests {
    private static final String TRIP_CODE = "HCM-DL-001";
    private static final String JWT_SECRET = "transport-test-secret-at-least-32-bytes";

    @Autowired
    WebApplicationContext context;

    @Autowired
    FilterChainProxy security;

    @MockitoBean
    BookingCountsClient bookingCountsClient;

    @Autowired
    TripRepository tripRepository;

    @Autowired
    TripDriverRepository tripDriverRepository;

    @Autowired
    RouteRepository routeRepository;

    @Autowired
    RouteStopRepository routeStopRepository;

    @Autowired
    StationRepository stationRepository;

    @Autowired
    VehicleRepository vehicleRepository;

    @Autowired
    DriverRepository driverRepository;

    MockMvc mvc;
    Route route;
    Vehicle vehicle;
    Driver driver;
    Station origin;
    Station destination;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        when(bookingCountsClient.bookedSeats(anyList())).thenReturn(Map.of(TRIP_CODE, 0));
        route = routeRepository.save(Route.builder().code("TRIP-TEST-ROUTE").versionNo(1).name("HCM - Da Lat")
                .basePrice(new BigDecimal("250000")).effectiveFromAt(LocalDateTime.of(2026, 10, 22, 0, 0))
                .status(RouteStatus.ACTIVE).build());
        origin = stationRepository.save(Station.builder()
                .name("Origin")
                .type(StationType.TERMINAL)
                .status(StationStatus.ACTIVE)
                .build());
        destination = stationRepository.save(Station.builder()
                .name("Destination")
                .type(StationType.TERMINAL)
                .status(StationStatus.ACTIVE)
                .build());
        routeStopRepository.save(RouteStop.builder()
                .route(route)
                .station(origin)
                .stopOrder(1)
                .distanceKm(BigDecimal.ZERO)
                .allowPickup(true)
                .build());
        routeStopRepository.save(RouteStop.builder()
                .route(route)
                .station(destination)
                .stopOrder(2)
                .distanceKm(BigDecimal.valueOf(300))
                .offsetMinutes(360)
                .allowDropOff(true)
                .build());
        vehicle = vehicleRepository.save(Vehicle.builder()
                .licensePlate("51B-12345")
                .type(ServiceType.SEAT)
                .capacity(45)
                .status(VehicleStatus.ACTIVE)
                .build());
        driver = driverRepository.save(Driver.builder()
                .fullName("Nguyen Van A")
                .phone("0901234567")
                .status(DriverStatus.ACTIVE)
                .build());
    }

    @AfterEach
    void cleanUp() {
        tripDriverRepository.deleteAll();
        tripRepository.deleteAll();
        routeStopRepository.deleteAll();
        routeRepository.deleteById(route.getId());
        stationRepository.deleteAll(List.of(origin, destination));
        vehicleRepository.deleteById(vehicle.getId());
        driverRepository.deleteById(driver.getId());
    }

    @Test
    void tripCreateReadAndDeleteFollowStationContract() throws Exception {
        mvc.perform(get("/trips")).andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());

        String location = createTrip();
        mvc.perform(get(location)).andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.code").value("HCM-DL-001"))
                .andExpect(jsonPath("$.data.routeId").value(route.getId()))
                .andExpect(jsonPath("$.data.vehicleId").value(vehicle.getId()))
                .andExpect(jsonPath("$.data.ticketPrice").value(250000))
                .andExpect(jsonPath("$.data.departureAt").value("2026-10-23T08:00:00"))
                .andExpect(jsonPath("$.data.arrivalAt").value("2026-10-23T14:00:00"))
                .andExpect(jsonPath("$.data.route").doesNotExist())
                .andExpect(jsonPath("$.data.vehicle").doesNotExist());

        vehicle.setCapacity(30);
        vehicleRepository.save(vehicle);
        mvc.perform(get(location)).andExpect(jsonPath("$.data.capacitySnapshot").value(45));
        mvc.perform(get("/trips")).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1));

        mvc.perform(delete(location)).andExpect(status().isNoContent()).andExpect(content().string(""));
        mvc.perform(get(location)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_NOT_FOUND"));
        mvc.perform(delete(location)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_NOT_FOUND"));
        assertEquals(0, tripRepository.count());
        assertTrue(routeRepository.existsById(route.getId()));
        assertTrue(vehicleRepository.existsById(vehicle.getId()));
    }

    @Test
    void directRequestsRequireAnAdminJwtForManagementAndMutations() throws Exception {
        MockMvc secured = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
        String location = createTrip();
        String member = bearer("Member", JWT_SECRET);
        String driver = bearer("Driver", JWT_SECRET);
        String admin = bearer("Admin", JWT_SECRET);
        String invalid = bearer("Admin", "another-test-secret-at-least-32-bytes");

        secured.perform(get("/trips")).andExpect(status().isOk());
        secured.perform(get("/trips/management")).andExpect(status().isUnauthorized());
        secured.perform(get("/stations/segments")).andExpect(status().isUnauthorized());
        secured.perform(post("/routes").header("X-User-Role", "Admin"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("WWW-Authenticate"))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("COMMON_UNAUTHORIZED"))
                .andExpect(jsonPath("$.detail").value("Vui lòng đăng nhập để tiếp tục."));
        secured.perform(post("/trips").header("Authorization", invalid))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("WWW-Authenticate"))
                .andExpect(jsonPath("$.detail").value("Vui lòng đăng nhập để tiếp tục."));
        secured.perform(delete("/routes/{id}", route.getId()).header("Authorization", member))
                .andExpect(status().isForbidden())
                .andExpect(header().exists("WWW-Authenticate"))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("COMMON_FORBIDDEN"))
                .andExpect(jsonPath("$.detail").value("Bạn không có quyền thực hiện thao tác này."));
        secured.perform(delete(location).header("Authorization", driver))
                .andExpect(status().isForbidden());
        secured.perform(get("/trips/management").header("Authorization", member))
                .andExpect(status().isForbidden());
        secured.perform(get("/trips/management").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].bookedSeats").value(0));
        secured.perform(delete(location).header("Authorization", admin))
                .andExpect(status().isNoContent());
    }

    @Test
    void requestRejectedBySecurityUsesVietnameseProblemDetails() throws Exception {
        MockMvc secured = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();

        secured.perform(request(HttpMethod.TRACE, "/trips"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("COMMON_BAD_REQUEST"))
                .andExpect(jsonPath("$.detail").value("Yêu cầu không hợp lệ."));
    }

    @Test
    void bookedSeatsAreVisibleToAdminAndPreventDeletionOrCancellation() throws Exception {
        when(bookingCountsClient.bookedSeats(List.of(TRIP_CODE))).thenReturn(Map.of(TRIP_CODE, 3));
        String location = createTrip();

        mvc.perform(get("/trips/management"))
                .andExpect(jsonPath("$.data[0].bookedSeats").value(3))
                .andExpect(jsonPath("$.data[0].capacitySnapshot").value(45));
        mvc.perform(get("/trips/management/{id}", idFromLocation(location)))
                .andExpect(jsonPath("$.data.bookedSeats").value(3));
        mvc.perform(get(location)).andExpect(jsonPath("$.data.bookedSeats").doesNotExist());
        mvc.perform(delete(location)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_HAS_BOOKED_SEATS"));
        mvc.perform(post(location + "/cancel")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Điều chỉnh lịch chạy\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_HAS_BOOKED_SEATS"));
        assertTrue(tripRepository.existsById(idFromLocation(location)));
    }

    @Test
    void unavailableCountsDoNotAppearAsZeroOrAllowDeletion() throws Exception {
        when(bookingCountsClient.bookedSeats(List.of(TRIP_CODE)))
                .thenThrow(new BusinessException(TripErrorCode.TRANSPORT_BOOKED_SEATS_UNAVAILABLE));
        String location = createTrip();

        mvc.perform(get("/trips/management"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].bookedSeats").doesNotExist());
        mvc.perform(delete(location)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_BOOKED_SEATS_UNAVAILABLE"));
        assertTrue(tripRepository.existsById(idFromLocation(location)));
    }

    @Test
    void cancellationRequiresPausedSalesAndNoReservations() throws Exception {
        String location = createTrip(tripBodyAt(LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1)));
        mvc.perform(post("/trip-drivers").contentType(MediaType.APPLICATION_JSON)
                .content(assignmentBody(idFromLocation(location), driver.getId())))
                .andExpect(status().isCreated());
        mvc.perform(post(location + "/publish")).andExpect(status().isOk());
        mvc.perform(put(location + "/sale-status").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"saleStatus":"OPEN"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dispatchReady").value(true));
        mvc.perform(get(location)).andExpect(jsonPath("$.data.dispatchReady").value(true));

        var cancel = post(location + "/cancel").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"reason":"Điều chỉnh lịch chạy"}
                        """);
        mvc.perform(cancel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_CANCEL_SALES_OPEN"));
        mvc.perform(put(location + "/sale-status").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"saleStatus":"PAUSED"}
                        """))
                .andExpect(status().isOk());

        when(bookingCountsClient.hasReservations(TRIP_CODE)).thenReturn(true, false);
        mvc.perform(cancel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_HAS_RESERVATIONS"));
        mvc.perform(cancel).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.saleStatus").value("CLOSED"));
    }

    private String bearer(Object role, String secret) throws JOSEException {
        return bearer(role, secret, null);
    }

    private String bearer(Object role, String secret, String phone) throws JOSEException {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject("test-user")
                .issuer("FutaBusAuthApi")
                .audience("FutaBusClient")
                .expirationTime(Date.from(Instant.now().plusSeconds(60)))
                .claim("role", role)
                .claim("phone", phone)
                .build();
        SignedJWT token = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        token.sign(new MACSigner(secret));
        return "Bearer " + token.serialize();
    }

    @Test
    void tripDriverCreateReadAndDeletePreserveParentsAndRejectDuplicates() throws Exception {
        Long tripId = idFromLocation(createTrip());
        mvc.perform(get("/trip-drivers")).andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        String body = assignmentBody(tripId, driver.getId());
        String location = mvc.perform(post("/trip-drivers").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").isNumber()).andExpect(content().json("{\"data\":" + body + "}"))
                .andReturn().getResponse().getHeader("Location");
        assertNotNull(location);
        assertEquals("/trip-drivers/" + idFromLocation(location), location);

        mvc.perform(get(location)).andExpect(status().isOk()).andExpect(content().json("{\"data\":" + body + "}"));
        mvc.perform(get("/trip-drivers")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
        mvc.perform(post("/trip-drivers").contentType(MediaType.APPLICATION_JSON)
                .content(body.replace("PRIMARY", "RELIEF"))).andExpect(status().isConflict())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_DRIVER_ALREADY_ASSIGNED"));
        mvc.perform(delete("/trips/{id}", tripId)).andExpect(status().isConflict());
        assertEquals(1, tripDriverRepository.count());

        mvc.perform(delete(location)).andExpect(status().isNoContent()).andExpect(content().string(""));
        mvc.perform(get(location)).andExpect(status().isNotFound());
        mvc.perform(delete(location)).andExpect(status().isNotFound());
        assertTrue(tripRepository.existsById(tripId));
        assertTrue(driverRepository.existsById(driver.getId()));
        mvc.perform(delete("/trips/{id}", tripId)).andExpect(status().isNoContent());
    }

    @Test
    void driverTripStatusErrorsUseTheGlobalHandler() throws Exception {
        MockMvc secured = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
        String admin = bearer("Admin", JWT_SECRET);
        String path = "/driver/trips/{code}/status";
        secured.perform(put(path, "missing").header("Authorization", admin).param("status", "RUNNING"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_CODE_NOT_FOUND"));

        createTrip();
        secured.perform(put(path, TRIP_CODE).header("Authorization", admin).param("status", "unknown"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_INVALID_STATUS"));
        secured.perform(put(path, TRIP_CODE).header("Authorization", admin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("COMMON_MISSING_PARAMETER"))
                .andExpect(jsonPath("$.errors.status[0]").isString());

        secured.perform(put(path, TRIP_CODE).header("Authorization", admin).param("status", "RUNNING"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_TRANSITION_INVALID"));
    }

    @Test
    void draftWithoutVehicleCanPublishAndRunWithoutChangingPlannedTimes() throws Exception {
        ZoneId vietnam = ZoneId.of("Asia/Ho_Chi_Minh");
        LocalDateTime departure = LocalDate.now(vietnam).plusDays(1).atTime(23, 30);
        String body = tripBody(route.getId(), vehicle.getId())
                .replace("\"vehicleId\":" + vehicle.getId(), "\"vehicleId\":null")
                .replace("2026-10-23T08:00:00", departure.toString())
                .replace("2026-10-23T14:00:00", departure.plusHours(6).toString());
        String location = mvc.perform(post("/trips").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.capacitySnapshot").isEmpty()).andReturn()
                .getResponse().getHeader("Location");
        Long tripId = idFromLocation(location);

        mvc.perform(put(location).contentType(MediaType.APPLICATION_JSON).content(body.replace("250000", "260000")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.ticketPrice").value(260000));
        mvc.perform(post(location + "/publish")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_VEHICLE_REQUIRED"));
        mvc.perform(put(location + "/vehicle").contentType(MediaType.APPLICATION_JSON)
                .content("{\"vehicleId\":" + vehicle.getId() + "}")).andExpect(status().isOk());
        mvc.perform(post("/trip-drivers").contentType(MediaType.APPLICATION_JSON)
                .content(assignmentBody(tripId, driver.getId()))).andExpect(status().isCreated());
        mvc.perform(post(location + "/publish")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SCHEDULED"))
                .andExpect(jsonPath("$.data.publishedAt").isString());
        mvc.perform(put(location).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
        mvc.perform(put(location + "/sale-status").contentType(MediaType.APPLICATION_JSON)
                .content("{\"saleStatus\":\"OPEN\"}")).andExpect(status().isOk());
        mvc.perform(delete("/route-stops/{id}", routeStopRepository.findAll().getFirst().getId()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("TRANSPORT_ROUTE_PINNED"));

        MockMvc secured = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
        String driverToken = bearer(List.of("Driver"), JWT_SECRET, driver.getPhone());
        secured.perform(get("/driver/trips").header("Authorization", driverToken)
                        .param("date", departure.toLocalDate().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].tripCode").value("HCM-DL-001"));
        secured.perform(get("/driver/trips").header("Authorization", driverToken)
                        .param("date", departure.toLocalDate().plusDays(1).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());

        String unlinkedDriver = bearer("Driver", JWT_SECRET);
        secured.perform(get("/driver/trips").header("Authorization", unlinkedDriver)
                        .param("driverId", driver.getId().toString()).param("phone", driver.getPhone()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());

        LocalDateTime beforeDeparture = LocalDateTime.now(vietnam).minusSeconds(1);
        String driverStatus = "/driver/trips/{code}/status";
        secured.perform(put(driverStatus, TRIP_CODE).header("Authorization", driverToken).param("status", "RUNNING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tripStatus").value("RUNNING"))
                .andExpect(jsonPath("$.data.actualDepartureAt").isString());
        secured.perform(put(driverStatus, TRIP_CODE).header("Authorization", driverToken).param("status", "COMPLETED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tripStatus").value("COMPLETED"));
        Trip completed = tripRepository.findById(tripId).orElseThrow();
        assertEquals(departure, completed.getDepartureAt());
        assertEquals(SaleStatus.CLOSED, completed.getSaleStatus());
        assertFalse(completed.getActualDepartureAt().isBefore(beforeDeparture));
        assertFalse(completed.getActualArrivalAt().isAfter(LocalDateTime.now(vietnam).plusSeconds(1)));
        assertTrue(completed.getActualArrivalAt().isAfter(completed.getActualDepartureAt()));
    }

    @Test
    void invalidTripBodiesAreRejectedWithoutSaving() throws Exception {
        String valid = tripBody(route.getId(), vehicle.getId());
        for (String invalid : List.of("{}", valid.replace("HCM-DL-001", " "),
                valid.replace("HCM-DL-001", "x".repeat(256)),
                valid.replace("\"routeId\":" + route.getId(), "\"routeId\":0"),
                valid.replace("\"vehicleId\":" + vehicle.getId(), "\"vehicleId\":0"), valid.replace("250000", "-1"),
                valid.replace("250000", "1.5"), valid.replace("250000", "1000000000000000"),
                valid.replace("2026-10-23T08:00:00", "invalid"), valid.replace("\"2026-10-23T08:00:00\"", "null"),
                valid.replace("\"2026-10-23T14:00:00\"", "null"),
                valid.replace("2026-10-23T14:00:00", "2026-10-23T08:00:00"),
                valid.replace("2026-10-23T14:00:00", "2026-10-23T07:00:00"))) {
            mvc.perform(post("/trips").contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        }
        assertEquals(0, tripRepository.count());
    }

    @Test
    void inactiveDriverCannotBeAssignedToTrip() throws Exception {
        Driver inactiveDriver = driverRepository.save(Driver.builder()
                .fullName("Inactive Driver")
                .phone("0909999999")
                .status(DriverStatus.INACTIVE)
                .build());
        Long tripId = idFromLocation(createTrip());

        mvc.perform(post("/trip-drivers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assignmentBody(tripId, inactiveDriver.getId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_DRIVER_INELIGIBLE"));

        driverRepository.deleteById(inactiveDriver.getId());
    }

    @Test
    void invalidTripDriverBodiesAreRejectedWithoutSaving() throws Exception {
        Long tripId = idFromLocation(createTrip());
        String valid = assignmentBody(tripId, driver.getId());
        for (String invalid : List.of("{}", valid.replace("\"tripId\":" + tripId, "\"tripId\":0"),
                valid.replace("\"driverId\":" + driver.getId(), "\"driverId\":null"),
                valid.replace("\"role\":\"PRIMARY\"", "\"role\":null"), valid.replace("PRIMARY", "UNKNOWN"))) {
            mvc.perform(post("/trip-drivers").contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        }
        assertEquals(0, tripDriverRepository.count());
    }

    @Test
    void missingReferencesAndResourcesReturnNotFound() throws Exception {
        for (String body : List.of(tripBody(999999L, vehicle.getId()), tripBody(route.getId(), 999999L))) {
            mvc.perform(post("/trips").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isNotFound())
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        }
        Long tripId = idFromLocation(createTrip());
        for (String body : List.of(assignmentBody(999999L, driver.getId()), assignmentBody(tripId, 999999L))) {
            mvc.perform(post("/trip-drivers").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isNotFound())
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        }
        for (String resource : List.of("trips", "trip-drivers")) {
            mvc.perform(get("/" + resource + "/999999")).andExpect(status().isNotFound())
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
            mvc.perform(delete("/" + resource + "/999999")).andExpect(status().isNotFound())
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        }
        assertEquals(0, tripDriverRepository.count());
    }

    @Test
    void genericPatchAndAssignmentPutAreNotSupported() throws Exception {
        mvc.perform(put("/trip-drivers/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed());
        for (String resource : List.of("trips", "trip-drivers")) {
            mvc.perform(patch("/" + resource + "/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isMethodNotAllowed());
        }
    }

    private String createTrip() throws Exception {
        return createTrip(tripBody(route.getId(), vehicle.getId()));
    }

    private String createTrip(String body) throws Exception {
        String location = mvc
                .perform(post("/trips").contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.saleStatus").value("NOT_OPEN"))
                .andExpect(jsonPath("$.data.capacitySnapshot").value(45)).andReturn().getResponse()
                .getHeader("Location");
        assertNotNull(location);
        assertEquals("/trips/" + idFromLocation(location), location);
        return location;
    }

    private Long idFromLocation(String location) {
        return Long.valueOf(location.substring(location.lastIndexOf('/') + 1));
    }

    private String tripBody(Long routeId, Long vehicleId) {
        return """
                {"code":"HCM-DL-001","routeId":%d,"vehicleId":%d,
                 "departureAt":"2026-10-23T08:00:00","arrivalAt":"2026-10-23T14:00:00","ticketPrice":250000}
                """.formatted(routeId, vehicleId);
    }

    private String tripBodyAt(LocalDateTime departure) {
        return tripBody(route.getId(), vehicle.getId())
                .replace("2026-10-23T08:00:00", departure.toString())
                .replace("2026-10-23T14:00:00", departure.plusHours(6).toString());
    }

    private String assignmentBody(Long tripId, Long driverId) {
        return """
                {"tripId":%d,"driverId":%d,"role":"PRIMARY"}
                """.formatted(tripId, driverId);
    }

    @ParameterizedTest
    @ValueSource(ints = {999, 1000})
    void openingSalesChecksMinimumFare(int fare) throws Exception {
        var departure = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1);
        String body = tripBodyAt(departure).replace("250000", Integer.toString(fare));
        String location = mvc.perform(post("/trips").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader("Location");
        mvc.perform(post("/trip-drivers").contentType(MediaType.APPLICATION_JSON)
                .content(assignmentBody(idFromLocation(location), driver.getId()))).andExpect(status().isCreated());
        mvc.perform(post(location + "/publish")).andExpect(status().isOk());

        var opening = mvc.perform(put(location + "/sale-status").contentType(MediaType.APPLICATION_JSON)
                .content("{\"saleStatus\":\"OPEN\"}"));
        if (fare == 999) {
            opening.andExpect(status().isConflict())
                    .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_PRICE_TOO_LOW"));
        } else {
            opening.andExpect(status().isOk());
        }
        mvc.perform(get(location)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.saleStatus").value(fare == 999 ? "NOT_OPEN" : "OPEN"));
    }

    @ParameterizedTest
    @CsvSource({"2, 409", "0, 200"})
    void openingSalesRequiresAUsableFuturePickup(int hoursAgo, int expectedStatus) throws Exception {
        var departure = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).minusHours(hoursAgo);
        var stop = routeStopRepository.findByRouteIdOrderByStopOrderAsc(route.getId()).getLast();
        stop.setStopOrder(3);
        routeStopRepository.saveAndFlush(stop);
        routeStopRepository.save(RouteStop.builder()
                .route(route)
                .station(origin)
                .stopOrder(2)
                .distanceKm(BigDecimal.valueOf(100))
                .offsetMinutes(60)
                .allowPickup(true)
                .build());
        String location = createTrip(tripBodyAt(departure));
        mvc.perform(post("/trip-drivers").contentType(MediaType.APPLICATION_JSON)
                .content(assignmentBody(idFromLocation(location), driver.getId()))).andExpect(status().isCreated());
        mvc.perform(post(location + "/publish")).andExpect(status().isOk());
        var result = mvc.perform(put(location + "/sale-status").contentType(MediaType.APPLICATION_JSON)
                .content("{\"saleStatus\":\"OPEN\"}"));
        result.andExpect(status().is(expectedStatus));
        if (expectedStatus == 409) {
            result.andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_NO_FUTURE_PICKUP"));
        }
    }

    @Test
    void tripReadinessTracksVehicleAndDriverChanges() throws Exception {
        var departure = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1);
        String location = createTrip(tripBodyAt(departure));
        mvc.perform(post("/trip-drivers").contentType(MediaType.APPLICATION_JSON)
                .content(assignmentBody(idFromLocation(location), driver.getId()))).andExpect(status().isCreated());
        mvc.perform(post(location + "/publish")).andExpect(status().isOk());
        mvc.perform(get("/trips")).andExpect(jsonPath("$.data[0].dispatchReady").value(true));

        driver.setStatus(DriverStatus.INACTIVE);
        driverRepository.saveAndFlush(driver);
        mvc.perform(get("/trips").param("page", "0").param("size", "1"))
                .andExpect(jsonPath("$.data[0].dispatchReady").value(false));
        mvc.perform(put(location + "/sale-status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"saleStatus\":\"OPEN\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_DRIVER_INELIGIBLE"));

        driver.setStatus(DriverStatus.ACTIVE);
        driverRepository.saveAndFlush(driver);
        mvc.perform(put("/vehicles/{id}/status", vehicle.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"MAINTENANCE\"}"))
                .andExpect(status().isOk());
        mvc.perform(get(location)).andExpect(jsonPath("$.data.dispatchReady").value(false));

        mvc.perform(put("/vehicles/{id}/status", vehicle.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/trips")).andExpect(jsonPath("$.data[0].dispatchReady").value(true));
    }

    @Test
    void publishedTripProtectsVehicleCapacityAndTypeButAllowsEditingPlate() throws Exception {
        var departure = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1);
        String location = createTrip(tripBodyAt(departure));
        mvc.perform(post("/trip-drivers").contentType(MediaType.APPLICATION_JSON)
                .content(assignmentBody(idFromLocation(location), driver.getId()))).andExpect(status().isCreated());
        mvc.perform(post(location + "/publish")).andExpect(status().isOk());

        String body = """
                {"licensePlate":"51B-99887","type":"SEAT","capacity":45,"status":"ACTIVE"}
                """;
        for (String changed : List.of(body.replace("45", "40"), body.replace("SEAT", "BERTH"))) {
            mvc.perform(put("/vehicles/{id}", vehicle.getId()).contentType(MediaType.APPLICATION_JSON).content(changed))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.errorCode").value("TRANSPORT_VEHICLE_LAYOUT_IN_USE"));
        }
        mvc.perform(put("/vehicles/{id}", vehicle.getId()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.licensePlate").value("51B-99887"))
                .andExpect(jsonPath("$.data.capacity").value(45));
    }

    @Test
    void adminDispatchRechecksLicenseAndCapacityWhenPublishing() throws Exception {
        String location = createTrip();
        Long tripId = idFromLocation(location);
        driver.setLicenseExpiryOn(LocalDate.of(2026, 10, 22));
        driverRepository.save(driver);
        String assignment = assignmentBody(tripId, driver.getId());
        mvc.perform(post("/trip-drivers").contentType(MediaType.APPLICATION_JSON).content(assignment))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_DRIVER_LICENSE_EXPIRED"));

        driver.setLicenseExpiryOn(LocalDate.of(2026, 10, 23));
        driverRepository.save(driver);
        mvc.perform(post("/trip-drivers").contentType(MediaType.APPLICATION_JSON).content(assignment))
                .andExpect(status().isCreated());
        vehicle.setCapacity(32);
        vehicleRepository.save(vehicle);
        mvc.perform(post(location + "/publish")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.capacitySnapshot").value(32));
    }

    @Test
    void managementPageFiltersBeforeLoadingSeatCounts() throws Exception {
        createTrip();
        mvc.perform(get("/trips/management/page").param("q", "Da Lat")
                        .param("departureDate", "2026-10-23").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.rows[0].bookedSeats").value(0));
        mvc.perform(get("/trips/management/page").param("saleStatus", "OPEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void managementPageSortsByIdBeforePagination() throws Exception {
        String body = tripBody(route.getId(), vehicle.getId());
        Long firstId = idFromLocation(createTrip(body.replace("2026-10-23", "2026-10-24")));
        Long secondId = idFromLocation(createTrip(body.replace(TRIP_CODE, TRIP_CODE + "-SECOND")));

        mvc.perform(get("/trips/management/page").param("sort", "id").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.rows[0].id").value(firstId.intValue()));

        mvc.perform(get("/trips/management/page").param("sort", "id").param("size", "1")
                        .param("descending", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[0].id").value(secondId.intValue()));

        mvc.perform(get("/trips/management/page").param("sort", "id").param("size", "1")
                        .param("descending", "true").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[0].id").value(firstId.intValue()));
    }

    @Test
    void findAllSupportsFiltersAndPagination() throws Exception {
        createTrip();

        mvc.perform(get("/trips").param("routeId", route.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        mvc.perform(get("/trips").param("routeId", "999999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());

        mvc.perform(get("/trips").param("status", "DRAFT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
        mvc.perform(get("/trips").param("status", "COMPLETED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());

        mvc.perform(get("/trips").param("departureDate", "2026-10-23"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
        mvc.perform(get("/trips").param("departureDate", "2026-10-24"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());

        mvc.perform(get("/trips").param("page", "0").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "1"))
                .andExpect(header().string("X-Total-Pages", "1"))
                .andExpect(header().string("X-Page-Number", "0"))
                .andExpect(jsonPath("$.data.length()").value(1));

        mvc.perform(get("/trips").param("page", "0").param("size", "101"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Page-Size", "100"))
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @ParameterizedTest
    @CsvSource({"-1, 10, page", "0, 0, size", "0, -1, size", "-1, , page", ", 0, size"})
    void rejectsInvalidPaginationParameters(String page, String size, String invalidParameter) throws Exception {
        var request = get("/trips");
        if (page != null) {
            request.param("page", page);
        }
        if (size != null) {
            request.param("size", size);
        }

        mvc.perform(request)
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("COMMON_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors." + invalidParameter + "[0]").isString());
    }

    @Test
    void rejectsPageOffsetLargerThanJpaSupports() throws Exception {
        mvc.perform(get("/trips").param("page", "21474837").param("size", "100"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("TRANSPORT_TRIP_PAGE_OFFSET_OUT_OF_RANGE"));
    }
}

// Khởi tạo tuyến, phương tiện và chuyến xe phục vụ môi trường local
package com.futabus.transport.seed;

import com.futabus.transport.resource.entity.*;
import com.futabus.transport.resource.enums.*;
import com.futabus.transport.resource.repository.*;
import com.futabus.transport.route.entity.*;
import com.futabus.transport.route.enums.*;
import com.futabus.transport.route.repository.*;
import com.futabus.transport.trip.entity.*;
import com.futabus.transport.trip.enums.*;
import com.futabus.transport.trip.repository.*;
import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("local")
@ConditionalOnProperty(prefix = "futa.seed", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class DatabaseSeeder implements ApplicationRunner {
    StationRepository stationRepository;
    StationAddressRepository stationAddressRepository;
    RouteRepository routeRepository;
    RouteStopRepository routeStopRepository;
    StationSegmentRepository stationSegmentRepository;
    VehicleRepository vehicleRepository;
    DriverRepository driverRepository;
    TripRepository tripRepository;
    TripDriverRepository tripDriverRepository;
    JdbcTemplate jdbcTemplate;
    Clock transportClock;

    // Tạo dữ liệu theo lịch của lần khởi tạo đầu tiên
    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        Integer locked = jdbcTemplate.queryForObject("SELECT GET_LOCK('futa_transport_seed_lock', 30)", Integer.class);
        if (!Integer.valueOf(1).equals(locked)) {
            throw new IllegalStateException("Khong lay duoc khoa khoi tao du lieu mau Transport");
        }
        LocalDateTime now = LocalDateTime.now(transportClock).withSecond(0).withNano(0);
        LocalDate today = now.toLocalDate();
        String prefix = "SEED-";

        Station mienTay = station("Bến xe Miền Tây (TP. Hồ Chí Minh)", "395 Kinh Dương Vương, TP. Hồ Chí Minh",
                StationType.TERMINAL, StationStatus.ACTIVE);
        Station anSuong = station("Bến xe An Sương (TP. Hồ Chí Minh)", "Quốc lộ 22, TP. Hồ Chí Minh",
                StationType.TERMINAL, StationStatus.ACTIVE);
        Station phanThiet = station("Điểm đón Phan Thiết", "Quốc lộ 1A, Phan Thiết", StationType.ROAD_STOP,
                StationStatus.ACTIVE);
        Station nhaTrang = station("Bến xe phía Nam Nha Trang", "Đường 23/10, Nha Trang, Khánh Hòa",
                StationType.TERMINAL, StationStatus.ACTIVE);
        Station tuyHoa = station("Bến xe Nam Tuy Hòa", "Quốc lộ 1A, Tuy Hòa, Phú Yên", StationType.TERMINAL,
                StationStatus.ACTIVE);
        Station quyNhon = station("Văn phòng Quy Nhơn", "207 Tây Sơn, Quy Nhơn, Bình Định", StationType.OFFICE,
                StationStatus.ACTIVE);
        Station daLat = station("Bến xe liên tỉnh Đà Lạt", "01 Tô Hiến Thành, Đà Lạt, Lâm Đồng", StationType.TERMINAL,
                StationStatus.ACTIVE);
        Station daNang = station("Bến xe trung tâm Đà Nẵng", "185 Tôn Đức Thắng, Đà Nẵng", StationType.TERMINAL,
                StationStatus.ACTIVE);
        Station inactive = station("Văn phòng Phú Tài (tạm ngưng)", "Quốc lộ 1A, khu vực Phú Tài, Quy Nhơn",
                StationType.OFFICE, StationStatus.INACTIVE);
        Station anNhon = station("Bến xe An Nhơn (Bình Định)", "Quốc lộ 1A, An Nhơn, Bình Định", StationType.TERMINAL,
                StationStatus.ACTIVE);

        var mainStations = List.of(mienTay, anSuong, phanThiet, nhaTrang, tuyHoa, inactive, quyNhon, anNhon);
        int[] km = { 0, 20, 200, 430, 540, 630, 650, 670 };
        int[] minutes = { 0, 45, 240, 480, 600, 735, 780, 825 };
        Route outbound = route("SEED-HCM-BD", "TP. Hồ Chí Minh → Bình Định", 350000, RouteStatus.ACTIVE, mainStations,
                km, minutes);
        Route inbound = reverseRoute(
                "SEED-BD-HCM", "Bình Định → TP. Hồ Chí Minh", 350000, mainStations, km, minutes);
        Route nt = route("SEED-HCM-NT", "TP. Hồ Chí Minh → Nha Trang", 280000, RouteStatus.ACTIVE,
                List.of(mienTay, anSuong, phanThiet, nhaTrang), new int[] { 0, 20, 200, 430 },
                new int[] { 0, 45, 240, 480 });
        Route dl = route("SEED-HCM-DL", "TP. Hồ Chí Minh → Đà Lạt", 320000, RouteStatus.ACTIVE,
                List.of(mienTay, anSuong, daLat), new int[] { 0, 20, 310 }, new int[] { 0, 45, 420 });
        Route dn = route("SEED-HCM-DN", "TP. Hồ Chí Minh → Đà Nẵng", 520000, RouteStatus.ACTIVE,
                List.of(mienTay, nhaTrang, anNhon, daNang), new int[] { 0, 430, 670, 970 },
                new int[] { 0, 480, 825, 1170 });
        Route paused = route("SEED-HCM-BD-INACTIVE", "TP. Hồ Chí Minh → Bình Định (ngưng khai thác)", 350000,
                RouteStatus.INACTIVE, List.of(mienTay, anNhon), new int[] { 0, 670 }, new int[] { 0, 825 });
        var definitions = List.of(
                new SeedTrip(outbound, now.plusHours(2), ServiceType.BERTH, 34, 330000, TripStatus.SCHEDULED,
                        SaleStatus.OPEN, VehicleStatus.ACTIVE),
                new SeedTrip(outbound, now.plusHours(7), ServiceType.LIMOUSINE, 22, 460000, TripStatus.SCHEDULED,
                        SaleStatus.OPEN, VehicleStatus.ACTIVE),
                new SeedTrip(outbound, today.plusDays(1).atTime(1, 30), ServiceType.BERTH, 34, 310000,
                        TripStatus.SCHEDULED, SaleStatus.OPEN, VehicleStatus.ACTIVE),
                new SeedTrip(outbound, today.plusDays(1).atTime(7, 0), ServiceType.SEAT, 45, 270000,
                        TripStatus.SCHEDULED, SaleStatus.OPEN, VehicleStatus.ACTIVE),
                new SeedTrip(outbound, today.plusDays(1).atTime(10, 15), ServiceType.LIMOUSINE, 22, 490000,
                        TripStatus.SCHEDULED, SaleStatus.OPEN, VehicleStatus.ACTIVE),
                new SeedTrip(outbound, today.plusDays(1).atTime(13, 45), ServiceType.BERTH, 34, 350000,
                        TripStatus.SCHEDULED, SaleStatus.OPEN, VehicleStatus.ACTIVE),
                new SeedTrip(outbound, today.plusDays(1).atTime(18, 30), ServiceType.LIMOUSINE, 22, 520000,
                        TripStatus.SCHEDULED, SaleStatus.OPEN, VehicleStatus.ACTIVE),
                new SeedTrip(outbound, today.plusDays(1).atTime(22, 15), ServiceType.BERTH, 34, 390000,
                        TripStatus.SCHEDULED, SaleStatus.OPEN, VehicleStatus.ACTIVE),
                new SeedTrip(inbound, today.plusDays(1).atTime(8, 30), ServiceType.BERTH, 34, 360000,
                        TripStatus.SCHEDULED, SaleStatus.OPEN, VehicleStatus.ACTIVE),
                new SeedTrip(inbound, today.plusDays(1).atTime(20, 0), ServiceType.LIMOUSINE, 22, 470000,
                        TripStatus.SCHEDULED, SaleStatus.OPEN, VehicleStatus.ACTIVE),
                new SeedTrip(nt, today.plusDays(2).atTime(9, 0), ServiceType.BERTH, 34, 280000, TripStatus.SCHEDULED,
                        SaleStatus.OPEN, VehicleStatus.ACTIVE),
                new SeedTrip(dl, today.plusDays(2).atTime(15, 30), ServiceType.LIMOUSINE, 22, 360000,
                        TripStatus.SCHEDULED, SaleStatus.OPEN, VehicleStatus.ACTIVE),
                new SeedTrip(dn, today.plusDays(2).atTime(18, 0), ServiceType.BERTH, 34, 520000, TripStatus.SCHEDULED,
                        SaleStatus.OPEN, VehicleStatus.ACTIVE),
                new SeedTrip(outbound, today.plusDays(1).atTime(12, 0), ServiceType.BERTH, 34, 350000, TripStatus.DRAFT,
                        SaleStatus.NOT_OPEN, VehicleStatus.MAINTENANCE),
                new SeedTrip(outbound, today.plusDays(1).atTime(14, 0), ServiceType.LIMOUSINE, 22, 450000,
                        TripStatus.SCHEDULED, SaleStatus.PAUSED, VehicleStatus.ACTIVE),
                new SeedTrip(outbound, today.plusDays(1).atTime(16, 0), ServiceType.SEAT, 45, 290000,
                        TripStatus.SCHEDULED, SaleStatus.CLOSED, VehicleStatus.ACTIVE),
                new SeedTrip(inbound, today.atTime(0, 30), ServiceType.BERTH, 34, 340000, TripStatus.COMPLETED,
                        SaleStatus.CLOSED, VehicleStatus.ACTIVE),
                new SeedTrip(outbound, today.atTime(0, 5), ServiceType.BERTH, 34, 370000, TripStatus.RUNNING,
                        SaleStatus.CLOSED, VehicleStatus.ACTIVE),
                new SeedTrip(outbound, today.plusDays(2).atTime(17, 0), ServiceType.LIMOUSINE, 22, 440000,
                        TripStatus.CANCELLED, SaleStatus.CLOSED, VehicleStatus.ACTIVE),
                new SeedTrip(paused, today.plusDays(1).atTime(11, 0), ServiceType.SEAT, 45, 290000, TripStatus.DRAFT,
                        SaleStatus.NOT_OPEN, VehicleStatus.INACTIVE));
        int inserted = 0;
        int refreshed = 0;
        for (int i = 0; i < definitions.size(); i++) {
            String code = prefix + String.format("%02d", i + 1);
            var existingOpt = tripRepository.findLockedByCode(code);
            if (existingOpt.isPresent()) {
                Trip existing = existingOpt.get();
                if (existing.getStatus() == TripStatus.SCHEDULED
                        && existing.getPublishedAt() != null && existing.getPublishedAt().isAfter(now)) {
                    existing.setPublishedAt(now);
                }
                // Giữ lịch đã công bố để khớp giờ đón trên vé thuộc cùng mã chuyến.
                if (existing.getStatus() == TripStatus.DRAFT
                        && existing.getDepartureAt().toLocalDate().isBefore(today)) {
                    Duration duration = Duration.between(existing.getDepartureAt(), existing.getArrivalAt());
                    existing.setDepartureAt(definitions.get(i).departure());
                    existing.setArrivalAt(existing.getDepartureAt().plus(duration));
                    existing.setEstimatedDepartureAt(existing.getDepartureAt());
                    existing.setEstimatedArrivalAt(existing.getArrivalAt());
                    refreshed++;
                }
                continue;
            }
            var d = definitions.get(i);
            Vehicle vehicle = vehicle(i, d);
            int duration = routeStopRepository.findByRouteIdOrderByStopOrderAsc(d.route().getId())
                    .getLast()
                    .getOffsetMinutes();
            BigDecimal samplePrice = BigDecimal.valueOf(
                    java.util.concurrent.ThreadLocalRandom.current().nextInt(10, 100) * 100L);
            List<Driver> crew = d.status() == TripStatus.DRAFT
                    ? List.of()
                    : List.of(driver(i * 2, today), driver(i * 2 + 1, today));
            saveTrip(code, d.route(), d.departure(), d.departure().plusMinutes(duration), vehicle,
                    samplePrice, d.status(), d.saleStatus(), crew, now);
            inserted++;
        }
        int timetableTrips = seedTimetable(outbound, inbound, nt, dl, mienTay, anSuong, phanThiet, nhaTrang,
                daLat, now);
        log.info("DatabaseSeeder: tao {} chuyen co dinh, {} chuyen theo ngay, doi lich {} chuyen nhap.",
                inserted, timetableTrips, refreshed);
    }

    private int seedTimetable(Route binhDinh, Route binhDinhReturn, Route nhaTrang, Route daLat,
            Station mienTay, Station anSuong, Station phanThiet, Station nhaTrangStation,
            Station daLatStation, LocalDateTime now) {
        Route nhaTrangReturn = reverseRoute("DEMO-NT-HCM", "Nha Trang → TP. Hồ Chí Minh", 300000,
                List.of(mienTay, anSuong, phanThiet, nhaTrangStation),
                new int[] {0, 20, 200, 430}, new int[] {0, 45, 240, 480});
        Route daLatReturn = reverseRoute("DEMO-DL-HCM", "Đà Lạt → TP. Hồ Chí Minh", 320000,
                List.of(mienTay, anSuong, daLatStation),
                new int[] {0, 20, 310}, new int[] {0, 45, 420});

        Station longThanh = station("Điểm đón Long Thành", "Quốc lộ 51, khu vực Long Thành, Đồng Nai",
                StationType.ROAD_STOP, StationStatus.ACTIVE);
        Station vungTau = station("Bến xe Vũng Tàu", "Đường Nam Kỳ Khởi Nghĩa, khu vực Vũng Tàu",
                StationType.TERMINAL, StationStatus.ACTIVE);
        Station caiBe = station("Điểm đón Cái Bè", "Quốc lộ 1, khu vực Cái Bè",
                StationType.ROAD_STOP, StationStatus.ACTIVE);
        Station canTho = station("Bến xe trung tâm Cần Thơ", "Đường Nguyễn Văn Linh, khu vực Cái Răng, Cần Thơ",
                StationType.TERMINAL, StationStatus.ACTIVE);

        var coastalStops = List.of(mienTay, longThanh, vungTau);
        int[] coastalKm = {0, 58, 113};
        int[] coastalMinutes = {0, 75, 155};
        Route vungTauRoute = route("DEMO-HCM-VT", "TP. Hồ Chí Minh → Vũng Tàu", 160000, RouteStatus.ACTIVE,
                coastalStops, coastalKm, coastalMinutes);
        Route vungTauReturn = reverseRoute("DEMO-VT-HCM", "Vũng Tàu → TP. Hồ Chí Minh", 160000,
                coastalStops, coastalKm, coastalMinutes);

        var deltaStops = List.of(mienTay, caiBe, canTho);
        int[] deltaKm = {0, 105, 169};
        int[] deltaMinutes = {0, 145, 235};
        Route canThoRoute = route("DEMO-HCM-CT", "TP. Hồ Chí Minh → Cần Thơ", 190000, RouteStatus.ACTIVE,
                deltaStops, deltaKm, deltaMinutes);
        Route canThoReturn = reverseRoute("DEMO-CT-HCM", "Cần Thơ → TP. Hồ Chí Minh", 190000,
                deltaStops, deltaKm, deltaMinutes);

        var lines = List.of(
                new DemoLine("BD", binhDinh, binhDinhReturn, LocalTime.of(22, 30), LocalTime.of(18, 0), 1,
                        ServiceType.BERTH, 34, 385000),
                new DemoLine("NT", nhaTrang, nhaTrangReturn, LocalTime.of(7, 15), LocalTime.of(18, 15), 0,
                        ServiceType.BERTH, 34, 305000),
                new DemoLine("DL", daLat, daLatReturn, LocalTime.of(8, 30), LocalTime.of(18, 0), 0,
                        ServiceType.LIMOUSINE, 22, 360000),
                new DemoLine("VT", vungTauRoute, vungTauReturn, LocalTime.of(8, 0), LocalTime.of(14, 30), 0,
                        ServiceType.LIMOUSINE, 22, 160000),
                new DemoLine("CT", canThoRoute, canThoReturn, LocalTime.of(21, 30), LocalTime.of(13, 15), 1,
                        ServiceType.SEAT, 45, 190000));

        Map<Long, Integer> durations = seedSegments(lines);
        int created = 0;
        LocalDate today = now.toLocalDate();
        for (LocalDate day = today.minusDays(4); !day.isAfter(today.plusDays(6)); day = day.plusDays(1)) {
            for (int i = 0; i < lines.size(); i++) {
                DemoLine line = lines.get(i);
                created += seedLeg(line, i, day.atTime(line.outboundTime()), day, true, durations, now);
                created += seedLeg(line, i, day.atTime(line.returnTime()), day.minusDays(line.returnDay()), false,
                        durations, now);
            }
        }
        return created;
    }

    private int seedLeg(DemoLine line, int index, LocalDateTime departure, LocalDate rotationDay, boolean outbound,
            Map<Long, Integer> durations, LocalDateTime now) {
        String code = "DEMO-" + departure.format(DateTimeFormatter.BASIC_ISO_DATE) + "-" + line.code()
                + (outbound ? "-DI" : "-VE");
        Route route = outbound ? line.outbound() : line.inbound();
        int duration = durations.getOrDefault(route.getId(), 0);
        if (tripRepository.existsByCode(code) || route.getStatus() != RouteStatus.ACTIVE || duration <= 0) return 0;
        LocalDateTime arrival = departure.plusMinutes(duration);
        if (departure.isBefore(now) && arrival.isAfter(now)) return 0;

        int rotation = Math.floorMod(rotationDay.toEpochDay(), 2);
        String plate = "51B-980.%02d".formatted(index * 2 + rotation + 1);
        Vehicle vehicle = vehicle(plate, line.type(), line.capacity(), VehicleStatus.ACTIVE);
        int driverIndex = index * 4 + rotation * 2;
        List<Driver> crew = List.of(driver(driverIndex, now.toLocalDate()), driver(driverIndex + 1, now.toLocalDate()));
        if (vehicle.getStatus() != VehicleStatus.ACTIVE || vehicle.getType() != line.type()
                || vehicle.getCapacity() != line.capacity()
                || crew.stream().anyMatch(driver -> driver.getStatus() != DriverStatus.ACTIVE
                        || driver.licenseExpiredOn(departure.toLocalDate()))) return 0;

        List<TripStatus> timed = List.of(TripStatus.SCHEDULED, TripStatus.RUNNING, TripStatus.COMPLETED);
        if (overlaps(tripRepository.findByVehicleIdAndStatusIn(vehicle.getId(), timed), departure, arrival)
                || crew.stream().anyMatch(driver -> overlaps(
                        tripRepository.findByDriverAndStatuses(driver.getId(), timed), departure, arrival))) return 0;

        boolean completed = !arrival.isAfter(now);
        int premium = departure.getDayOfWeek() == DayOfWeek.FRIDAY || departure.getDayOfWeek() == DayOfWeek.SUNDAY
                ? 20000 : 0;
        saveTrip(code, route, departure, arrival, vehicle, BigDecimal.valueOf(line.price() + premium),
                completed ? TripStatus.COMPLETED : TripStatus.SCHEDULED,
                completed ? SaleStatus.CLOSED : SaleStatus.OPEN, crew, now);
        return 1;
    }

    private boolean overlaps(List<Trip> candidates, LocalDateTime departure, LocalDateTime arrival) {
        return candidates.stream().anyMatch(trip -> {
            LocalDateTime start = trip.getActualDepartureAt() != null ? trip.getActualDepartureAt()
                    : Objects.requireNonNullElse(trip.getEstimatedDepartureAt(), trip.getDepartureAt());
            LocalDateTime end = trip.getActualArrivalAt() != null ? trip.getActualArrivalAt()
                    : Objects.requireNonNullElse(trip.getEstimatedArrivalAt(), trip.getArrivalAt());
            return departure.isBefore(end) && start.isBefore(arrival);
        });
    }

    private Map<Long, Integer> seedSegments(List<DemoLine> lines) {
        Map<Long, Integer> durations = new HashMap<>();
        Set<List<Long>> pairs = new HashSet<>();
        for (StationSegment segment : stationSegmentRepository.findAll()) {
            pairs.add(List.of(segment.getFromStation().getId(), segment.getToStation().getId()));
        }
        for (DemoLine line : lines) {
            for (Route route : List.of(line.outbound(), line.inbound())) {
                var stops = routeStopRepository.findByRouteIdOrderByStopOrderAsc(route.getId());
                if (stops.size() < 2) continue;
                durations.put(route.getId(), stops.getLast().getOffsetMinutes());
                for (int i = 1; i < stops.size(); i++) {
                    RouteStop from = stops.get(i - 1);
                    RouteStop to = stops.get(i);
                    BigDecimal distance = to.getDistanceKm().subtract(from.getDistanceKm());
                    int minutes = to.getOffsetMinutes() - from.getOffsetMinutes();
                    if (distance.signum() <= 0 || minutes <= 0 || !pairs.add(List.of(
                            from.getStation().getId(), to.getStation().getId()))) continue;
                    stationSegmentRepository.save(StationSegment.builder()
                            .fromStation(from.getStation()).toStation(to.getStation())
                            .distanceKm(distance).durationMinutes(minutes).build());
                }
            }
        }
        return durations;
    }

    private void saveTrip(String code, Route route, LocalDateTime departure, LocalDateTime arrival, Vehicle vehicle,
            BigDecimal price, TripStatus status, SaleStatus saleStatus, List<Driver> crew, LocalDateTime now) {
        Trip trip = new Trip();
        trip.setCode(code);
        trip.setRoute(route);
        trip.setVehicle(vehicle);
        trip.setDepartureAt(departure);
        trip.setArrivalAt(arrival);
        trip.setEstimatedDepartureAt(departure);
        trip.setEstimatedArrivalAt(arrival);
        trip.setCapacitySnapshot(vehicle.getCapacity());
        trip.setTicketPrice(price);
        trip.setStatus(status);
        trip.setSaleStatus(saleStatus);
        if (status != TripStatus.DRAFT) {
            LocalDateTime publishedAt = departure.minusDays(code.startsWith("DEMO-") ? 7 : 1);
            trip.setPublishedAt(publishedAt.isAfter(now) ? now : publishedAt);
        }
        if (status == TripStatus.CANCELLED) {
            trip.setCancelledAt(departure.minusHours(1));
            trip.setCancelReason("Chuyến mẫu đã hủy");
        }
        if (status == TripStatus.RUNNING || status == TripStatus.COMPLETED) {
            trip.setActualDepartureAt(departure);
        }
        if (status == TripStatus.COMPLETED) {
            trip.setActualArrivalAt(arrival);
        }
        tripRepository.saveAndFlush(trip);
        for (int i = 0; i < crew.size(); i++) {
            TripDriver assignment = new TripDriver();
            assignment.setTrip(trip);
            assignment.setDriver(crew.get(i));
            assignment.setRole(i == 0 ? RoleDriver.PRIMARY : RoleDriver.RELIEF);
            tripDriverRepository.save(assignment);
        }
    }

    private Route reverseRoute(String code, String name, int price, List<Station> stations, int[] km, int[] minutes) {
        var reverse = new ArrayList<>(stations);
        Collections.reverse(reverse);
        int[] reverseKm = new int[km.length];
        int[] reverseMinutes = new int[minutes.length];
        for (int i = 0; i < km.length; i++) {
            reverseKm[i] = km[km.length - 1] - km[km.length - 1 - i];
            reverseMinutes[i] = minutes[minutes.length - 1] - minutes[minutes.length - 1 - i];
        }
        return route(code, name, price, RouteStatus.ACTIVE, reverse, reverseKm, reverseMinutes);
    }

    private Station station(String name, String address, StationType type, StationStatus status) {
        return stationRepository.findAll()
                .stream()
                .filter(station -> station.getName().equals(name))
                .findFirst()
                .orElseGet(() -> {
                    Station station = stationRepository
                            .save(Station.builder().name(name).type(type).status(status).build());
                    stationAddressRepository.save(StationAddress.builder()
                            .station(station)
                            .address(address)
                            .effectiveFromAt(LocalDateTime.of(2020, 1, 1, 0, 0))
                            .build());
                    return station;
                });
    }

    // Tạo tuyến và chuỗi trạm tích lũy đúng chiều hành trình
    private Route route(String code, String name, int price, RouteStatus status, List<Station> points, int[] km,
            int[] minutes) {
        var existing = routeRepository.findAll()
                .stream()
                .filter(r -> r.getCode().equals(code) && r.getVersionNo() == 1)
                .findFirst();
        if (existing.isPresent()) {
            return existing.get();
        }
        Route route = routeRepository
                .saveAndFlush(Route.builder().code(code).versionNo(1).name(name).basePrice(BigDecimal.valueOf(price))
                        .effectiveFromAt(LocalDateTime.of(2020, 1, 1, 0, 0)).status(status).build());
        for (int i = 0; i < points.size(); i++) {
            boolean active = points.get(i).getStatus() == StationStatus.ACTIVE;
            routeStopRepository.save(RouteStop.builder()
                    .route(route)
                    .station(points.get(i))
                    .stopOrder(i + 1)
                    .distanceKm(BigDecimal.valueOf(km[i]))
                    .offsetMinutes(minutes[i])
                    .allowPickup(active && i < points.size() - 1)
                    .allowDropOff(active && i > 0)
                    .build());
        }
        routeStopRepository.flush();
        return route;
    }

    // Mỗi lượt có phương tiện riêng để tránh lịch xe bị chồng lấn
    private Vehicle vehicle(int index, SeedTrip definition) {
        String plate = "77B-900.%02d".formatted(index + 1);
        return vehicle(plate, definition.type(), definition.capacity(), definition.vehicleStatus());
    }

    private Vehicle vehicle(String plate, ServiceType type, int capacity, VehicleStatus status) {
        return vehicleRepository.findByLicensePlate(plate)
                .orElseGet(() -> vehicleRepository.save(Vehicle.builder()
                        .licensePlate(plate)
                        .type(type)
                        .capacity(capacity)
                        .status(status)
                        .build()));
    }

    // Tạo cặp tài xế độc lập cho các chuyến đã được phân công
    private Driver driver(int index, LocalDate today) {
        String phone = String.format("0909%06d", index + 1);
        String[] names = {
                "Nguyễn Văn Minh", "Trần Quốc Hùng", "Lê Hoàng Nam", "Phạm Thanh Sơn",
                "Võ Đức Thành", "Đặng Văn Hải", "Bùi Hữu Phúc", "Nguyễn Minh Tuấn"
        };
        return driverRepository.findByPhone(phone)
                .orElseGet(() -> driverRepository.save(Driver.builder()
                        .fullName(names[index % names.length] + " " + (index / 8 + 1))
                        .phone(phone)
                        .licenseNumber(String.format("SEED-GPLX-%04d", index + 1))
                        .licenseClass("D")
                        .licenseExpiryOn(today.plusYears(3))
                        .status(DriverStatus.ACTIVE)
                        .build()));
    }

    private record DemoLine(
            String code,
            Route outbound,
            Route inbound,
            LocalTime outboundTime,
            LocalTime returnTime,
            int returnDay,
            ServiceType type,
            int capacity,
            int price
    ) {
    }

    private record SeedTrip(
            Route route,
            LocalDateTime departure,
            ServiceType type,
            int capacity,
            int price,
            TripStatus status,
            SaleStatus saleStatus,
            VehicleStatus vehicleStatus
    ) {
    }
}

// Khởi tạo bến xe, tuyến, phương tiện, tài xế và chuyến xe gần với vận hành thực tế cho môi trường local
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

/**
 * Dữ liệu mẫu mô phỏng vận hành thực tế:
 * - Địa chỉ bến xe được đối chiếu với nguồn công khai khi có thông tin xác minh.
 * - Khung giờ, quãng đường, thời gian chạy và giá vé là dữ liệu mô phỏng.
 * - Mỗi tuyến có nhiều khung giờ/ngày, loại xe và giá vé khác nhau (giường nằm, limousine, ghế ngồi).
 * - Mỗi khung giờ có xe riêng (biển số 51B), cặp tài xế riêng (tên, SĐT, GPLX hạng E).
 * - Giữ lại nhóm chuyến SEED-xx để test các trạng thái biên (DRAFT, PAUSED, CLOSED, CANCELLED, RUNNING...).
 */
@Component
@Profile("local")
@ConditionalOnProperty(prefix = "futa.seed", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class DatabaseSeeder implements ApplicationRunner {
    private static final String LOCK_NAME = "futa_transport_seed_lock";
    private static final String FIXED_PREFIX = "SEED-";
    private static final String TIMETABLE_PREFIX = "FUTA-";
    private static final LocalDateTime INITIAL_ADDRESS_AT = LocalDate.of(2020, 1, 1).atStartOfDay();
    // Tài xế của lịch chạy theo ngày bắt đầu từ chỉ số này để không trùng nhóm chuyến SEED-xx
    private static final int TIMETABLE_DRIVER_OFFSET = 100;
    private static final String[] FIXED_DRIVER_NAMES = { "Nguyễn Văn Minh", "Trần Quốc Hùng", "Lê Hoàng Nam",
            "Phạm Thanh Sơn", "Võ Đức Thành", "Đặng Văn Hải", "Bùi Hữu Phúc", "Nguyễn Minh Tuấn" };

    private static final String[] PHONE_PREFIXES = { "0903", "0909", "0912", "0938", "0977", "0987", "0913", "0942" };
    private static final String[] FAMILY_NAMES = {
            "Nguyễn", "Trần", "Lê", "Phạm", "Huỳnh", "Võ", "Đặng", "Bùi", "Đỗ", "Hồ" };
    private static final String[] MIDDLE_NAMES = {
            "Văn", "Hữu", "Minh", "Quốc", "Thanh", "Đức", "Công", "Ngọc" };
    private static final String[] GIVEN_NAMES = {
            "Hùng", "Nam", "Sơn", "Thành", "Hải", "Phúc", "Tuấn", "Long", "Khoa", "Dũng", "Trung", "Hiếu" };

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
        Integer locked = jdbcTemplate.queryForObject("SELECT GET_LOCK('" + LOCK_NAME + "', 30)", Integer.class);
        if (!Integer.valueOf(1).equals(locked)) {
            throw new IllegalStateException("Khong lay duoc khoa khoi tao du lieu mau Transport");
        }
        try {
            seed();
        } finally {
            jdbcTemplate.queryForObject("SELECT RELEASE_LOCK('" + LOCK_NAME + "')", Integer.class);
        }
    }

    private void seed() {
        LocalDateTime now = LocalDateTime.now(transportClock).withSecond(0).withNano(0);
        LocalDate today = now.toLocalDate();

        Map<String, Station> stations = seedStations();
        Catalog catalog = seedRoutes(stations);
        int reconciled = reconcileSeedTrips(now);

        // Nhóm chuyến cố định phục vụ test trạng thái biên; giá vé lấy đúng theo định nghĩa
        var definitions = List.of(
                open(catalog.bd().outbound(), now.plusHours(2), ServiceType.BERTH, 34, 380000),
                open(catalog.bd().outbound(), now.plusHours(7), ServiceType.LIMOUSINE, 22, 480000),
                open(catalog.bd().outbound(), today.plusDays(1).atTime(7, 30), ServiceType.LIMOUSINE, 22, 480000),
                open(catalog.bd().outbound(), today.plusDays(1).atTime(17, 30), ServiceType.BERTH, 34, 390000),
                open(catalog.bd().outbound(), today.plusDays(1).atTime(20, 30), ServiceType.BERTH, 34, 380000),
                open(catalog.bd().outbound(), today.plusDays(1).atTime(22, 15), ServiceType.BERTH, 34, 400000),
                open(catalog.bd().outbound(), today.plusDays(1).atTime(13, 45), ServiceType.BERTH, 34, 380000),
                open(catalog.bd().outbound(), today.plusDays(1).atTime(18, 30), ServiceType.LIMOUSINE, 22, 480000),
                open(catalog.bd().inbound(), today.plusDays(1).atTime(8, 30), ServiceType.BERTH, 34, 380000),
                open(catalog.bd().inbound(), today.plusDays(1).atTime(20, 0), ServiceType.LIMOUSINE, 22, 480000),
                open(catalog.nt().outbound(), today.plusDays(2).atTime(9, 0), ServiceType.BERTH, 34, 290000),
                open(catalog.dl().outbound(), today.plusDays(2).atTime(15, 30), ServiceType.LIMOUSINE, 22, 360000),
                open(catalog.dn().outbound(), today.plusDays(2).atTime(18, 0), ServiceType.BERTH, 34, 520000),
                // Chuyến nháp, xe đang bảo dưỡng
                new SeedTrip(catalog.bd().outbound(), today.plusDays(1).atTime(12, 0), ServiceType.BERTH, 34, 380000,
                        TripStatus.DRAFT, SaleStatus.NOT_OPEN, VehicleStatus.MAINTENANCE),
                // Tạm dừng bán vé
                new SeedTrip(catalog.bd().outbound(), today.plusDays(1).atTime(14, 0), ServiceType.LIMOUSINE, 22,
                        480000, TripStatus.SCHEDULED, SaleStatus.PAUSED, VehicleStatus.ACTIVE),
                // Đã đóng bán vé
                new SeedTrip(catalog.bd().outbound(), today.plusDays(1).atTime(16, 0), ServiceType.SEAT, 45, 300000,
                        TripStatus.SCHEDULED, SaleStatus.CLOSED, VehicleStatus.ACTIVE),
                // Đã hoàn thành: khởi hành 20 giờ trước, tuyến chạy 14 giờ
                new SeedTrip(catalog.bd().inbound(), now.minusHours(20), ServiceType.BERTH, 34, 380000,
                        TripStatus.COMPLETED, SaleStatus.CLOSED, VehicleStatus.ACTIVE),
                // Đang chạy: khởi hành 5 giờ trước
                new SeedTrip(catalog.bd().outbound(), now.minusHours(5), ServiceType.BERTH, 34, 380000,
                        TripStatus.RUNNING, SaleStatus.CLOSED, VehicleStatus.ACTIVE),
                new SeedTrip(catalog.bd().outbound(), today.plusDays(2).atTime(17, 0), ServiceType.LIMOUSINE, 22,
                        480000, TripStatus.CANCELLED, SaleStatus.CLOSED, VehicleStatus.ACTIVE),
                new SeedTrip(catalog.paused(), today.plusDays(1).atTime(11, 0), ServiceType.SEAT, 45, 300000,
                        TripStatus.DRAFT, SaleStatus.NOT_OPEN, VehicleStatus.INACTIVE));

        int inserted = 0;
        int refreshed = 0;
        alignFixedDriverPhones(definitions.size() * 2);
        for (int i = 0; i < definitions.size(); i++) {
            String code = FIXED_PREFIX + String.format("%02d", i + 1);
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
                    Duration shift = Duration.between(existing.getDepartureAt(), existing.getArrivalAt());
                    existing.setDepartureAt(definitions.get(i).departure());
                    existing.setArrivalAt(existing.getDepartureAt().plus(shift));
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
            List<Driver> crew = d.status() == TripStatus.DRAFT
                    ? List.of()
                    : List.of(driver(i * 2, today), driver(i * 2 + 1, today));
            saveTrip(code, d.route(), d.departure(), d.departure().plusMinutes(duration), vehicle,
                    BigDecimal.valueOf(d.price()), d.status(), d.saleStatus(), crew, now, 1);
            inserted++;
        }
        int timetableTrips = seedTimetable(catalog, now);
        log.info("DatabaseSeeder: tao {} chuyen co dinh, {} chuyen theo lich ngay, doi lich {} chuyen nhap,"
                        + " cap nhat trang thai {} chuyen mau cu.",
                inserted, timetableTrips, refreshed, reconciled);
    }

    private int reconcileSeedTrips(LocalDateTime now) {
        int updated = 0;
        for (Trip trip : tripRepository.findLockedSeedCandidates(
                List.of(TripStatus.SCHEDULED, TripStatus.RUNNING), now)) {
            if (!matchesSeedTrip(trip) || !trip.getDepartureAt().equals(trip.getEstimatedDepartureAt())
                    || !trip.getArrivalAt().equals(trip.getEstimatedArrivalAt())
                    || trip.getPublishedAt() == null || trip.getPublishedAt().isAfter(trip.getDepartureAt())
                    || (trip.getActualDepartureAt() != null
                            && !trip.getActualDepartureAt().equals(trip.getDepartureAt()))) {
                continue;
            }
            if (!trip.getArrivalAt().isAfter(now)) {
                trip.setSaleStatus(SaleStatus.CLOSED);
                trip.setStatus(TripStatus.COMPLETED);
                trip.setActualDepartureAt(trip.getDepartureAt());
                trip.setActualArrivalAt(trip.getArrivalAt());
                updated++;
            } else if (trip.getStatus() == TripStatus.SCHEDULED && trip.getSaleStatus() == SaleStatus.OPEN) {
                trip.setSaleStatus(SaleStatus.CLOSED);
                trip.setStatus(TripStatus.RUNNING);
                trip.setActualDepartureAt(trip.getDepartureAt());
                updated++;
            }
        }
        return updated;
    }

    private boolean matchesSeedTrip(Trip trip) {
        if (trip.getVehicle() == null) {
            return false;
        }
        String code = trip.getCode();
        String plate = trip.getVehicle().getLicensePlate();
        String date = trip.getDepartureAt().format(DateTimeFormatter.BASIC_ISO_DATE);
        String routeCode = trip.getRoute().getCode();
        if (code.matches("SEED-(0[1-9]|1[0-9]|20)")) {
            String number = code.substring(FIXED_PREFIX.length());
            return routeCode.matches("(SEED|FUTA)-[A-Z]+-[A-Z]+")
                    && (plate.equals("51B-190." + number) || plate.equals("77B-900." + number));
        }
        if (code.matches("FUTA-" + date + "-(BD|NT|DL|VT|CT|TN|DN)[1-3]-(DI|VE)")) {
            return routeCode.startsWith(TIMETABLE_PREFIX) && plate.matches("51B-21[01]\\.[0-9]{2}");
        }
        return code.matches("DEMO-" + date + "-(BD|NT|DL|VT|CT)-(DI|VE)")
                && routeCode.matches("(SEED|DEMO)-[A-Z]+-[A-Z]+") && plate.matches("51B-980\\.[0-9]{2}");
    }

    // ------------------------------------------------------------------------------------------
    // Bến xe, điểm đón
    // ------------------------------------------------------------------------------------------

    private Map<String, Station> seedStations() {
        Map<String, Station> s = new LinkedHashMap<>();
        s.put("MIEN_DONG", station("Bến xe Miền Đông mới",
                "501 Hoàng Hữu Nam, P. Long Bình, TP. Thủ Đức, TP. Hồ Chí Minh",
                StationType.TERMINAL, StationStatus.ACTIVE));
        s.put("MIEN_TAY", station("Bến xe Miền Tây",
                "395 Kinh Dương Vương, P. An Lạc, Q. Bình Tân, TP. Hồ Chí Minh",
                StationType.TERMINAL, StationStatus.ACTIVE));
        s.put("AN_SUONG", station("Bến xe An Sương",
                "Quốc lộ 22, X. Bà Điểm, H. Hóc Môn, TP. Hồ Chí Minh",
                StationType.TERMINAL, StationStatus.ACTIVE));
        s.put("CU_CHI", station("Điểm đón Củ Chi",
                "Quốc lộ 22, H. Củ Chi, TP. Hồ Chí Minh", StationType.ROAD_STOP, StationStatus.ACTIVE));
        s.put("TAY_NINH", station("Bến xe Tây Ninh",
                "Đường 30 Tháng 4, TP. Tây Ninh, Tây Ninh", StationType.TERMINAL, StationStatus.ACTIVE));
        s.put("DAU_GIAY", station("Điểm dừng chân Dầu Giây",
                "Quốc lộ 1A, H. Thống Nhất, Đồng Nai", StationType.ROAD_STOP, StationStatus.ACTIVE));
        s.put("PHAN_THIET", station("Điểm đón Phan Thiết",
                "Quốc lộ 1A, TP. Phan Thiết, Bình Thuận", StationType.ROAD_STOP, StationStatus.ACTIVE));
        s.put("NHA_TRANG", station("Bến xe phía Nam Nha Trang",
                "Đường 23/10, X. Vĩnh Phương, TP. Nha Trang, Khánh Hòa",
                StationType.TERMINAL, StationStatus.ACTIVE));
        s.put("TUY_HOA", station("Bến xe Nam Tuy Hòa",
                "Quốc lộ 1A, TP. Tuy Hòa, Phú Yên", StationType.TERMINAL, StationStatus.ACTIVE));
        s.put("PHU_TAI", station("Văn phòng Phú Tài (tạm ngưng)",
                "Quốc lộ 1A, khu vực Phú Tài, Quy Nhơn", StationType.OFFICE, StationStatus.INACTIVE));
        s.put("QUY_NHON", station("Văn phòng Quy Nhơn",
                "207 Tây Sơn, TP. Quy Nhơn, Bình Định", StationType.OFFICE, StationStatus.ACTIVE));
        s.put("AN_NHON", station("Bến xe An Nhơn (Bình Định)",
                "Quốc lộ 1A, TX. An Nhơn, Bình Định", StationType.TERMINAL, StationStatus.ACTIVE));
        s.put("BAO_LOC", station("Điểm đón Bảo Lộc",
                "Quốc lộ 20, TP. Bảo Lộc, Lâm Đồng", StationType.ROAD_STOP, StationStatus.ACTIVE));
        s.put("DA_LAT", station("Bến xe liên tỉnh Đà Lạt",
                "01 Tô Hiến Thành, TP. Đà Lạt, Lâm Đồng", StationType.TERMINAL, StationStatus.ACTIVE));
        s.put("DA_NANG", station("Bến xe trung tâm Đà Nẵng",
                "201 Tôn Đức Thắng, P. Hòa Minh, Q. Liên Chiểu, Đà Nẵng",
                StationType.TERMINAL, StationStatus.ACTIVE));
        s.put("LONG_THANH", station("Điểm đón Long Thành",
                "Quốc lộ 51, H. Long Thành, Đồng Nai", StationType.ROAD_STOP, StationStatus.ACTIVE));
        s.put("VUNG_TAU", station("Bến xe Vũng Tàu",
                "192 Nam Kỳ Khởi Nghĩa, P. 3, TP. Vũng Tàu, Bà Rịa - Vũng Tàu",
                StationType.TERMINAL, StationStatus.ACTIVE));
        s.put("CAI_BE", station("Điểm đón Cái Bè",
                "Quốc lộ 1, H. Cái Bè, Tiền Giang", StationType.ROAD_STOP, StationStatus.ACTIVE));
        s.put("CAN_THO", station("Bến xe trung tâm Cần Thơ",
                "Quốc lộ 1A, P. Hưng Thạnh, Q. Cái Răng, TP. Cần Thơ", StationType.TERMINAL, StationStatus.ACTIVE));
        refreshStationAddresses();
        return s;
    }

    private void refreshStationAddresses() {
        refreshSeedAddress("Bến xe Miền Đông mới",
                "501 Hoàng Hữu Nam, P. Long Bình, TP. Thủ Đức, TP. Hồ Chí Minh",
                "501 Hoàng Hữu Nam, phường Long Bình, Thành phố Hồ Chí Minh", LocalDate.of(2025, 8, 19));
        String mienTay = "395 Kinh Dương Vương, phường An Lạc, Thành phố Hồ Chí Minh";
        LocalDate mienTayEffective = LocalDate.of(2025, 7, 1);
        refreshSeedAddress("Bến xe Miền Tây",
                "395 Kinh Dương Vương, P. An Lạc, Q. Bình Tân, TP. Hồ Chí Minh", mienTay, mienTayEffective);
        refreshSeedAddress("Bến xe Miền Tây (TP. Hồ Chí Minh)",
                "395 Kinh Dương Vương, TP. Hồ Chí Minh", mienTay, mienTayEffective);
        String anSuong = "16 Lê Quang Đạo, ấp Đông Lân 9, xã Bà Điểm, Thành phố Hồ Chí Minh";
        LocalDate anSuongVerified = LocalDate.of(2026, 9, 10);
        refreshSeedAddress("Bến xe An Sương",
                "Quốc lộ 22, X. Bà Điểm, H. Hóc Môn, TP. Hồ Chí Minh", anSuong, anSuongVerified);
        refreshSeedAddress("Bến xe An Sương (TP. Hồ Chí Minh)",
                "Quốc lộ 22, TP. Hồ Chí Minh", anSuong, anSuongVerified);
        refreshSeedAddress("Văn phòng Quy Nhơn",
                "207 Tây Sơn, TP. Quy Nhơn, Bình Định",
                "207 Tây Sơn, phường Quy Nhơn Nam, tỉnh Gia Lai", LocalDate.of(2025, 10, 26));
        refreshSeedAddress("Văn phòng Quy Nhơn",
                "207 Tây Sơn, Quy Nhơn, Bình Định",
                "207 Tây Sơn, phường Quy Nhơn Nam, tỉnh Gia Lai", LocalDate.of(2025, 10, 26));
    }

    private void refreshSeedAddress(String name, String previous, String current, LocalDate effectiveOn) {
        for (Station candidate : stationRepository.findAllByName(name)) {
            var locked = stationRepository.findLockedById(candidate.getId());
            if (locked.isEmpty() || !name.equals(locked.get().getName())) {
                continue;
            }
            Station station = locked.get();
            var history = stationAddressRepository.findByStationIdOrderByEffectiveFromAtDesc(station.getId());
            if (history.size() != 1 || !previous.equals(history.getFirst().getAddress())
                    || !INITIAL_ADDRESS_AT.equals(history.getFirst().getEffectiveFromAt())) {
                continue;
            }
            stationAddressRepository.save(StationAddress.builder()
                    .station(station)
                    .address(current)
                    .effectiveFromAt(effectiveOn.atStartOfDay())
                    .build());
        }
    }

    // ------------------------------------------------------------------------------------------
    // Tuyến
    // ------------------------------------------------------------------------------------------

    private Catalog seedRoutes(Map<String, Station> s) {
        // TP.HCM - Bình Định: ~680 km, ~14 giờ, có dừng Phan Thiết, Nha Trang, Tuy Hòa
        RoutePair bd = pair("FUTA-HCM-BD", "TP. Hồ Chí Minh → Bình Định",
                "FUTA-BD-HCM", "Bình Định → TP. Hồ Chí Minh", 380000,
                stops(s, "MIEN_DONG", "PHAN_THIET", "NHA_TRANG", "TUY_HOA", "PHU_TAI", "QUY_NHON", "AN_NHON"),
                new int[] { 0, 190, 440, 560, 640, 660, 680 },
                new int[] { 0, 240, 500, 630, 760, 790, 840 });
        // TP.HCM - Nha Trang: ~440 km, ~8,5 giờ
        RoutePair nt = pair("FUTA-HCM-NT", "TP. Hồ Chí Minh → Nha Trang",
                "FUTA-NT-HCM", "Nha Trang → TP. Hồ Chí Minh", 290000,
                stops(s, "MIEN_DONG", "PHAN_THIET", "NHA_TRANG"),
                new int[] { 0, 190, 440 }, new int[] { 0, 240, 510 });
        // TP.HCM - Đà Lạt: ~305 km qua Dầu Giây, Bảo Lộc, ~7 giờ
        RoutePair dl = pair("FUTA-HCM-DL", "TP. Hồ Chí Minh → Đà Lạt",
                "FUTA-DL-HCM", "Đà Lạt → TP. Hồ Chí Minh", 330000,
                stops(s, "MIEN_DONG", "DAU_GIAY", "BAO_LOC", "DA_LAT"),
                new int[] { 0, 55, 190, 305 }, new int[] { 0, 75, 240, 420 });
        // TP.HCM - Đà Nẵng: ~960 km, ~21 giờ
        RoutePair dn = pair("FUTA-HCM-DN", "TP. Hồ Chí Minh → Đà Nẵng",
                "FUTA-DN-HCM", "Đà Nẵng → TP. Hồ Chí Minh", 520000,
                stops(s, "MIEN_DONG", "NHA_TRANG", "QUY_NHON", "DA_NANG"),
                new int[] { 0, 440, 660, 960 }, new int[] { 0, 500, 790, 1260 });
        // TP.HCM - Vũng Tàu: ~105 km, ~2,5 giờ
        RoutePair vt = pair("FUTA-HCM-VT", "TP. Hồ Chí Minh → Vũng Tàu",
                "FUTA-VT-HCM", "Vũng Tàu → TP. Hồ Chí Minh", 170000,
                stops(s, "MIEN_DONG", "LONG_THANH", "VUNG_TAU"),
                new int[] { 0, 45, 105 }, new int[] { 0, 60, 150 });
        // TP.HCM - Cần Thơ: ~170 km, ~4 giờ
        RoutePair ct = pair("FUTA-HCM-CT", "TP. Hồ Chí Minh → Cần Thơ",
                "FUTA-CT-HCM", "Cần Thơ → TP. Hồ Chí Minh", 170000,
                stops(s, "MIEN_TAY", "CAI_BE", "CAN_THO"),
                new int[] { 0, 105, 170 }, new int[] { 0, 140, 240 });
        // TP.HCM - Tây Ninh: ~100 km, ~2,5 giờ
        RoutePair tn = pair("FUTA-HCM-TN", "TP. Hồ Chí Minh → Tây Ninh",
                "FUTA-TN-HCM", "Tây Ninh → TP. Hồ Chí Minh", 110000,
                stops(s, "AN_SUONG", "CU_CHI", "TAY_NINH"),
                new int[] { 0, 35, 100 }, new int[] { 0, 50, 150 });
        // Tuyến ngưng khai thác để kiểm tra bộ lọc trạng thái
        Route paused = route("FUTA-HCM-BD-INACTIVE", "TP. Hồ Chí Minh → Bình Định (ngưng khai thác)", 380000,
                RouteStatus.INACTIVE, stops(s, "MIEN_DONG", "QUY_NHON"),
                new int[] { 0, 660 }, new int[] { 0, 790 });
        return new Catalog(bd, nt, dl, dn, vt, ct, tn, paused);
    }

    private List<Station> stops(Map<String, Station> stations, String... keys) {
        List<Station> result = new ArrayList<>();
        for (String key : keys) {
            result.add(Objects.requireNonNull(stations.get(key), "Thieu tram " + key));
        }
        return result;
    }

    private RoutePair pair(String outCode, String outName, String inCode, String inName, int price,
            List<Station> stations, int[] km, int[] minutes) {
        Route outbound = route(outCode, outName, price, RouteStatus.ACTIVE, stations, km, minutes);
        Route inbound = reverseRoute(inCode, inName, price, stations, km, minutes);
        return new RoutePair(outbound, inbound);
    }

    // ------------------------------------------------------------------------------------------
    // Lịch chạy theo ngày
    // ------------------------------------------------------------------------------------------

    private int seedTimetable(Catalog catalog, LocalDateTime now) {
        int[] cursor = { 0 };
        var lines = List.of(
                // Đêm: giường nằm; ngày: limousine. Chiều về hôm sau vì xe cần nghỉ sau hành trình dài
                line("BD", catalog.bd(), cursor,
                        new Slot(LocalTime.of(7, 0), LocalTime.of(7, 0), 1, ServiceType.LIMOUSINE, 22, 480000),
                        new Slot(LocalTime.of(19, 30), LocalTime.of(17, 0), 1, ServiceType.BERTH, 34, 380000),
                        new Slot(LocalTime.of(21, 30), LocalTime.of(18, 30), 1, ServiceType.BERTH, 34, 385000)),
                line("NT", catalog.nt(), cursor,
                        new Slot(LocalTime.of(6, 30), LocalTime.of(17, 0), 0, ServiceType.BERTH, 34, 290000),
                        new Slot(LocalTime.of(9, 30), LocalTime.of(20, 0), 0, ServiceType.LIMOUSINE, 22, 380000),
                        new Slot(LocalTime.of(21, 30), LocalTime.of(21, 0), 1, ServiceType.BERTH, 34, 300000)),
                line("DL", catalog.dl(), cursor,
                        new Slot(LocalTime.of(6, 0), LocalTime.of(15, 0), 0, ServiceType.LIMOUSINE, 22, 360000),
                        new Slot(LocalTime.of(8, 30), LocalTime.of(17, 30), 0, ServiceType.LIMOUSINE, 22, 360000),
                        new Slot(LocalTime.of(22, 30), LocalTime.of(21, 30), 1, ServiceType.BERTH, 34, 300000)),
                line("VT", catalog.vt(), cursor,
                        new Slot(LocalTime.of(5, 30), LocalTime.of(10, 0), 0, ServiceType.LIMOUSINE, 22, 170000),
                        new Slot(LocalTime.of(11, 0), LocalTime.of(15, 30), 0, ServiceType.LIMOUSINE, 22, 170000),
                        new Slot(LocalTime.of(16, 30), LocalTime.of(20, 30), 0, ServiceType.LIMOUSINE, 22, 180000)),
                line("CT", catalog.ct(), cursor,
                        new Slot(LocalTime.of(5, 30), LocalTime.of(10, 30), 0, ServiceType.SEAT, 45, 170000),
                        new Slot(LocalTime.of(7, 0), LocalTime.of(13, 30), 0, ServiceType.LIMOUSINE, 22, 230000),
                        new Slot(LocalTime.of(13, 0), LocalTime.of(18, 30), 0, ServiceType.SEAT, 45, 170000)),
                line("TN", catalog.tn(), cursor,
                        new Slot(LocalTime.of(6, 0), LocalTime.of(10, 30), 0, ServiceType.SEAT, 45, 110000),
                        new Slot(LocalTime.of(14, 0), LocalTime.of(18, 30), 0, ServiceType.SEAT, 45, 110000)),
                // Thêm sau các tuyến cũ để giữ phân bổ xe và tài xế theo chỉ số.
                line("DN", catalog.dn(), cursor,
                        new Slot(LocalTime.of(16, 30), LocalTime.of(17, 0), 1, ServiceType.BERTH, 34, 520000)));

        Map<Long, Integer> durations = seedSegments(catalog.allRoutes());
        int created = 0;
        LocalDate today = now.toLocalDate();
        for (LocalDate day = today.minusDays(4); !day.isAfter(today.plusDays(6)); day = day.plusDays(1)) {
            for (TimetableLine line : lines) {
                for (int k = 0; k < line.slots().size(); k++) {
                    Slot slot = line.slots().get(k);
                    int slotIndex = line.slotOffset() + k;
                    String tag = line.code() + (k + 1);
                    created += seedLeg(tag, line.routes().outbound(), slot, slotIndex,
                            day.atTime(slot.outboundTime()), day, true, durations, now);
                    created += seedLeg(tag, line.routes().inbound(), slot, slotIndex,
                            day.atTime(slot.returnTime()), day.minusDays(slot.returnDay()), false, durations, now);
                }
            }
        }
        return created;
    }

    private TimetableLine line(String code, RoutePair routes, int[] cursor, Slot... slots) {
        TimetableLine line = new TimetableLine(code, routes, List.of(slots), cursor[0]);
        cursor[0] += slots.length;
        return line;
    }

    private int seedLeg(String tag, Route route, Slot slot, int slotIndex, LocalDateTime departure,
            LocalDate rotationDay, boolean outbound, Map<Long, Integer> durations, LocalDateTime now) {
        String code = TIMETABLE_PREFIX + departure.format(DateTimeFormatter.BASIC_ISO_DATE) + "-" + tag
                + (outbound ? "-DI" : "-VE");
        int duration = durations.getOrDefault(route.getId(), 0);
        if (tripRepository.existsByCode(code) || route.getStatus() != RouteStatus.ACTIVE || duration <= 0) return 0;
        LocalDateTime arrival = departure.plusMinutes(duration);

        // Mỗi khung giờ có 2 xe và 2 cặp tài xế luân phiên theo ngày chẵn/lẻ
        int rotation = Math.floorMod(rotationDay.toEpochDay(), 2);
        int vehicleIndex = slotIndex * 2 + rotation;
        String plate = "51B-%03d.%02d".formatted(210 + vehicleIndex / 50, 11 + vehicleIndex % 50);
        Vehicle vehicle = vehicle(plate, slot.type(), slot.capacity(), VehicleStatus.ACTIVE);
        int driverIndex = TIMETABLE_DRIVER_OFFSET + vehicleIndex * 2;
        List<Driver> crew = List.of(driver(driverIndex, now.toLocalDate()), driver(driverIndex + 1, now.toLocalDate()));
        if (vehicle.getStatus() != VehicleStatus.ACTIVE || vehicle.getType() != slot.type()
                || vehicle.getCapacity() != slot.capacity()
                || crew.stream().anyMatch(driver -> driver.getStatus() != DriverStatus.ACTIVE
                        || driver.licenseExpiredOn(departure.toLocalDate()))) return 0;

        List<TripStatus> timed = List.of(TripStatus.SCHEDULED, TripStatus.RUNNING, TripStatus.COMPLETED);
        if (overlaps(tripRepository.findByVehicleIdAndStatusIn(vehicle.getId(), timed), departure, arrival)
                || crew.stream().anyMatch(driver -> overlaps(
                        tripRepository.findByDriverAndStatuses(driver.getId(), timed), departure, arrival))) return 0;

        // Giá cuối tuần (thứ Sáu, Chủ nhật) cao hơn ngày thường
        int premium = departure.getDayOfWeek() == DayOfWeek.FRIDAY || departure.getDayOfWeek() == DayOfWeek.SUNDAY
                ? 20000 : 0;

        TripStatus status;
        SaleStatus saleStatus;
        if (!arrival.isAfter(now)) {
            status = TripStatus.COMPLETED;
            saleStatus = SaleStatus.CLOSED;
        } else if (!departure.isAfter(now)) {
            status = TripStatus.RUNNING;
            saleStatus = SaleStatus.CLOSED;
        } else {
            status = TripStatus.SCHEDULED;
            // Đóng bán vé khi còn dưới 30 phút trước giờ xuất bến
            saleStatus = departure.isBefore(now.plusMinutes(30)) ? SaleStatus.CLOSED : SaleStatus.OPEN;
        }
        saveTrip(code, route, departure, arrival, vehicle, BigDecimal.valueOf(slot.price() + premium),
                status, saleStatus, crew, now, 7);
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

    private Map<Long, Integer> seedSegments(List<Route> routes) {
        Map<Long, Integer> durations = new HashMap<>();
        Set<List<Long>> pairs = new HashSet<>();
        for (StationSegment segment : stationSegmentRepository.findAll()) {
            pairs.add(List.of(segment.getFromStation().getId(), segment.getToStation().getId()));
        }
        for (Route route : routes) {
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
        return durations;
    }

    // ------------------------------------------------------------------------------------------
    // Chuyến, tuyến, bến, xe, tài xế
    // ------------------------------------------------------------------------------------------

    private void saveTrip(String code, Route route, LocalDateTime departure, LocalDateTime arrival, Vehicle vehicle,
            BigDecimal price, TripStatus status, SaleStatus saleStatus, List<Driver> crew, LocalDateTime now,
            int publishLeadDays) {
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
            LocalDateTime publishedAt = departure.minusDays(publishLeadDays);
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
        return stationRepository.findAllByName(name)
                .stream()
                .filter(station -> station.getName().equals(name))
                .findFirst()
                .orElseGet(() -> {
                    Station station = stationRepository
                            .save(Station.builder().name(name).type(type).status(status).build());
                    stationAddressRepository.save(StationAddress.builder()
                            .station(station)
                            .address(address)
                            .effectiveFromAt(INITIAL_ADDRESS_AT)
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

    // Mỗi chuyến cố định có phương tiện riêng để tránh lịch xe bị chồng lấn
    private Vehicle vehicle(int index, SeedTrip definition) {
        String plate = "51B-190.%02d".formatted(index + 1);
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

    private void alignFixedDriverPhones(int count) {
        for (int index = 0; index < count; index++) {
            var existing = driverRepository.findByPhone(generatedDriverPhone(index));
            String fixedPhone = fixedDriverPhone(index);
            if (existing.isPresent() && driverLicense(index).equals(existing.get().getLicenseNumber())
                    && driverRepository.findByPhone(fixedPhone).isEmpty()) {
                // Giữ nguyên ID và phân công của tài xế được tạo bởi bộ seed trước.
                existing.get().setPhone(fixedPhone);
            }
        }
    }

    // Tạo tài xế theo chỉ số: tên, số điện thoại và GPLX hạng E cố định theo chỉ số
    private Driver driver(int index, LocalDate today) {
        // Auth dùng cùng số điện thoại cho driver(index + 1).
        boolean fixed = index < TIMETABLE_DRIVER_OFFSET;
        String phone = fixed ? fixedDriverPhone(index) : generatedDriverPhone(index);
        String fullName = fixed ? FIXED_DRIVER_NAMES[index % FIXED_DRIVER_NAMES.length] + " " + (index / 8 + 1)
                : FAMILY_NAMES[index % FAMILY_NAMES.length]
                + " " + MIDDLE_NAMES[(index / 3) % MIDDLE_NAMES.length]
                + " " + GIVEN_NAMES[(index * 5 + index / 12) % GIVEN_NAMES.length];
        return driverRepository.findByPhone(phone)
                .orElseGet(() -> driverRepository.save(Driver.builder()
                        .fullName(fullName)
                        .phone(phone)
                        .licenseNumber(driverLicense(index))
                        .licenseClass("E")
                        .licenseExpiryOn(today.plusMonths(18 + (index % 5) * 6L))
                        .status(DriverStatus.ACTIVE)
                        .build()));
    }

    private static String fixedDriverPhone(int index) {
        return "0909%06d".formatted(index + 1);
    }

    private static String generatedDriverPhone(int index) {
        return PHONE_PREFIXES[index % PHONE_PREFIXES.length]
                + "%06d".formatted((index * 7919 + 123457) % 900000 + 100000);
    }

    private static String driverLicense(int index) {
        return "79%010d".formatted(3_100_000_000L + index * 137L);
    }

    private static SeedTrip open(Route route, LocalDateTime departure, ServiceType type, int capacity, int price) {
        return new SeedTrip(route, departure, type, capacity, price, TripStatus.SCHEDULED, SaleStatus.OPEN,
                VehicleStatus.ACTIVE);
    }

    private record RoutePair(Route outbound, Route inbound) {
    }

    private record Catalog(
            RoutePair bd,
            RoutePair nt,
            RoutePair dl,
            RoutePair dn,
            RoutePair vt,
            RoutePair ct,
            RoutePair tn,
            Route paused
    ) {
        List<Route> allRoutes() {
            return List.of(bd.outbound(), bd.inbound(), nt.outbound(), nt.inbound(), dl.outbound(), dl.inbound(),
                    dn.outbound(), dn.inbound(), vt.outbound(), vt.inbound(), ct.outbound(), ct.inbound(),
                    tn.outbound(), tn.inbound(), paused);
        }
    }

    // Một khung giờ chạy cố định hằng ngày của tuyến: giờ đi, giờ về, số ngày giữa lượt đi và lượt về
    private record Slot(
            LocalTime outboundTime,
            LocalTime returnTime,
            int returnDay,
            ServiceType type,
            int capacity,
            int price
    ) {
    }

    private record TimetableLine(String code, RoutePair routes, List<Slot> slots, int slotOffset) {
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

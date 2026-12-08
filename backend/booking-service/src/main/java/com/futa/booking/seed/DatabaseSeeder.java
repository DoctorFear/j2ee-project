// Khởi tạo đơn và vé khách hàng từ dữ liệu vận tải trong môi trường local
package com.futa.booking.seed;

import com.futa.booking.client.TransportClient;
import com.futa.booking.dto.Journey;
import com.futa.booking.entity.*;
import com.futa.booking.repository.*;
import com.futa.booking.service.CatalogService;
import com.futa.booking.service.InventoryService;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

@Component
@Profile("local")
@ConditionalOnProperty(prefix = "booking.seed", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class DatabaseSeeder {
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Pattern TIMETABLE_TRIP_CODE = Pattern.compile(
            "(DEMO-[0-9]{8}-[A-Z]{2}|FUTA-[0-9]{8}-[A-Z]{2}[1-9][0-9]*)-(DI|VE)");
    private static final List<String> DEMO_CONTACTS = List.of(
            "Nguyễn Hà Linh", "Trần Quốc Bảo", "Lê Thảo Nguyên", "Phạm Minh Khang",
            "Võ Thu Hà", "Huỳnh Gia Hân", "Đặng Tuấn Kiệt", "Bùi Ngọc Trâm",
            "Đỗ Đức Anh", "Phan Thị Hạnh", "Trương Anh Thư", "Vũ Hoàng Phúc");

    private final TransportClient transport;
    private final CatalogService catalog;
    private final BookingRepository bookings;
    private final TicketRepository tickets;
    private final PaymentRepository payments;
    private final SeatReservationRepository reservations;
    private final RefundRepository refunds;
    private final InventoryService inventory;
    private final PlatformTransactionManager transactionManager;
    private final ObjectMapper mapper;

    @Value("${booking.seed.user-id:}")
    private String userId;

    @Value("${booking.seed.name:Khách hàng Nguyễn Văn An}")
    private String name;

    @Value("${booking.seed.phone:0902345601}")
    private String phone;

    @Value("${booking.seed.email:member1@futabus.vn}")
    private String email;

    private boolean initialized;
    private boolean waitingLogged;

    @Scheduled(initialDelay = 2000, fixedDelay = 15000)
    public void seed() {
        if (initialized) return;
        if (!userId.matches("[1-9][0-9]*")) {
            if (!waitingLogged) {
                log.warn("DatabaseSeeder: can cau hinh booking.seed.user-id trung ID tai khoan member1 trong Auth.");
                waitingLogged = true;
            }
            return;
        }
        try {
            var rawTrips = transport.list("trips");
            if (rawTrips.stream().noneMatch(t -> t.path("code").asText().equals("SEED-01"))) {
                throw new IllegalStateException("Chua co bo chuyen seed cua Transport");
            }
            var catalogJourneys = catalog.all();
            var fixedJourneys = catalogJourneys.stream()
                    .filter(journey -> journey.code().startsWith("SEED-"))
                    .collect(Collectors.toMap(Journey::code, journey -> journey));
            Map<String, Instant> publishedAt = new HashMap<>();
            for (var rawTrip : rawTrips) {
                var publication = rawTrip.path("publishedAt").asText("");
                if (!publication.isBlank()) {
                    publishedAt.put(rawTrip.path("code").asText(),
                            LocalDateTime.parse(publication).atZone(VIETNAM).toInstant());
                }
            }
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                inventory.lockTrip("SEED-BOOKINGS");
                seedFixedBookings(fixedJourneys, publishedAt);
                seedTimetableBookings(catalogJourneys, publishedAt);
            });
            initialized = true;
            log.info("DatabaseSeeder: da kiem tra du lieu don mau cua Booking.");
        } catch (Exception error) {
            if (!waitingLogged) {
                log.warn("DatabaseSeeder: dang cho du lieu Transport va cau hinh hop le; se thu lai. {}",
                        error.getClass().getSimpleName());
                waitingLogged = true;
            }
        }
    }

    private void seedFixedBookings(Map<String, Journey> journeys, Map<String, Instant> publishedAt) {
        var existingSeedSlots = bookings.findByIdStartingWith("SEED-").stream()
                .map(Booking::getId)
                .filter(id -> id.matches("SEED(-[0-9]{8})?-BOOKING-[0-9]{2}"))
                .map(id -> id.substring(id.length() - 2))
                .collect(Collectors.toSet());
        createIfMissing(existingSeedSlots, "01", journeys.get("SEED-01"), List.of("A01", "B01"), false, 0, null,
                publishedAt.get("SEED-01"));
        createIfMissing(existingSeedSlots, "02", journeys.get("SEED-09"), List.of("A05"), false, 0, 4,
                publishedAt.get("SEED-09"));
        createIfMissing(existingSeedSlots, "03", journeys.get("SEED-17"), List.of("A10", "B10", "A11"), false, 0,
                null, publishedAt.get("SEED-17"));
        createIfMissing(existingSeedSlots, "04", journeys.get("SEED-11"), List.of("A16", "B16"), true, 1, null,
                publishedAt.get("SEED-11"));
        createIfMissing(existingSeedSlots, "05", journeys.get("SEED-12"),
                List.of("A01", "A02", "A03", "B01", "B02"), false, 0, null, publishedAt.get("SEED-12"));
    }

    private void createIfMissing(Set<String> existingSeedSlots, String suffix, Journey trip, List<String> codes,
            boolean cancelled, int originIndex, Integer destinationIndex, Instant publishedAt) {
        if (existingSeedSlots.contains(suffix)) return;
        if (trip == null || "DRAFT".equals(trip.status()) || "CANCELLED".equals(trip.status())) {
            log.warn("DatabaseSeeder: bo qua don mau {} vi chuyen co dinh khong kha dung.", suffix);
            return;
        }
        int destination = destinationIndex == null ? trip.stops().size() - 1 : destinationIndex;
        if (originIndex >= destination || destination >= trip.stops().size()
                || !trip.stops().get(originIndex).allowPickup() || !trip.stops().get(destination).allowDropOff()) {
            log.warn("DatabaseSeeder: bo qua don mau {} vi diem don tra khong phu hop tren {}.", suffix, trip.code());
            return;
        }
        if (codes.stream().anyMatch(code -> trip.vehicle().seats().stream().noneMatch(s -> s.code().equals(code)))) {
            log.warn("DatabaseSeeder: bo qua don mau {} vi so do ghe da thay doi tren {}.", suffix, trip.code());
            return;
        }
        inventory.lock(trip.code());
        if (reservations.findByTripCode(trip.code()).stream().anyMatch(s -> codes.contains(s.getSeatCode()))) {
            log.warn("DatabaseSeeder: bo qua don mau {} vi ghe da duoc su dung tren {}.", suffix, trip.code());
            return;
        }
        Instant created = Instant.now().minusSeconds(3600);
        Instant beforeTrip = trip.departureAt().minusSeconds(86400);
        if (created.isAfter(beforeTrip)) created = beforeTrip;
        if (publishedAt != null && created.isBefore(publishedAt)) {
            created = publishedAt;
        }
        if (created.plusSeconds(600).isAfter(Instant.now())
                || created.plusSeconds(600).isAfter(trip.departureAt())) {
            return;
        }
        createBooking("SEED-BOOKING-" + suffix, "SEED-T" + suffix + "-", trip, codes, cancelled,
                trip.stops().get(originIndex), trip.stops().get(destination),
                new SeedContact(name, phone, email), created, false);
    }

    private void seedTimetableBookings(List<Journey> journeys, Map<String, Instant> publishedAt) {
        Instant now = Instant.now();
        LocalDate today = now.atZone(VIETNAM).toLocalDate();
        Instant from = today.minusDays(4).atStartOfDay(VIETNAM).toInstant();
        Instant until = today.plusDays(3).atStartOfDay(VIETNAM).toInstant();
        for (Journey trip : journeys) {
            if (!TIMETABLE_TRIP_CODE.matcher(trip.code()).matches() || trip.departureAt().isBefore(from)
                    || !trip.departureAt().isBefore(until)) continue;
            boolean completed = "COMPLETED".equals(trip.status());
            if (!completed && (!trip.bookable() || !trip.departureAt().isAfter(now))) continue;

            var stops = trip.stops().stream().filter(Journey.Stop::active).toList();
            if (stops.size() < 2) continue;
            var origin = stops.stream().filter(Journey.Stop::allowPickup).findFirst().orElse(null);
            var destination = stops.stream().filter(Journey.Stop::allowDropOff).reduce((first, last) -> last).orElse(null);
            if (origin == null || destination == null || destination.order() <= origin.order()) continue;

            inventory.lock(trip.code());
            Instant publication = publishedAt.get(trip.code());
            int capacity = trip.vehicle().seats().size();
            int variation = Math.floorMod(trip.code().hashCode(), 21);
            long daysUntilDeparture = ChronoUnit.DAYS.between(today, trip.departureAt().atZone(VIETNAM).toLocalDate());
            int targetPercent = completed ? 50 + variation : (daysUntilDeparture == 0 ? 45 : 25) + variation;
            int targetSeats = Math.max(1, capacity * targetPercent / 100);
            seedTimetableOrder(trip, origin, destination, completed, 1, now, publication, targetSeats);
            Journey.Stop nextPickup = stops.get(1);
            boolean validNextPickup = nextPickup.allowPickup() && nextPickup.order() < destination.order();
            if (Math.floorMod(trip.code().hashCode(), 3) == 0) {
                seedTimetableOrder(trip, validNextPickup ? nextPickup : origin, destination,
                        completed, 2, now, publication, targetSeats);
            }
            // Giữ mã và vé cũ. Các nhóm bổ sung dừng ở tỷ lệ lấp đầy mô phỏng của chuyến.
            for (int group = 3; group <= 18; group++) {
                Journey.Stop pickup = validNextPickup && group % 3 == 0 ? nextPickup : origin;
                if (!seedTimetableOrder(trip, pickup, destination, completed, group, now, publication, targetSeats)) {
                    break;
                }
            }
        }
    }

    private boolean seedTimetableOrder(Journey trip, Journey.Stop origin, Journey.Stop destination,
            boolean completed, int group, Instant now, Instant publishedAt, int targetSeats) {
        int separator = trip.code().indexOf('-');
        String id = trip.code().substring(0, separator) + "-BOOKING-" + trip.code().substring(separator + 1)
                + "-" + group;
        if (bookings.existsById(id)) return true;

        Set<String> occupied = reservations.findByTripCode(trip.code()).stream()
                .map(SeatReservation::getSeatCode)
                .collect(Collectors.toSet());
        List<String> free = trip.vehicle().seats().stream()
                .map(Journey.Seat::code)
                .filter(code -> !occupied.contains(code))
                .toList();
        int remaining = Math.min(free.size(), targetSeats - occupied.size());
        if (remaining <= 0) return false;

        int scenario = Math.floorMod(Objects.hash(trip.code(), group), 9000);
        int count = Math.min(remaining, 1 + Math.floorMod(scenario, 4));
        int first = Math.floorMod(scenario / 4, free.size() - count + 1);
        List<String> codes = free.subList(first, first + count);
        boolean cancelled = group == 2 && scenario % 4 == 0;
        int contactNumber = scenario + 1000;
        SeedContact contact = new SeedContact(
                DEMO_CONTACTS.get(scenario % DEMO_CONTACTS.size()),
                "000000%04d".formatted(contactNumber),
                "khach" + contactNumber + "@futa.example.invalid");
        Instant created = trip.departureAt().minusSeconds((24L + scenario % 73) * 3600);
        Instant latestCreated = now.minusSeconds(3600);
        if (created.isAfter(latestCreated)) created = latestCreated;
        if (publishedAt != null && created.isBefore(publishedAt)) {
            created = publishedAt;
        }
        if (created.plusSeconds(600).isAfter(now) || created.plusSeconds(600).isAfter(trip.departureAt())) {
            return false;
        }
        createBooking(id, trip.code() + "-T" + group + "-", trip, codes, cancelled,
                origin, destination, contact, created, completed);
        return true;
    }

    private void createBooking(String id, String ticketPrefix, Journey trip, List<String> codes, boolean cancelled,
            Journey.Stop origin, Journey.Stop destination, SeedContact contact, Instant created, boolean completed) {
        Booking order = new Booking();
        order.setId(id);
        order.setUserId(userId);
        order.setTripCode(trip.code());
        order.setOriginId(origin.stationId());
        order.setDestinationId(destination.stationId());
        order.setContactName(contact.name());
        order.setContactPhone(contact.phone());
        order.setContactEmail(contact.email());
        order.setFare(trip.ticketPrice());
        order.setAmount(trip.ticketPrice().multiply(java.math.BigDecimal.valueOf(codes.size())));
        order.setStatus("PAID");
        order.setCreatedAt(created);
        order.setExpiresAt(created.plusSeconds(600));
        order.setPickupAt(trip.departureAt().plusSeconds(origin.offsetMinutes() * 60L));
        order.setArrivalAt(trip.departureAt().plusSeconds(destination.offsetMinutes() * 60L));
        order.setTripSnapshot(mapper.writeValueAsString(trip));
        order.setSeatCodes(String.join(",", codes));
        bookings.saveAndFlush(order);
        Payment payment = new Payment();
        payment.setId("SEED-PAY-" + id);
        payment.setBookingId(id);
        payment.setRequestId("SEED-REQ-" + id);
        payment.setAmount(order.getAmount());
        payment.setStatus("SUCCESS");
        payment.setPaymentMethod(PaymentMethod.SEED);
        payment.setProviderTxnId("SEED-TXN-" + id);
        payment.setCompletedAt(created.plusSeconds(60));
        payments.save(payment);
        for (String code : codes) {
            Ticket ticket = new Ticket();
            ticket.setCode(ticketPrefix + code);
            ticket.setBookingId(id);
            ticket.setUserId(userId);
            ticket.setTripCode(trip.code());
            ticket.setSeatCode(code);
            ticket.setQrToken(
                    UUID.nameUUIDFromBytes((id + code).getBytes(StandardCharsets.UTF_8)).toString());
            ticket.setStatus(cancelled ? "CANCELLED" : "PAID");
            ticket.setFare(trip.ticketPrice());
            ticket.setIssuedAt(payment.getCompletedAt());
            if (completed && !cancelled) {
                ticket.setBoarded(true);
                ticket.setBoardedAt(order.getPickupAt().minusSeconds(300));
                ticket.setBoardedBy("DEMO");
            }
            tickets.saveAndFlush(ticket);
            if (cancelled) {
                Refund refund = new Refund();
                refund.setTicketCode(ticket.getCode());
                refund.setStatus("SUCCESS");
                refund.setRequestedAt(created.plusSeconds(180));
                refund.setNextAttemptAt(refund.getRequestedAt());
                refund.setProviderTxnId("SEED-REFUND-" + ticket.getCode());
                refunds.save(refund);
            } else {
                SeatReservation seat = new SeatReservation();
                seat.setTripCode(trip.code());
                seat.setSeatCode(code);
                seat.setBookingId(id);
                seat.setStatus("SOLD");
                seat.setExpiresAt(order.getExpiresAt());
                reservations.save(seat);
            }
        }
        reservations.flush();
    }

    private record SeedContact(
            String name,
            String phone,
            String email
    ) {
    }
}

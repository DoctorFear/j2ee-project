// Xử lý nghiệp vụ soát vé, danh sách hành khách và kiểm soát lên xe cho tài xế
package com.futa.booking.service;

import com.futa.booking.client.TransportClient;
import com.futa.booking.dto.Journey;
import com.futa.booking.dto.driver.*;
import com.futa.booking.entity.Booking;
import com.futa.booking.entity.Ticket;
import com.futa.booking.repository.BookingRepository;
import com.futa.booking.repository.TicketRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DriverCheckInService {

    private final TicketRepository ticketRepository;
    private final BookingRepository bookingRepository;
    private final TransportClient transportClient;
    private final ObjectMapper objectMapper;
    private final EntityManager entityManager;

    /**
     * Lấy danh sách toàn bộ hành khách đã thanh toán (PAID) của chuyến (dùng nội bộ)
     */
    @Transactional(readOnly = true)
    public List<DriverPassengerResponse> getTripPassengers(String tripCode) {
        return loadTripPassengers(tripCode);
    }

    /**
     * Lấy danh sách toàn bộ hành khách đã thanh toán (PAID) của chuyến (có kiểm tra quyền tài xế)
     */
    @Transactional(readOnly = true)
    public List<DriverPassengerResponse> getTripPassengers(String tripCode, boolean admin, String bearerToken) {
        verifyDriverAssignedToTrip(tripCode, admin, bearerToken);
        return loadTripPassengers(tripCode);
    }

    private List<DriverPassengerResponse> loadTripPassengers(String tripCode) {
        List<Ticket> tickets = ticketRepository.findByTripCode(tripCode);

        // Preload danh sách booking của chuyến để tránh truy vấn N+1
        List<Booking> bookings = bookingRepository.findByTripCode(tripCode);
        Map<String, Booking> bookingMap = bookings.stream()
                .collect(Collectors.toMap(Booking::getId, Function.identity(), (a, b) -> a));

        return tickets.stream()
                .filter(t -> "PAID".equalsIgnoreCase(t.getStatus()))
                .map(t -> mapToPassengerResponse(t, bookingMap.get(t.getBookingId())))
                .collect(Collectors.toList());
    }

    /**
     * Lấy tóm tắt tiến độ lên xe cùng danh sách hành khách
     */
    @Transactional(readOnly = true)
    public DriverTripSummaryResponse getTripSummary(String tripCode, boolean admin, String bearerToken) {
        verifyDriverAssignedToTrip(tripCode, admin, bearerToken);
        List<DriverPassengerResponse> passengers = loadTripPassengers(tripCode);
        int total = passengers.size();
        int boarded = (int) passengers.stream().filter(DriverPassengerResponse::isBoarded).count();

        return DriverTripSummaryResponse.builder()
                .tripCode(tripCode)
                .totalPassengers(total)
                .totalBoarded(boarded)
                .passengers(passengers)
                .build();
    }

    /**
     * Xác thực và soát vé qua QR, mã vé hoặc 4 số cuối SĐT (Check-in)
     * Bắt buộc xác minh đúng tài xế được phân công cho chuyến
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CheckInResponse checkIn(
            String tripCode,
            CheckInRequest req,
            String driverId,
            boolean admin,
            String bearerToken
    ) {
        verifyDriverAssignedToTrip(tripCode, admin, bearerToken);
        verifyTripOpenForBoarding(tripCode);
        Ticket ticket = resolveTicket(tripCode, req);

        // 1. Kiểm tra vé có thuộc đúng chuyến không
        if (!ticket.getTripCode().equals(tripCode)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Vé không thuộc chuyến này! (Mã chuyến trên vé: " + ticket.getTripCode() + ")");
        }
        // Các cách tra vé cùng khóa một dòng và đọc lại trước khi ghi.
        entityManager.refresh(ticket, LockModeType.PESSIMISTIC_WRITE);

        // 2. Kiểm tra vé đã thanh toán chưa
        if (!"PAID".equalsIgnoreCase(ticket.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Vé chưa được thanh toán thành công (Trạng thái: " + ticket.getStatus() + ")");
        }

        // 3. Kiểm tra vé đã soát trước đó chưa
        if (ticket.isBoarded()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vé đã được soát trước đó vào lúc: " + ticket.getBoardedAt());
        }

        // 4. Cập nhật trạng thái lên xe
        ticket.setBoarded(true);
        ticket.setBoardedAt(Instant.now());
        ticket.setBoardedBy(driverId);
        ticketRepository.save(ticket);

        // Lấy thông tin booking liên kết và tên trạm từ tripSnapshot
        Booking booking = bookingRepository.findById(ticket.getBookingId()).orElse(null);
        Map<String, String> stationNames = stationNames(readJourney(booking));
        String pickupName = booking != null
                ? stationNames.getOrDefault(booking.getOriginId(), "Trạm #" + booking.getOriginId())
                : "Điểm đón";
        String dropOffName = booking != null
                ? stationNames.getOrDefault(booking.getDestinationId(), "Trạm #" + booking.getDestinationId())
                : "Điểm trả";

        // Tính toán thống kê số lượng
        var validTickets = ticketRepository.findByTripCode(tripCode).stream()
                .filter(t -> "PAID".equalsIgnoreCase(t.getStatus()))
                .toList();
        int totalBoarded = (int) validTickets.stream().filter(Ticket::isBoarded).count();

        return CheckInResponse.builder()
                .success(true)
                .message("Soát vé thành công!")
                .ticketCode(ticket.getCode())
                .seatCode(ticket.getSeatCode())
                .customerName(booking != null ? booking.getContactName() : "Hành khách")
                .customerPhone(booking != null ? booking.getContactPhone() : "")
                .pickupStationName(pickupName)
                .dropOffStationName(dropOffName)
                .boardedAt(ticket.getBoardedAt())
                .totalBoarded(totalBoarded)
                .totalPassengers(validTickets.size())
                .build();
    }

    /**
     * Tra cứu thông tin vé để xem trước trên màn hình soát vé
     */
    @Transactional(readOnly = true)
    public DriverPassengerResponse lookupTicket(
            String tripCode,
            String codeOrToken,
            boolean admin,
            String bearerToken
    ) {
        verifyDriverAssignedToTrip(tripCode, admin, bearerToken);
        Ticket ticket = ticketRepository.findByQrToken(codeOrToken)
                .or(() -> ticketRepository.findById(codeOrToken))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không tìm thấy thông tin vé: " + codeOrToken));
        if (!ticket.getTripCode().equals(tripCode)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vé không thuộc chuyến này!");
        }

        Booking booking = bookingRepository.findById(ticket.getBookingId()).orElse(null);
        return mapToPassengerResponse(ticket, booking);
    }

    /**
     * Chuyển đổi trạng thái 1 chạm (Manual Check-in trên danh sách đón trả)
     * Bắt buộc xác minh đúng tài xế được phân công cho chuyến
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DriverPassengerResponse toggleBoarded(
            String tripCode,
            String ticketCode,
            String driverId,
            boolean admin,
            String bearerToken
    ) {
        verifyDriverAssignedToTrip(tripCode, admin, bearerToken);
        verifyTripOpenForBoarding(tripCode);
        Ticket ticket = ticketRepository.findById(ticketCode)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không tìm thấy vé: " + ticketCode));

        if (!ticket.getTripCode().equals(tripCode)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vé không thuộc chuyến này!");
        }
        entityManager.refresh(ticket, LockModeType.PESSIMISTIC_WRITE);
        if (!"PAID".equalsIgnoreCase(ticket.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Vé không ở trạng thái hợp lệ để soát (Trạng thái: " + ticket.getStatus() + ")");
        }

        // Đảo ngược trạng thái boarded
        boolean newState = !ticket.isBoarded();
        ticket.setBoarded(newState);
        ticket.setBoardedAt(newState ? Instant.now() : null);
        ticket.setBoardedBy(newState ? driverId : null);
        ticketRepository.save(ticket);

        Booking booking = bookingRepository.findById(ticket.getBookingId()).orElse(null);
        return mapToPassengerResponse(ticket, booking);
    }

    private void verifyTripOpenForBoarding(String tripCode) {
        String status = transportClient.findTripStatus(tripCode).orElse("");
        if (!"SCHEDULED".equalsIgnoreCase(status) && !"RUNNING".equalsIgnoreCase(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    status.isBlank()
                            ? "Không xác minh được trạng thái chuyến xe " + tripCode + "."
                            : "Chuyến xe đang ở trạng thái " + status + ", không thể soát vé!"
            );
        }
    }

    private void verifyDriverAssignedToTrip(
            String tripCode,
            boolean admin,
            String bearerToken
    ) {
        if (admin) {
            return;
        }
        if (bearerToken == null || !transportClient.isDriverAssignedToTrip(tripCode, bearerToken)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Bạn không được phân công phụ trách chuyến xe " + tripCode + "!"
            );
        }
    }

    private Journey readJourney(Booking booking) {
        if (booking == null || booking.getTripSnapshot() == null || booking.getTripSnapshot().isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(booking.getTripSnapshot(), Journey.class);
        } catch (tools.jackson.core.JacksonException error) {
            return null;
        }
    }

    private Map<String, String> stationNames(Journey journey) {
        if (journey == null || journey.stations() == null) {
            return Collections.emptyMap();
        }
        return journey.stations().stream()
                .filter(station -> station.id() != null && station.name() != null)
                .collect(Collectors.toMap(Journey.Station::id, Journey.Station::name, (first, next) -> first));
    }

    private Ticket resolveTicket(String tripCode, CheckInRequest req) {
        if (req.getQrToken() != null && !req.getQrToken().isBlank()) {
            return ticketRepository.findByQrToken(req.getQrToken().trim())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không tìm thấy vé với mã QR này!"));
        }

        if (req.getTicketCode() != null && !req.getTicketCode().isBlank()) {
            return ticketRepository.findById(req.getTicketCode().trim())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không tìm thấy mã vé: " + req.getTicketCode()));
        }

        if (req.getLast4Phone() != null) {
            return resolveTicketByPhoneSuffix(tripCode, req.getLast4Phone().trim());
        }

        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Vui lòng cung cấp mã QR, mã vé hoặc 4 số cuối số điện thoại để soát!");
    }

    private Ticket resolveTicketByPhoneSuffix(String tripCode, String suffix) {
        if (!suffix.matches("[0-9]{4}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vui lòng nhập đúng 4 chữ số cuối điện thoại.");
        }

        var matchingBookingIds = bookingRepository.findByTripCode(tripCode).stream()
                .filter(booking -> booking.getContactPhone() != null && booking.getContactPhone().endsWith(suffix))
                .map(Booking::getId)
                .collect(Collectors.toSet());
        if (matchingBookingIds.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Không tìm thấy khách hàng nào có 4 số cuối điện thoại: " + suffix
            );
        }

        List<Ticket> matchingTickets = ticketRepository.findByTripCode(tripCode).stream()
                .filter(ticket -> matchingBookingIds.contains(ticket.getBookingId())
                        && "PAID".equalsIgnoreCase(ticket.getStatus()))
                .limit(2)
                .toList();
        if (matchingTickets.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Không tìm thấy vé hợp lệ nào với 4 số cuối điện thoại: " + suffix
            );
        }
        if (matchingTickets.size() > 1) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Có nhiều vé trùng 4 số cuối điện thoại. Hãy nhập mã vé đầy đủ hoặc quét QR."
            );
        }
        return matchingTickets.getFirst();
    }

    private DriverPassengerResponse mapToPassengerResponse(Ticket t, Booking booking) {
        DriverPassengerResponse res = new DriverPassengerResponse();
        res.setTicketCode(t.getCode());
        res.setSeatCode(t.getSeatCode());

        // Xác định tầng dựa vào mã ghế (Dãy A: Tầng dưới, Dãy B: Tầng trên)
        if (t.getSeatCode() != null && t.getSeatCode().startsWith("B")) {
            res.setFloor("Tầng 2 (Dãy B)");
        } else {
            res.setFloor("Tầng 1 (Dãy A)");
        }

        if (booking != null) {
            Journey journey = readJourney(booking);
            Map<String, String> stationNames = stationNames(journey);
            if (journey != null) {
                journey.findStopAt(booking.getOriginId(), booking.getPickupAt())
                        .ifPresent(stop -> res.setPickupStopOrder(stop.order()));
                journey.findStopAt(booking.getDestinationId(), booking.getArrivalAt())
                        .ifPresent(stop -> res.setDropOffStopOrder(stop.order()));
            }
            res.setCustomerName(booking.getContactName());
            res.setCustomerPhone(booking.getContactPhone());
            res.setPickupStationId(booking.getOriginId());
            res.setPickupStationName(stationNames.getOrDefault(booking.getOriginId(), "Trạm #" + booking.getOriginId()));
            res.setDropOffStationId(booking.getDestinationId());
            res.setDropOffStationName(stationNames.getOrDefault(booking.getDestinationId(), "Trạm #" + booking.getDestinationId()));
        } else {
            res.setCustomerName("Khách hàng");
            res.setCustomerPhone("");
        }

        res.setBoarded(t.isBoarded());
        res.setBoardedAt(t.getBoardedAt());
        res.setTicketStatus(t.getStatus());
        return res;
    }
}

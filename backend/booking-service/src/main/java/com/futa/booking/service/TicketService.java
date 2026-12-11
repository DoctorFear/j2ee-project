// Phát hành và tra cứu vé thuộc tài khoản khách hàng
package com.futa.booking.service;

import com.futa.booking.client.TransportClient;
import com.futa.booking.dto.*;
import com.futa.booking.entity.*;
import com.futa.booking.exception.BusinessException;
import com.futa.booking.repository.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TicketService {
  private final TicketRepository tickets;
  private final MailOutboxRepository outbox;
  private final BookingRepository bookings;
  private final PaymentRepository payments;
  private final TransportClient transport;
  private final CatalogService catalog;
  private final TicketTripStatusRepository tripStatuses;
  private final tools.jackson.databind.ObjectMapper mapper;

  // Ghép vé đã mua với trạng thái chuyến và giữ dữ liệu vé khi Transport gián đoạn
  public List<TicketView> views(String userId) {
    var ownedTickets = mine(userId);
    if (ownedTickets.isEmpty()) {
      return List.of();
    }

    var bookingIds = ownedTickets.stream().map(Ticket::getBookingId).distinct().toList();
    var bookingMap = bookings.findAllById(bookingIds).stream()
        .collect(Collectors.toMap(Booking::getId, Function.identity()));
    var tripSnapshots = new HashMap<String, Journey>();
    var bookingPayments = payments.findByBookingIdIn(bookingIds).stream()
        .collect(Collectors.toMap(Payment::getBookingId, Function.identity()));
    var tripCodes = ownedTickets.stream().map(Ticket::getTripCode).collect(Collectors.toSet());
    var latest = latestTripStatuses(tripCodes);
    return ownedTickets.stream()
        .map(ticket -> {
          var booking = bookingMap.get(ticket.getBookingId());
          if (booking == null) {
            throw new NoSuchElementException("Booking not found: " + ticket.getBookingId());
          }
          var trip = tripSnapshots.computeIfAbsent(
              booking.getId(),
              ignored -> mapper.readValue(booking.getTripSnapshot(), Journey.class));
          return view(
              ticket,
              latest.get(ticket.getTripCode()),
              bookingPayments.get(ticket.getBookingId()),
              booking,
              trip);
        })
        .toList();
  }

  // Trả thông tin vé của đúng chủ sở hữu
  public TicketView detail(String code, String userId) {
    var ticket = owned(code, userId);
    var latest = latestTripStatuses(Set.of(ticket.getTripCode()));
    var payment = payments.findByBookingId(ticket.getBookingId()).orElse(null);
    var booking = bookings.findById(ticket.getBookingId()).orElseThrow();
    var trip = mapper.readValue(booking.getTripSnapshot(), Journey.class);
    return view(ticket, latest.get(ticket.getTripCode()), payment, booking, trip);
  }

  private Map<String, TripStatus> latestTripStatuses(Set<String> tripCodes) {
    var observedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    var observed = new HashMap<String, String>();
    var currentTrips = new HashMap<String, tools.jackson.databind.JsonNode>();
    try {
      for (var trip : transport.list("trips")) {
        String code = trip.path("code").asText("");
        String status = trip.path("status").asText("");
        if (tripCodes.contains(code) && !status.isBlank()) {
          observed.put(code, status);
          currentTrips.put(code, trip);
        }
      }
    } catch (BusinessException error) {
      // Vé vẫn dùng được dữ liệu đã xác minh trước đó khi Transport không trả danh sách.
    }
    if (!observed.isEmpty()) {
      tripStatuses.saveObservations(observed, observedAt);
    }
    var saved = tripStatuses.findByTripCodes(tripCodes);
    var latest = new HashMap<String, TripStatus>();
    for (String code : tripCodes) {
      var observation = saved.get(code);
      var current = currentTrips.get(code);
      Instant departure = current == null ? null : catalog.optionalInstant(current, "actualDepartureAt");
      if (departure == null && current != null) {
        departure = catalog.optionalInstant(current, "estimatedDepartureAt");
      }
      Instant arrival = current == null ? null : catalog.optionalInstant(current, "estimatedArrivalAt");
      latest.put(code, observation == null
          ? new TripStatus("UNKNOWN", null, false, null, null)
          : new TripStatus(
              observation.status(),
              observation.observedAt(),
              observation.status().equals(observed.get(code)),
              observedAt.equals(observation.observedAt()) ? departure : null,
              observedAt.equals(observation.observedAt()) ? arrival : null));
    }
    return latest;
  }

  // Đọc hành trình và giá vé đã chốt khi khách đặt chỗ
  private TicketView view(
      Ticket ticket, TripStatus tripStatus, Payment payment, Booking booking, Journey trip) {
    var pickup = trip.findStopAt(booking.getOriginId(), booking.getPickupAt()).orElse(null);
    var dropOff = trip.findStopAt(booking.getDestinationId(), booking.getArrivalAt()).orElse(null);
    return new TicketView(
        ticket.getCode(),
        ticket.getBookingId(),
        ticket.getTripCode(),
        ticket.getSeatCode(),
        booking.getOriginId(),
        booking.getDestinationId(),
        new TicketView.Contact(
            booking.getContactName(), booking.getContactPhone(), booking.getContactEmail()),
        ticket.getFare(),
        java.math.BigDecimal.ZERO,
        payment == null ? PaymentMethod.UNKNOWN : payment.getPaymentMethod(),
        "PAID".equals(ticket.getStatus()) && "COMPLETED".equals(tripStatus.status())
            ? "COMPLETED"
            : ticket.getStatus(),
        payment == null ? "UNKNOWN" : payment.getStatus(),
        tripStatus.status(),
        tripStatus.observedAt(),
        tripStatus.verified(),
        ticket.getQrToken(),
        trip,
        booking.getPickupAt(),
        booking.getArrivalAt(),
        pickup == null ? null : pickup.order(),
        dropOff == null ? null : dropOff.order(),
        estimateAtStop(trip, pickup, tripStatus),
        estimateAtStop(trip, dropOff, tripStatus));
  }

  private Instant estimateAtStop(Journey trip, Journey.Stop stop, TripStatus status) {
    if (stop == null) {
      return null;
    }
    if (status.estimatedArrivalAt() != null && stop.equals(trip.stops().getLast())) {
      return status.estimatedArrivalAt();
    }
    return status.estimatedDepartureAt() == null
        ? null
        : CatalogService.stopTime(status.estimatedDepartureAt(), stop);
  }

  // Chỉ cấp mã xuất trình cho vé còn hiệu lực lên xe
  public Map<String, String> qr(String code, String userId) {
    var ticket = detail(code, userId);
    if (!ticket.status().equals("PAID") || "CANCELLED".equals(ticket.tripStatus()))
      throw new BusinessException(
          HttpStatus.CONFLICT, "TICKET_NOT_VALID", "Vé không còn hiệu lực lên xe.");
    return Map.of("code", ticket.code(), "qrToken", ticket.qrToken());
  }

  // Mỗi ghế phát hành một vé trong cùng giao dịch xác nhận thanh toán
  public void issue(Booking booking) {
    if (!tickets.findByBookingId(booking.getId()).isEmpty()) return;
    for (String seat : booking.getSeatCodes().split(",")) {
      Ticket ticket = new Ticket();
      ticket.setCode(
          "FUTA-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase());
      ticket.setBookingId(booking.getId());
      ticket.setUserId(booking.getUserId());
      ticket.setTripCode(booking.getTripCode());
      ticket.setSeatCode(seat);
      ticket.setFare(booking.getFare());
      ticket.setQrToken(UUID.randomUUID().toString() + UUID.randomUUID());
      ticket.setStatus("PAID");
      ticket.setIssuedAt(Instant.now());
      tickets.save(ticket);
    }
    MailOutbox mail = new MailOutbox();
    mail.setBookingId(booking.getId());
    mail.setNextAttemptAt(Instant.now());
    outbox.save(mail);
  }

  @Transactional(readOnly = true)
  public List<Ticket> mine(String userId) {
    return tickets.findByUserIdOrderByIssuedAtDesc(userId);
  }

  @Transactional(readOnly = true)
  public Ticket owned(String code, String userId) {
    return tickets
        .findById(code)
        .filter(t -> t.getUserId().equals(userId))
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "TICKET_NOT_FOUND", "Không tìm thấy vé của bạn."));
  }

  private record TripStatus(
      String status,
      Instant observedAt,
      boolean verified,
      Instant estimatedDepartureAt,
      Instant estimatedArrivalAt
  ) {
  }
}

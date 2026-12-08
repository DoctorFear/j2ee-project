// Ghép dữ liệu vận tải và tình trạng ghế cho khách hàng
package com.futa.booking.service;

import com.futa.booking.client.TransportClient;
import com.futa.booking.config.BookingProperties;
import com.futa.booking.dto.Journey;
import com.futa.booking.exception.BusinessException;
import com.futa.booking.repository.SeatReservationRepository;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
public class CatalogService {
  private static final BigDecimal MIN_TICKET_PRICE = BigDecimal.valueOf(1000);

  private final TransportClient transport;
  private final SeatReservationRepository reservations;
  private final BookingProperties properties;

  // Đọc các danh mục hiện có và giữ nguyên giá chuyến của Transport
  public List<Journey> all() {
    var stationMap = index(transport.list("stations?includeAddresses=true"));
    var routes = index(transport.list("routes"));
    var vehicles = index(transport.list("vehicles"));
    var allStops = transport.list("route-stops");
    Instant now = Instant.now();
    var result = new ArrayList<Journey>();
    for (var trip : transport.list("trips")) {
      var route = routes.get(trip.path("routeId").asText());
      var vehicle = vehicles.get(trip.path("vehicleId").asText());
      if (route == null || vehicle == null) continue;
      var departure = instant(trip.path("departureAt").asText());
      var arrival = instant(trip.path("arrivalAt").asText());
      var stops = routeStops(allStops, trip.path("routeId").asText(), stationMap, departure);
      if (stops.size() < 2) continue;
      var stations = stops.stream()
          .filter(stop -> stationMap.containsKey(stop.stationId()))
          .map(stop -> new Journey.Station(
              stop.stationId(),
              stationMap.get(stop.stationId()).path("name").asText(),
              "Điểm phục vụ",
              stop.address()))
          .toList();
      var seats = seatLayout(trip, vehicle);
      var seatCodes = seats.stream().map(Journey.Seat::code).toList();
      String type =
          switch (vehicle.path("type").asText()) {
            case "SEAT" -> "Ghế ngồi";
            case "BERTH" -> "Giường nằm";
            case "LIMOUSINE" -> "Limousine";
            default -> "Xe";
          };
      var layout =
          new Journey.Vehicle(
              vehicle.path("id").asText(),
              type + " " + trip.path("capacitySnapshot").asText() + " chỗ",
              seats);
      var held = reservations.findByTripCode(trip.path("code").asText());
      // Ngừng mở bán khi sơ đồ xe hoặc mốc lộ trình không còn phù hợp
      boolean timelineValid = true;
      for (int i = 0; i < stops.size(); i++) {
        var stop = stops.get(i);
        if (stop.offsetMinutes() < 0 || stop.distanceKm().signum() < 0) timelineValid = false;
        if (i > 0
            && (stop.order() <= stops.get(i - 1).order()
                || stop.offsetMinutes() <= stops.get(i - 1).offsetMinutes()
                || stop.distanceKm().compareTo(stops.get(i - 1).distanceKm()) < 0))
          timelineValid = false;
      }
      boolean effective =
          (route.path("effectiveFromAt").asText("").isBlank()
                  || !departure.isBefore(instant(route.path("effectiveFromAt").asText())))
              && (route.path("effectiveToAt").asText("").isBlank()
                  || departure.isBefore(instant(route.path("effectiveToAt").asText())));
      BigDecimal ticketPrice = trip.path("ticketPrice").decimalValue();
      boolean bookable =
          properties.isSalesEnabled()
              && acceptsFare(ticketPrice)
              && !seats.isEmpty()
              && timelineValid
              && trip.path("dispatchReady").asBoolean(false)
              && hasFutureSegment(stops, departure, now)
              && effective
              && arrival.isAfter(departure)
              && held.stream()
                  .filter(
                      s -> s.getStatus().equals("SOLD") || s.getExpiresAt().isAfter(now))
                  .allMatch(s -> seatCodes.contains(s.getSeatCode()))
              && vehicle.path("status").asText().equals("ACTIVE")
              && route.path("status").asText().equals("ACTIVE")
              && trip.path("status").asText().equals("SCHEDULED")
              && trip.path("saleStatus").asText().equals("OPEN");
      result.add(
          new Journey(
              trip.path("code").asText(),
              route.path("name").asText(),
              departure,
              arrival,
              trip.path("status").asText(),
              trip.path("saleStatus").asText(),
              ticketPrice,
              stops,
              stations,
              layout,
              held.stream()
                  .filter(s -> s.getStatus().equals("SOLD"))
                  .map(s -> s.getSeatCode())
                  .toList(),
              held.stream()
                  .filter(
                      s -> s.getStatus().equals("HELD") && s.getExpiresAt().isAfter(now))
                  .map(s -> s.getSeatCode())
                  .toList(),
              bookable,
              optionalInstant(trip, "estimatedDepartureAt"),
              optionalInstant(trip, "estimatedArrivalAt")));
    }
    return result;
  }

    List<Journey.Stop> currentStops(JsonNode trip) {
        long routeId = trip.path("routeId").asLong();
        if (routeId <= 0) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "TRANSPORT_UNAVAILABLE",
                    "Không xác minh được lộ trình chuyến xe.");
        }
        var stops = transport.list("route-stops?routeId=" + routeId);
        return routeStops(stops, Long.toString(routeId), index(transport.list("stations")), null);
    }

    private List<Journey.Stop> routeStops(
            List<JsonNode> stops, String routeId, Map<String, JsonNode> stationMap, Instant departure) {
        return stops.stream()
                .filter(stop -> stop.path("routeId").asText().equals(routeId))
                .sorted(Comparator.comparingInt(stop -> stop.path("stopOrder").asInt()))
                .map(stop -> {
                    String stationId = stop.path("stationId").asText();
                    var station = stationMap.get(stationId);
                    int offsetMinutes = stop.path("offsetMinutes").asInt();
                    String address = departure == null || station == null
                            ? null
                            : stopAddress(station, departure.plusSeconds(offsetMinutes * 60L));
                    return new Journey.Stop(
                            stationId,
                            stop.path("stopOrder").asInt(),
                            stop.path("distanceKm").decimalValue(),
                            offsetMinutes,
                            station != null && "ACTIVE".equals(station.path("status").asText()),
                            stop.path("allowPickup").asBoolean(),
                            stop.path("allowDropOff").asBoolean(),
                            address);
                })
                .toList();
    }

    private String stopAddress(JsonNode station, Instant scheduledAt) {
        var history = station.path("addresses");
        if (!history.isArray()) {
            return station.path("address").asText(null);
        }

        for (var address : history) {
            var effectiveFrom = optionalInstant(address, "effectiveFromAt");
            if (effectiveFrom != null && !effectiveFrom.isAfter(scheduledAt)) {
                return address.path("address").asText(null);
            }
        }
        return null;
    }

    record Segment(
            Journey.Stop origin,
            Journey.Stop destination
    ) {
    }

    static Optional<Segment> findSegment(Journey trip, String originId, String destinationId, Instant now) {
        Segment firstValid = null;
        for (var origin : trip.stops()) {
            if (!origin.stationId().equals(originId) || !origin.active() || !origin.allowPickup()) {
                continue;
            }
            var destination = trip.stops().stream()
                    .filter(stop -> stop.stationId().equals(destinationId) && allowsSegment(origin, stop))
                    .findFirst();
            if (destination.isPresent()) {
                var segment = new Segment(origin, destination.get());
                if (stopTime(trip.departureAt(), origin).isAfter(now)) {
                    return Optional.of(segment);
                }
                if (firstValid == null) {
                    firstValid = segment;
                }
            }
        }
        return Optional.ofNullable(firstValid);
    }

    static Instant stopTime(Instant departure, Journey.Stop stop) {
        return departure.plusSeconds(stop.offsetMinutes() * 60L);
    }

    static boolean allowsSegment(Journey.Stop origin, Journey.Stop destination) {
        return origin != null && destination != null
                && origin.active() && origin.allowPickup()
                && destination.active() && destination.allowDropOff()
                && origin.order() < destination.order();
    }

    private boolean hasFutureSegment(List<Journey.Stop> stops, Instant departure, Instant now) {
        int lastDropOff = stops.stream()
                .filter(stop -> stop.active() && stop.allowDropOff())
                .mapToInt(Journey.Stop::order)
                .max()
                .orElse(0);
        return stops.stream().anyMatch(stop -> stop.order() < lastDropOff
                && stop.active()
                && stop.allowPickup()
                && stopTime(departure, stop).isAfter(now));
    }

    List<Journey.Seat> currentSeatLayout(JsonNode trip) {
        long vehicleId = trip.path("vehicleId").asLong();
        if (vehicleId <= 0) {
            return List.of();
        }
        try {
            return seatLayout(trip, transport.detail("vehicles", vehicleId));
        } catch (BusinessException exception) {
            if (exception.getStatus() != HttpStatus.NOT_FOUND) {
                throw exception;
            }
            return List.of();
        }
    }

  static boolean acceptsFare(BigDecimal ticketPrice) {
    return ticketPrice.compareTo(MIN_TICKET_PRICE) >= 0;
  }

  List<Journey.Seat> seatLayout(JsonNode trip, JsonNode vehicle) {
    int capacity = vehicle.path("capacity").asInt();
    if (capacity <= 0 || capacity != trip.path("capacitySnapshot").asInt()) {
      return List.of();
    }

    var seatCodes = properties.getVehicleSeats().get(vehicle.path("id").asText());
    if (seatCodes == null) {
      seatCodes = defaultSeatCodes(vehicle.path("type").asText(), capacity);
    }
    boolean valid = seatCodes.size() == capacity
        && seatCodes.stream().distinct().count() == seatCodes.size()
        && seatCodes.stream().allMatch(code -> code != null && code.matches("[AB][0-9]{2,3}"));
    if (!valid) {
      return List.of();
    }

    var seats = new ArrayList<Journey.Seat>();
    for (String code : seatCodes) {
      var deck = seatCodes.stream().filter(seat -> seat.charAt(0) == code.charAt(0)).toList();
      int position = deck.indexOf(code);
      seats.add(new Journey.Seat(
          code,
          code.substring(0, 1),
          position / 3 + 1,
          position < 3 ? "front" : position >= deck.size() - 3 ? "rear" : "middle"));
    }
    return seats;
  }

  private List<String> defaultSeatCodes(String type, int capacity) {
    int lower = switch (type) {
      case "SEAT" -> capacity;
      case "BERTH", "LIMOUSINE" -> capacity / 2 + capacity % 2;
      default -> 0;
    };
    int upper = capacity - lower;
    if (lower == 0 || lower > 999 || upper > 999) {
      return List.of();
    }

    var codes = new ArrayList<String>(capacity);
    for (int i = 1; i <= lower; i++) {
      codes.add(String.format(Locale.ROOT, "A%02d", i));
    }
    for (int i = 1; i <= upper; i++) {
      codes.add(String.format(Locale.ROOT, "B%02d", i));
    }
    return codes;
  }

  // Tra cứu chuyến theo mã dùng chung giữa các service
  public Journey get(String code) {
    return all().stream()
        .filter(t -> t.code().equals(code))
        .findFirst()
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "TRIP_NOT_FOUND", "Không tìm thấy chuyến xe."));
  }

  // Chỉ công bố các trạm đang phục vụ hành khách
  public List<Journey.Station> stations() {
    return transport.list("stations").stream()
        .filter(s -> s.path("status").asText().equals("ACTIVE"))
        .map(
            s ->
                new Journey.Station(
                    s.path("id").asText(),
                    s.path("name").asText(),
                    "Điểm phục vụ",
                    s.path("address").asText()))
        .toList();
  }

  private Map<String, JsonNode> index(List<JsonNode> values) {
    return values.stream()
        .collect(Collectors.toMap(s -> s.path("id").asText(), Function.identity()));
  }

  Instant optionalInstant(JsonNode data, String field) {
    String value = data.path(field).asText("");
    return value.isBlank() ? null : instant(value);
  }

  Instant instant(String date) {
    try {
      return Instant.parse(date);
    } catch (java.time.format.DateTimeParseException e) {
      return LocalDateTime.parse(date).atZone(ZoneId.of(properties.getTransportZone())).toInstant();
    }
  }
}

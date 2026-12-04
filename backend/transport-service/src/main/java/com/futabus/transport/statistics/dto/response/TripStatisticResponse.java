package com.futabus.transport.statistics.dto.response;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class TripStatisticResponse {
    Long tripId;

    String tripCode;

    Long routeId;

    String routeName;

    LocalDateTime departureAt;

    Integer capacitySnapshot;

    int validTicketCount;

    BigDecimal collectedAmount;

    BigDecimal refundedAmount;

    LocalDateTime updatedAt;

    BigInteger sourceRevision;

    LocalDateTime sourceAsOfAt;

    LocalDateTime bookingObservedAt;

    public String getSource() {
        return bookingObservedAt == null ? "MANUAL" : "BOOKING";
    }

    public String getRevisionToken() {
        return sourceRevision.toString();
    }

    public BigDecimal getOccupancyPercent() {
        if (capacitySnapshot == null || capacitySnapshot <= 0) {
            return null;
        }
        return BigDecimal.valueOf(validTicketCount * 100L)
                .divide(BigDecimal.valueOf(capacitySnapshot), 2, RoundingMode.HALF_UP);
    }
}

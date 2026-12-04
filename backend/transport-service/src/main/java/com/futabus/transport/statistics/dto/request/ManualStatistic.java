package com.futabus.transport.statistics.dto.request;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.math.BigInteger;

public record ManualStatistic(
        @NotNull @PositiveOrZero BigInteger expectedRevision,
        @NotNull @PositiveOrZero Integer validTicketCount,
        @NotNull @PositiveOrZero @Digits(integer = 15, fraction = 0) BigDecimal collectedAmount,
        @NotNull @PositiveOrZero @Digits(integer = 15, fraction = 0) BigDecimal refundedAmount
) {
}

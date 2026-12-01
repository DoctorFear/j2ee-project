package com.futabus.transport.statistics.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BookingTripSales(
        String tripCode,
        Integer bookedCount,
        BigDecimal grossRevenue,
        BigDecimal refundedAmount
) {
}

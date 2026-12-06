package com.futa.booking.repository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class TicketTripStatusRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public void saveObservations(Map<String, String> statuses, Instant observedAt) {
        var utcTime = LocalDateTime.ofInstant(observedAt, ZoneOffset.UTC);
        var batch = statuses.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> new MapSqlParameterSource()
                        .addValue("code", entry.getKey())
                        .addValue("status", entry.getValue())
                        .addValue("observedAt", utcTime))
                .toArray(MapSqlParameterSource[]::new);
        jdbc.batchUpdate("""
                INSERT INTO ticket_trip_status (trip_code, trip_status, observed_at)
                VALUES (:code, :status, :observedAt)
                ON DUPLICATE KEY UPDATE
                    trip_status = CASE WHEN observed_at <= :observedAt THEN :status ELSE trip_status END,
                    observed_at = GREATEST(observed_at, :observedAt)
                """, batch);
    }

    public Map<String, Observation> findByTripCodes(Set<String> codes) {
        return jdbc.query("""
                SELECT trip_code, trip_status, observed_at
                FROM ticket_trip_status WHERE trip_code IN (:codes)
                """, Map.of("codes", codes), (row, index) -> new Observation(
                row.getString("trip_code"),
                row.getString("trip_status"),
                row.getObject("observed_at", LocalDateTime.class).toInstant(ZoneOffset.UTC)))
                .stream()
                .collect(Collectors.toMap(Observation::tripCode, Function.identity()));
    }

    public record Observation(
            String tripCode,
            String status,
            Instant observedAt
    ) {}
}

package com.futa.booking.config;

import com.futabus.security.jwt.FutaJwt;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

@Configuration
public class SecurityConfig {
    @Bean
    JwtDecoder jwtDecoder(BookingProperties properties) {
        return new FutaJwt(properties.getJwtSecret(), properties.getJwtIssuer(), properties.getJwtAudience())
                .decoder();
    }

    @Bean
    SecurityFilterChain bookingSecurity(HttpSecurity http) throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(access -> access
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(GET, "/api/health", "/api/bookings/catalog/stations",
                                "/api/bookings/catalog/trips", "/api/bookings/catalog/trips/{code}").permitAll()
                        .requestMatchers(POST, "/payos/webhook", "/api/bookings/payments/payos/webhook").permitAll()
                        // InternalApiKeyFilter authenticates these requests with X-Internal-Key.
                        .requestMatchers(POST, "/internal/bookings/booked-counts",
                                "/internal/bookings/has-reservations").permitAll()
                        .requestMatchers(GET, "/internal/reports/trip-sales",
                                "/internal/trips/{code}/stop-counts").permitAll()
                        .requestMatchers(GET, "/api/trips/{tripId}/manifest").hasRole("Admin")
                        .requestMatchers(GET, "/api/driver/trips/{code}/passengers",
                                "/api/driver/trips/{code}/summary",
                                "/api/driver/trips/{code}/tickets/{ticketCode}").hasAnyRole("Driver", "Admin")
                        .requestMatchers(POST, "/api/driver/trips/{code}/check-in",
                                "/api/driver/trips/{code}/passengers/{ticketCode}/toggle").hasAnyRole("Driver", "Admin")
                        .requestMatchers(GET, "/api/trips/{code}/seats", "/api/bookings/{id}",
                                "/api/tickets/my", "/api/tickets/{code}", "/api/tickets/{code}/qr",
                                "/api/tickets/{code}/refund").hasRole("Member")
                        .requestMatchers(POST, "/api/bookings/hold", "/api/bookings/{id}/pay",
                                "/api/bookings/{id}/simulate-pay", "/api/tickets/{code}/cancel").hasRole("Member")
                        .requestMatchers(DELETE, "/api/bookings/{id}/hold").hasRole("Member")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(resource -> resource
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(FutaJwt.authenticationConverter())))
                .build();
    }
}

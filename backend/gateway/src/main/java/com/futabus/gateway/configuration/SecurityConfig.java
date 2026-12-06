package com.futabus.gateway.configuration;

import com.futabus.security.jwt.FutaJwt;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.config.GlobalCorsProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.security.web.server.savedrequest.NoOpServerRequestCache;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {
    @Bean
    ReactiveJwtDecoder jwtDecoder(
            @Value("${AUTH_JWT_SECRET:}") String secret,
            @Value("${AUTH_JWT_ISSUER:FutaBusAuthApi}") String issuer,
            @Value("${AUTH_JWT_AUDIENCE:FutaBusClient}") String audience
    ) {
        return new FutaJwt(secret, issuer, audience).reactiveDecoder();
    }

    @Bean
    SecurityWebFilterChain gatewaySecurity(ServerHttpSecurity http, GlobalCorsProperties corsProperties) {
        var corsSource = new UrlBasedCorsConfigurationSource();
        corsProperties.getCorsConfigurations().forEach(corsSource::registerCorsConfiguration);

        var converter = new ReactiveJwtAuthenticationConverterAdapter(FutaJwt.authenticationConverter());
        return http.csrf(ServerHttpSecurity.CsrfSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .cors(cors -> cors.configurationSource(corsSource))
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
                .requestCache(cache -> cache.requestCache(NoOpServerRequestCache.getInstance()))
                .authorizeExchange(access -> access
                        // Check the external URLs before the Gateway route filters rewrite them.
                        .pathMatchers(POST, "/auth/register", "/auth/login", "/auth/google-login",
                                "/auth/refresh-token", "/auth/forgot-password", "/auth/reset-password").permitAll()
                        .pathMatchers(POST, "/auth/logout", "/user/change-password").authenticated()
                        .pathMatchers(GET, "/user/profile").authenticated()
                        .pathMatchers(PUT, "/user/profile").authenticated()
                        .pathMatchers(GET, "/health", "/health/auth", "/auth/health",
                                "/health/transport", "/transport/health",
                                "/health/booking", "/booking/health", "/bookings/health",
                                "/actuator/health", "/actuator/info").permitAll()
                        .pathMatchers(GET, "/trips/management", "/trips/management/page", "/trips/management/{id}",
                                "/stations/segments", "/stations/segments/{id}").hasRole("Admin")
                        .pathMatchers(GET, "/trips", "/trips/{id}", "/routes", "/routes/{id}",
                                "/route-stops", "/route-stops/{id}", "/stations", "/stations/{id}",
                                "/stations/{id}/addresses", "/vehicles", "/vehicles/{id}",
                                "/bookings/catalog/stations", "/bookings/catalog/trips",
                                "/bookings/catalog/trips/{code}").permitAll()
                        .pathMatchers(POST, "/bookings/payments/payos/webhook").permitAll()
                        .pathMatchers(GET, "/trips/{code}/seats", "/bookings/{id}",
                                "/tickets/my", "/tickets/{code}", "/tickets/{code}/qr",
                                "/tickets/{code}/refund").hasRole("Member")
                        .pathMatchers(POST, "/bookings/hold", "/bookings/{id}/pay",
                                "/bookings/{id}/simulate-pay", "/tickets/{code}/cancel").hasRole("Member")
                        .pathMatchers(DELETE, "/bookings/{id}/hold").hasRole("Member")
                        .pathMatchers(GET, "/driver/trips", "/driver/trips/profile",
                                "/driver/trips/{code}/passengers", "/driver/trips/{code}/summary",
                                "/driver/trips/{code}/tickets/{ticketCode}").hasAnyRole("Admin", "Driver")
                        .pathMatchers(POST, "/driver/trips/{code}/check-in",
                                "/driver/trips/{code}/passengers/{ticketCode}/toggle").hasAnyRole("Admin", "Driver")
                        .pathMatchers(PUT, "/driver/trips/{code}/status").hasAnyRole("Admin", "Driver")
                        .pathMatchers(GET, "/trips/{id}/manifest", "/drivers", "/drivers/{id}",
                                "/trip-drivers", "/trip-drivers/{id}",
                                "/trip-statistics", "/trip-statistics/{id}").hasRole("Admin")
                        .pathMatchers(POST, "/trips", "/trips/{id}/publish", "/trips/{id}/cancel",
                                "/stations", "/stations/{id}/addresses", "/stations/segments",
                                "/routes", "/routes/{id}/versions", "/route-stops", "/route-stops/placement",
                                "/vehicles", "/drivers", "/trip-drivers", "/trip-statistics").hasRole("Admin")
                        .pathMatchers(PUT, "/trips/{id}", "/trips/{id}/vehicle", "/trips/{id}/primary-driver",
                                "/trips/{id}/sale-status", "/trips/{id}/estimate",
                                "/stations/{id}", "/stations/segments/{id}", "/routes/{id}", "/route-stops/{id}",
                                "/vehicles/{id}", "/vehicles/{id}/status", "/drivers/{id}",
                                "/trip-statistics/{tripId}/manual").hasRole("Admin")
                        .pathMatchers(DELETE, "/trips/{id}", "/stations/{id}", "/stations/segments/{id}",
                                "/routes/{id}", "/route-stops/{id}", "/vehicles/{id}", "/drivers/{id}",
                                "/trip-drivers/{id}").hasRole("Admin")
                        .anyExchange().denyAll())
                .oauth2ResourceServer(resource -> resource.jwt(jwt -> jwt.jwtAuthenticationConverter(converter)))
                .build();
    }
}

package com.futabus.transport.common.config;

import com.futabus.security.jwt.FutaJwt;
import com.futabus.transport.common.handler.SecurityProblemHandler;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {
    @Bean
    JwtDecoder jwtDecoder(
            @Value("${transport.jwt.secret}") String secret,
            @Value("${transport.jwt.issuer}") String issuer,
            @Value("${transport.jwt.audience}") String audience
    ) {
        return new FutaJwt(secret, issuer, audience).decoder();
    }

    @Bean
    SecurityFilterChain transportSecurity(HttpSecurity http, SecurityProblemHandler problemHandler) throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(access -> access
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/trips/management", "/trips/management/**",
                                "/stations/segments", "/stations/segments/**").hasRole("Admin")
                        .requestMatchers("/driver/**").hasAnyRole("Driver", "Admin")
                        .requestMatchers(HttpMethod.GET,
                                "/health",
                                "/trips", "/trips/{id}",
                                "/routes", "/routes/{id}",
                                "/route-stops", "/route-stops/{id}",
                                "/stations", "/stations/{id}", "/stations/{id}/addresses",
                                "/vehicles", "/vehicles/{id}").permitAll()
                        .anyRequest().hasRole("Admin"))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(problemHandler)
                        .accessDeniedHandler(problemHandler))
                .oauth2ResourceServer(resource -> resource
                        .authenticationEntryPoint(problemHandler)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(FutaJwt.authenticationConverter())))
                .build();
    }
}

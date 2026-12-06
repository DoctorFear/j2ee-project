package com.futabus.security.jwt;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FutaJwtTests {
    private static final String SECRET = UUID.randomUUID().toString() + UUID.randomUUID();
    private static final String ISSUER = "test-issuer";
    private static final String AUDIENCE = "test-client";
    private final FutaJwt jwt = new FutaJwt(SECRET, ISSUER, AUDIENCE);

    @Test
    void acceptsBothRoleClaimShapesInBothDecoders() throws JOSEException {
        String scalarRole = sign(claims().claim("role", "Admin"), JWSAlgorithm.HS256, SECRET);
        String listRole = sign(claims().audience(List.of("other-client", AUDIENCE))
                .claim("role", List.of("Driver", "Admin", "Admin")), JWSAlgorithm.HS256, SECRET);

        assertRoles(jwt.decoder().decode(scalarRole), "ROLE_Admin");
        assertRoles(jwt.reactiveDecoder().decode(scalarRole).block(Duration.ofSeconds(3)), "ROLE_Admin");
        assertRoles(jwt.decoder().decode(listRole), "ROLE_Driver", "ROLE_Admin");
        assertRoles(jwt.reactiveDecoder().decode(listRole).block(Duration.ofSeconds(3)), "ROLE_Driver", "ROLE_Admin");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidTokens")
    void rejectsInvalidTokensInBothDecoders(InvalidToken token) {
        assertThatThrownBy(() -> jwt.decoder().decode(token.value())).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> jwt.reactiveDecoder().decode(token.value()).block(Duration.ofSeconds(3)))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsMissingOrInvalidConfiguration() {
        for (String secret : List.of("", "short", " ".repeat(40))) {
            assertThatThrownBy(() -> new FutaJwt(secret, ISSUER, AUDIENCE))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("AUTH_JWT_SECRET");
        }
        assertThatThrownBy(() -> new FutaJwt(SECRET, ISSUER, ""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("AUTH_JWT_AUDIENCE");
    }

    private static Stream<InvalidToken> invalidTokens() throws JOSEException {
        return Stream.of(
                invalid("wrong issuer", claims().issuer("other-issuer")),
                invalid("wrong audience", claims().audience("other-client")),
                invalid("missing audience", claims().audience((String) null)),
                invalid("missing subject", claims().subject(null)),
                invalid("expired", claims().expirationTime(Date.from(Instant.now().minusSeconds(5)))),
                invalid("missing expiry", claims().expirationTime(null)),
                invalid("not active yet", claims().notBeforeTime(Date.from(Instant.now().plusSeconds(60)))),
                new InvalidToken("wrong algorithm", sign(claims(), JWSAlgorithm.HS384, SECRET)),
                new InvalidToken("wrong signature", sign(claims(), JWSAlgorithm.HS256, UUID.randomUUID().toString()))
        );
    }

    private static InvalidToken invalid(String name, JWTClaimsSet.Builder claims) throws JOSEException {
        return new InvalidToken(name, sign(claims, JWSAlgorithm.HS256, SECRET));
    }

    private static JWTClaimsSet.Builder claims() {
        return new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience(AUDIENCE)
                .subject("42")
                .expirationTime(Date.from(Instant.now().plusSeconds(120)));
    }

    private static String sign(JWTClaimsSet.Builder claims, JWSAlgorithm algorithm, String key) throws JOSEException {
        SignedJWT token = new SignedJWT(new JWSHeader(algorithm), claims.build());
        token.sign(new MACSigner(key));
        return token.serialize();
    }

    private static void assertRoles(Jwt token, String... roles) {
        assertThat(FutaJwt.authenticationConverter().convert(token).getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .filteredOn(authority -> authority.startsWith("ROLE_"))
                .containsExactlyInAnyOrder(roles);
    }

    private record InvalidToken(
            String name,
            String value
    ) {
        @Override
        public String toString() {
            return name;
        }
    }
}

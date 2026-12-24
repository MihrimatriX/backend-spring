package com.ecommerce.backend.infrastructure.security;

import com.ecommerce.backend.infrastructure.config.JwtProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    @ParameterizedTest
    @ValueSource(strings = { "", "   ", "mySecretKeyThatIsAtLeast256BitsLongForJWTTokenSecurity",
            "your-256-bit-secret-key-for-production-use-only" })
    void refusesToStartWithMissingOrPublicSecretWhenPrivateSecretIsRequired(String secret) {
        JwtProperties properties = properties(secret, true);

        assertThatThrownBy(() -> new JwtService(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    @Test
    void startsWithPrivateSecret() {
        assertThatCode(() -> new JwtService(properties("k7Qd0ZpX3vR9sT1yB5nM8wE2uJ6hG4fL", true)))
                .doesNotThrowAnyException();
    }

    @Test
    void developmentKeepsWorkingWithTheDefaultSecret() {
        assertThatCode(() -> new JwtService(new JwtProperties())).doesNotThrowAnyException();
    }

    private static JwtProperties properties(String secret, boolean requirePrivate) {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(secret);
        properties.setRequirePrivateSecret(requirePrivate);
        return properties;
    }
}

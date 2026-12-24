package com.ecommerce.backend.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * IP başına dakikalık istek limitleri (docs/API_CONTRACT.md §1.4). 0 = kapalı.
 */
@ConfigurationProperties(prefix = "app.rate-limit")
public class RateLimitProperties {

    private int permitPerMinute = 300;
    /** Kayıt, giriş, şifre sıfırlama ve e-posta doğrulama uçları (.NET: {@code RateLimit:AuthRequestsPerMinute}). */
    private int authPermitPerMinute = 30;

    public int getAuthPermitPerMinute() {
        return authPermitPerMinute;
    }

    public void setAuthPermitPerMinute(int authPermitPerMinute) {
        this.authPermitPerMinute = authPermitPerMinute;
    }

    public int getPermitPerMinute() {
        return permitPerMinute;
    }

    public void setPermitPerMinute(int permitPerMinute) {
        this.permitPerMinute = permitPerMinute;
    }
}

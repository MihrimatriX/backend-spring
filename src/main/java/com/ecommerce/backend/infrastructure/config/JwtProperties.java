package com.ecommerce.backend.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Set;

/**
 * JWT ayarları (docs/API_CONTRACT.md §2). Varsayılanlar .NET backend ile aynıdır; üretimde
 * {@code JWT_SECRET} ortam değişkeni ile değiştirin.
 */
@ConfigurationProperties(prefix = "jwt")
public class JwtProperties {

    /** Depoda açıkça yazılı olan, dolayısıyla herkesin bildiği anahtarlar. */
    private static final Set<String> PUBLIC_SECRETS = Set.of(
            "mySecretKeyThatIsAtLeast256BitsLongForJWTTokenSecurity",
            "your-256-bit-secret-key-for-production-use-only",
            "dev-secret-key-for-development-only");

    private String secret = "mySecretKeyThatIsAtLeast256BitsLongForJWTTokenSecurity";
    /** Açıkken (prod) boş veya herkesçe bilinen anahtarla uygulama başlamaz. */
    private boolean requirePrivateSecret = false;
    /** Token ömrü (milisaniye). */
    private long expiration = 86_400_000L;
    private String issuer = "EcommerceBackend";
    private String audience = "EcommerceUsers";

    public void validate() {
        if (requirePrivateSecret && (secret == null || secret.isBlank() || PUBLIC_SECRETS.contains(secret.trim()))) {
            throw new IllegalStateException("JWT_SECRET tanımlı değil veya depodaki örnek değer kullanılıyor. "
                    + "En az 32 karakterlik rastgele bir anahtar verin (ör. openssl rand -base64 48).");
        }
    }

    public boolean isRequirePrivateSecret() {
        return requirePrivateSecret;
    }

    public void setRequirePrivateSecret(boolean requirePrivateSecret) {
        this.requirePrivateSecret = requirePrivateSecret;
    }

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public long getExpiration() {
        return expiration;
    }

    public void setExpiration(long expiration) {
        this.expiration = expiration;
    }

    public String getIssuer() {
        return issuer;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }

    public String getAudience() {
        return audience;
    }

    public void setAudience(String audience) {
        this.audience = audience;
    }
}

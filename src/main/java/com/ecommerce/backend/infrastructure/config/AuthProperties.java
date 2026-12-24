package com.ecommerce.backend.infrastructure.config;

import com.ecommerce.backend.domain.entity.User;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Rol kuralı: e-posta bu listedeyse ve doğrulanmışsa {@code Admin}, değilse {@code User}
 * (docs/API_CONTRACT.md §2; .NET karşılığı {@code Auth:AdminEmails}).
 */
@ConfigurationProperties(prefix = "app.auth")
public class AuthProperties {

    public static final String ROLE_ADMIN = "Admin";
    public static final String ROLE_USER = "User";

    private List<String> adminEmails = new ArrayList<>(List.of("admin@example.com", "manager@shop.demo"));

    /** Doluysa listedeki yönetici hesapları başlangıçta bu şifreyle açılır ({@code AdminAccountInitializer}). */
    private String adminPassword = "";

    public List<String> getAdminEmails() {
        return adminEmails;
    }

    public void setAdminEmails(List<String> adminEmails) {
        this.adminEmails = adminEmails;
    }

    public String getAdminPassword() {
        return adminPassword;
    }

    public void setAdminPassword(String adminPassword) {
        this.adminPassword = adminPassword;
    }

    /** Listedeki e-posta doğrulanmamışsa yönetici sayılmaz; aksi halde adresi ilk kaydeden yönetici olurdu. */
    public String roleFor(User user) {
        return Boolean.TRUE.equals(user.getIsEmailVerified()) && isAdminEmail(user.getEmail()) ? ROLE_ADMIN : ROLE_USER;
    }

    private boolean isAdminEmail(String email) {
        if (email == null) {
            return false;
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        return adminEmails.stream().anyMatch(a -> a.trim().equalsIgnoreCase(normalized));
    }
}

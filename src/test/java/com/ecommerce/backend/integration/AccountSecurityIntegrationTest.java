package com.ecommerce.backend.integration;

import com.ecommerce.backend.domain.entity.User;
import com.ecommerce.backend.infrastructure.data.AdminAccountInitializer;
import com.ecommerce.backend.infrastructure.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Yönetici rolü, giriş kilidi ve şifre değişiminde oturum iptali; gerçek güvenlik zinciriyle. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:account_security;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH",
        "app.auth.admin-emails=root@firma.test,late@firma.test",
        "app.auth.admin-password=" + AccountSecurityIntegrationTest.ADMIN_PASSWORD
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountSecurityIntegrationTest extends AuthApiTestSupport {

    static final String ADMIN_PASSWORD = "baslangic-sifresi-1";

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AdminAccountInitializer adminAccountInitializer;

    @Test
    void configuredAdminCanSignInWithBootstrapPassword() throws Exception {
        Response login = login("root@firma.test", ADMIN_PASSWORD);

        assertThat(login.role()).isEqualTo("Admin");
        assertThat(adminOrdersStatus(login.token())).isEqualTo(200);
    }

    @Test
    void registeringAdminEmailDoesNotGrantAdmin_andBootstrapReclaimsTheAccount() throws Exception {
        // "late" adresi listede ama hesabı yok: başlangıçtan sonra bir yabancı kaydediyor.
        userRepository.findFirstByEmailIgnoreCase("late@firma.test").ifPresent(userRepository::delete);
        Response stranger = register("late@firma.test", "yabanci-sifre");

        assertThat(stranger.role()).isEqualTo("User");
        assertThat(adminOrdersStatus(stranger.token())).isEqualTo(403);

        adminAccountInitializer.run(null);

        assertThat(adminOrdersStatus(stranger.token())).isEqualTo(401);
        assertThat(login("late@firma.test", "yabanci-sifre").status()).isEqualTo(401);
        assertThat(login("late@firma.test", ADMIN_PASSWORD).role()).isEqualTo("Admin");
    }

    @Test
    void adminTokenLosesAccessWhenTheAccountIsNoLongerVerified() throws Exception {
        String token = login("root@firma.test", ADMIN_PASSWORD).token();
        setVerified("root@firma.test", false);
        try {
            assertThat(adminOrdersStatus(token)).isEqualTo(403);
        } finally {
            setVerified("root@firma.test", true);
        }
    }

    @Test
    void fiveFailedLoginsLockTheAccount() throws Exception {
        register("kilit@example.com", "dogru-sifre");
        for (int i = 0; i < 5; i++) {
            assertThat(login("kilit@example.com", "yanlis").status()).isEqualTo(401);
        }

        Response locked = login("kilit@example.com", "dogru-sifre");

        assertThat(locked.status()).isEqualTo(429);
        assertThat(locked.errorCode()).isEqualTo("RATE_LIMITED");
    }

    @Test
    void successfulLoginResetsTheFailureCount() throws Exception {
        register("sayac@example.com", "dogru-sifre");
        for (int i = 0; i < 4; i++) {
            login("sayac@example.com", "yanlis");
        }
        assertThat(login("sayac@example.com", "dogru-sifre").status()).isEqualTo(200);
        assertThat(login("sayac@example.com", "yanlis").status()).isEqualTo(401);
        assertThat(login("sayac@example.com", "dogru-sifre").status()).isEqualTo(200);
    }

    @Test
    void changingPasswordClosesOtherSessionsOnly() throws Exception {
        String other = register("oturum@example.com", "eski-sifre").token();
        String caller = login("oturum@example.com", "eski-sifre").token();

        Response changed = postJson("/api/security/change-password", caller,
                Map.of("currentPassword", "eski-sifre", "newPassword", "yeni-sifre", "confirmPassword", "yeni-sifre"));

        assertThat(changed.status()).isEqualTo(200);
        assertThat(ordersStatus(other)).isEqualTo(401);
        assertThat(ordersStatus(caller)).isEqualTo(200);
    }

    @Test
    void withoutSmtpCodesAreReportedAsUnavailable() throws Exception {
        String token = register("smtpsiz@example.com", "dogru-sifre").token();

        List<Response> responses = List.of(
                postJson("/api/auth/forgot-password", Map.of("email", "smtpsiz@example.com")),
                postJson("/api/auth/forgot-password", Map.of("email", "kayitsiz@example.com")),
                postJson("/api/auth/request-email-verification", token, Map.of()));

        assertThat(responses).allSatisfy(response -> {
            assertThat(response.status()).isEqualTo(503);
            assertThat(response.errorCode()).isEqualTo("EMAIL_UNAVAILABLE");
        });
    }

    private void setVerified(String email, boolean verified) {
        User user = userRepository.findFirstByEmailIgnoreCase(email).orElseThrow();
        user.setIsEmailVerified(verified);
        userRepository.save(user);
    }
}

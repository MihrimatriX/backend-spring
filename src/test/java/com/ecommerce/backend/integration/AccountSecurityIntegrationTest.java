package com.ecommerce.backend.integration;

import com.ecommerce.backend.domain.entity.User;
import com.ecommerce.backend.infrastructure.data.AdminAccountInitializer;
import com.ecommerce.backend.infrastructure.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Yönetici rolü, giriş kilidi ve şifre değişiminde oturum iptali; gerçek güvenlik zinciriyle. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:account_security;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH",
        "app.auth.admin-emails=root@firma.test,late@firma.test",
        "app.auth.admin-password=" + AccountSecurityIntegrationTest.ADMIN_PASSWORD
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountSecurityIntegrationTest {

    static final String ADMIN_PASSWORD = "baslangic-sifresi-1";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AdminAccountInitializer adminAccountInitializer;

    @Test
    void configuredAdminCanSignInWithBootstrapPassword() throws Exception {
        JsonNode login = login("root@firma.test", ADMIN_PASSWORD).body();

        assertThat(login.at("/data/role").asText()).isEqualTo("Admin");
        assertThat(adminOrdersStatus(login.at("/data/token").asText())).isEqualTo(200);
    }

    @Test
    void registeringAdminEmailDoesNotGrantAdmin_andBootstrapReclaimsTheAccount() throws Exception {
        // "late" adresi listede ama hesabı yok: başlangıçtan sonra bir yabancı kaydediyor.
        userRepository.findFirstByEmailIgnoreCase("late@firma.test").ifPresent(userRepository::delete);
        JsonNode stranger = register("late@firma.test", "yabanci-sifre");
        String strangerToken = stranger.at("/data/token").asText();

        assertThat(stranger.at("/data/role").asText()).isEqualTo("User");
        assertThat(adminOrdersStatus(strangerToken)).isEqualTo(403);

        adminAccountInitializer.run(null);

        assertThat(adminOrdersStatus(strangerToken)).isEqualTo(401);
        assertThat(login("late@firma.test", "yabanci-sifre").status()).isEqualTo(401);
        assertThat(login("late@firma.test", ADMIN_PASSWORD).body().at("/data/role").asText()).isEqualTo("Admin");
    }

    @Test
    void adminTokenLosesAccessWhenTheAccountIsNoLongerVerified() throws Exception {
        String token = login("root@firma.test", ADMIN_PASSWORD).body().at("/data/token").asText();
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
        assertThat(locked.body().at("/errorCode").asText()).isEqualTo("RATE_LIMITED");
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
        String other = register("oturum@example.com", "eski-sifre").at("/data/token").asText();
        String caller = login("oturum@example.com", "eski-sifre").body().at("/data/token").asText();

        Response changed = send(post("/api/security/change-password").header("Authorization", "Bearer " + caller),
                Map.of("currentPassword", "eski-sifre", "newPassword", "yeni-sifre", "confirmPassword", "yeni-sifre"));

        assertThat(changed.status()).isEqualTo(200);
        assertThat(ordersStatus(other)).isEqualTo(401);
        assertThat(ordersStatus(caller)).isEqualTo(200);
    }

    private record Response(int status, JsonNode body) {
    }

    private Response send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        var response = mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body))).andReturn().getResponse();
        return new Response(response.getStatus(), objectMapper.readTree(response.getContentAsByteArray()));
    }

    private Response login(String email, String password) throws Exception {
        return send(post("/api/auth/login"), Map.of("email", email, "password", password));
    }

    private JsonNode register(String email, String password) throws Exception {
        Response response = send(post("/api/auth/register"),
                Map.of("email", email, "password", password, "firstName", "Ad", "lastName", "Soyad"));
        assertThat(response.status()).isEqualTo(201);
        return response.body();
    }

    private int adminOrdersStatus(String token) throws Exception {
        return getStatus("/api/order/admin", token);
    }

    private int ordersStatus(String token) throws Exception {
        return getStatus("/api/order", token);
    }

    private int getStatus(String path, String token) throws Exception {
        return mockMvc.perform(get(path).header("Authorization", "Bearer " + token)).andReturn().getResponse()
                .getStatus();
    }

    private void setVerified(String email, boolean verified) {
        User user = userRepository.findFirstByEmailIgnoreCase(email).orElseThrow();
        user.setIsEmailVerified(verified);
        userRepository.save(user);
    }
}

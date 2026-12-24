package com.ecommerce.backend.integration;

import com.ecommerce.backend.infrastructure.repository.UserRepository;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetup;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** Şifre sıfırlama ve e-posta doğrulama; kodlar gerçek bir SMTP sunucusuna (GreenMail) gelen e-postadan okunur. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:account_email;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH",
        "spring.mail.host=127.0.0.1",
        "spring.mail.properties.mail.smtp.starttls.enable=false",
        "spring.mail.properties.mail.smtp.starttls.required=false",
        "app.email.from-address=magaza@firma.test",
        "app.auth.admin-emails=patron@firma.test"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountEmailIntegrationTest extends AuthApiTestSupport {

    private static final String PASSWORD = "ilk-sifre";
    private static final Pattern CODE = Pattern.compile("kodunuz: (\\S+) \\(");

    @RegisterExtension
    static final GreenMailExtension SMTP =
            new GreenMailExtension(ServerSetup.SMTP.dynamicPort()).withPerMethodLifecycle(false);

    @DynamicPropertySource
    static void smtpPort(DynamicPropertyRegistry registry) {
        registry.add("spring.mail.port", () -> SMTP.getSmtp().getPort());
    }

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private int readMails;

    @BeforeEach
    void skipOlderMails() {
        readMails = SMTP.getReceivedMessages().length;
    }

    @Test
    void registrationSendsACodeThatVerifiesTheEmailOnce() throws Exception {
        register("yeni@example.com", PASSWORD);
        MimeMessage mail = nextMail("yeni@example.com");
        String code = code(mail);

        InternetAddress from = (InternetAddress) mail.getFrom()[0];
        assertThat(from.getAddress()).isEqualTo("magaza@firma.test");
        assertThat(from.getPersonal()).isEqualTo("PazarKapısı");
        assertThat(mail.getSubject()).isEqualTo("E-posta Doğrulama");
        assertThat((String) mail.getContent()).startsWith("E-posta adresinizi doğrulamak için kodunuz: ");

        assertThat(verifyEmail("yeni@example.com", "yanlis-kod").errorCode()).isEqualTo("INVALID_TOKEN");
        assertThat(isVerified("yeni@example.com")).isFalse();
        assertThat(verifyEmail(" YENI@example.com ", code).status()).isEqualTo(200);
        assertThat(isVerified("yeni@example.com")).isTrue();
        assertThat(verifyEmail("yeni@example.com", code).errorCode()).isEqualTo("INVALID_TOKEN");
    }

    @Test
    void listedAdminBecomesAdminOnlyAfterVerifyingTheEmail() throws Exception {
        String token = register("patron@firma.test", PASSWORD).token();
        assertThat(adminOrdersStatus(token)).isEqualTo(403);

        verifyEmail("patron@firma.test", nextCode("patron@firma.test"));

        assertThat(adminOrdersStatus(token)).isEqualTo(200);
        assertThat(login("patron@firma.test", PASSWORD).role()).isEqualTo("Admin");
    }

    @Test
    void resetChangesThePasswordClosesSessionsAndUsesTheCodeOnce() throws Exception {
        String openSession = register("unutan@example.com", PASSWORD).token();
        nextMail("unutan@example.com");
        assertThat(forgotPassword("unutan@example.com").status()).isEqualTo(200);
        MimeMessage mail = nextMail("unutan@example.com");
        String code = code(mail);
        assertThat(mail.getSubject()).isEqualTo("Şifre Sıfırlama Talebi");

        Response mismatch = postJson("/api/auth/reset-password", Map.of("email", "unutan@example.com", "token", code,
                "newPassword", "yeni-sifre", "confirmPassword", "baska-sifre"));
        assertThat(mismatch.status()).isEqualTo(400);
        assertThat(mismatch.errorCode()).isEqualTo("VALIDATION_ERROR");

        assertThat(resetPassword("unutan@example.com", code, "yeni-sifre").status()).isEqualTo(200);

        assertThat(ordersStatus(openSession)).isEqualTo(401);
        assertThat(login("unutan@example.com", PASSWORD).status()).isEqualTo(401);
        assertThat(login("unutan@example.com", "yeni-sifre").status()).isEqualTo(200);
        assertThat(resetPassword("unutan@example.com", code, "ucuncu-sifre").errorCode()).isEqualTo("INVALID_TOKEN");
    }

    @Test
    void unknownEmailGetsTheSameAnswerButNoMail() throws Exception {
        register("kayitli@example.com", PASSWORD);
        nextMail("kayitli@example.com");

        Response unknown = forgotPassword("kayitsiz@example.com");
        Response known = forgotPassword("kayitli@example.com");

        assertThat(unknown.status()).isEqualTo(known.status()).isEqualTo(200);
        assertThat(unknown.body()).isEqualTo(known.body());
        nextMail("kayitli@example.com");
    }

    @Test
    void codesArePurposeBoundReplacedByNewerOnesAndExpire() throws Exception {
        register("kodlar@example.com", PASSWORD);
        String verification = nextCode("kodlar@example.com");
        assertThat(resetPassword("kodlar@example.com", verification, "yeni-sifre").errorCode())
                .isEqualTo("INVALID_TOKEN");

        forgotPassword("kodlar@example.com");
        String first = nextCode("kodlar@example.com");
        forgotPassword("kodlar@example.com");
        String second = nextCode("kodlar@example.com");
        assertThat(resetPassword("kodlar@example.com", first, "yeni-sifre").errorCode()).isEqualTo("INVALID_TOKEN");

        jdbcTemplate.update("update user_security_tokens set expires_at = dateadd('HOUR', -1, expires_at)");
        assertThat(resetPassword("kodlar@example.com", second, "yeni-sifre").errorCode()).isEqualTo("INVALID_TOKEN");
        assertThat(login("kodlar@example.com", PASSWORD).status()).isEqualTo(200);
    }

    @Test
    void codeSentToTheOldAddressCannotVerifyTheNewOne() throws Exception {
        String token = register("eski@example.com", PASSWORD).token();
        String oldCode = nextCode("eski@example.com");
        forgotPassword("eski@example.com");
        String oldResetCode = nextCode("eski@example.com");

        assertThat(updateEmail(token, "yeni-adres@example.com").status()).isEqualTo(200);
        String newCode = nextCode("yeni-adres@example.com");

        assertThat(verifyEmail("yeni-adres@example.com", oldCode).errorCode()).isEqualTo("INVALID_TOKEN");
        assertThat(resetPassword("yeni-adres@example.com", oldResetCode, "yeni-sifre").errorCode())
                .isEqualTo("INVALID_TOKEN");
        assertThat(verifyEmail("yeni-adres@example.com", newCode).status()).isEqualTo(200);

        // Aynı adresi yeniden kaydetmek doğrulamayı düşürmez.
        assertThat(updateEmail(token, "Yeni-Adres@example.com").status()).isEqualTo(200);
        assertThat(isVerified("yeni-adres@example.com")).isTrue();
    }

    @Test
    void verificationCanBeRequestedAgainUntilVerified() throws Exception {
        assertThat(postJson("/api/auth/request-email-verification", Map.of()).status()).isEqualTo(401);
        String token = register("tekrar@example.com", PASSWORD).token();
        nextMail("tekrar@example.com");

        assertThat(requestVerification(token)).isEqualTo("Verification email sent");
        verifyEmail("tekrar@example.com", nextCode("tekrar@example.com"));
        assertThat(requestVerification(token)).isEqualTo("Email is already verified");
    }

    private Response forgotPassword(String email) throws Exception {
        return postJson("/api/auth/forgot-password", Map.of("email", email));
    }

    private Response resetPassword(String email, String code, String newPassword) throws Exception {
        return postJson("/api/auth/reset-password",
                Map.of("email", email, "token", code, "newPassword", newPassword, "confirmPassword", newPassword));
    }

    private Response verifyEmail(String email, String code) throws Exception {
        return postJson("/api/auth/verify-email", Map.of("email", email, "token", code));
    }

    private Response updateEmail(String token, String email) throws Exception {
        return postJson("/api/security/update-email", token, Map.of("newEmail", email, "currentPassword", PASSWORD));
    }

    private String requestVerification(String token) throws Exception {
        return postJson("/api/auth/request-email-verification", token, Map.of()).body().at("/data").asText();
    }

    private boolean isVerified(String email) {
        return userRepository.findFirstByEmailIgnoreCase(email).orElseThrow().getIsEmailVerified();
    }

    /** Sıradaki e-postayı bekler; başka bir adrese gitmişse test düşer. */
    private MimeMessage nextMail(String to) throws Exception {
        assertThat(SMTP.waitForIncomingEmail(5_000, readMails + 1)).as("e-posta geldi: " + to).isTrue();
        MimeMessage mail = SMTP.getReceivedMessages()[readMails++];
        assertThat(mail.getAllRecipients()).extracting(Object::toString).containsExactly(to);
        return mail;
    }

    private String nextCode(String to) throws Exception {
        return code(nextMail(to));
    }

    private static String code(MimeMessage mail) throws Exception {
        Matcher matcher = CODE.matcher((String) mail.getContent());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }
}

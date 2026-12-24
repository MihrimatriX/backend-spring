package com.ecommerce.backend.application.service;

import com.ecommerce.backend.application.dto.ResetPasswordRequestDto;
import com.ecommerce.backend.application.dto.VerifyEmailRequestDto;
import com.ecommerce.backend.application.exception.ApiException;
import com.ecommerce.backend.application.support.AfterCommit;
import com.ecommerce.backend.domain.entity.User;
import com.ecommerce.backend.domain.entity.UserSecurityToken.Purpose;
import com.ecommerce.backend.infrastructure.email.EmailMessage;
import com.ecommerce.backend.infrastructure.email.EmailQueue;
import com.ecommerce.backend.infrastructure.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** Şifre sıfırlama ve e-posta doğrulama — docs/API_CONTRACT.md §4.1, §5.7. */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class AccountEmailService {

    private static final String INVALID_TOKEN = "INVALID_TOKEN";

    private final UserRepository userRepository;
    private final SecurityTokenService securityTokenService;
    private final EmailQueue emailQueue;
    private final PasswordEncoder passwordEncoder;

    /** Hesap yoksa da aynı şekilde sonuçlanır; böylece bir adresin kayıtlı olup olmadığı anlaşılmaz. */
    public void requestPasswordReset(String email) {
        requireDelivery();
        findActiveUser(email).ifPresent(user -> {
            String token = securityTokenService.issue(user, Purpose.PASSWORD_RESET);
            sendAfterCommit(user, "Şifre Sıfırlama Talebi",
                    "Şifrenizi sıfırlamak için doğrulama kodunuz: " + token + " (1 saat geçerlidir).");
        });
    }

    /** Başarılıysa kullanıcının tüm oturumları kapanır (§5.6). */
    public void resetPassword(ResetPasswordRequestDto dto) {
        User user = consumeToken(dto.getEmail(), Purpose.PASSWORD_RESET, dto.getToken(),
                "Invalid or expired reset token.");
        user.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        user.revokeTokens(null);
        userRepository.save(user);
        log.info("Şifre sıfırlandı: userId={}", user.getId());
    }

    /** @return e-posta zaten doğrulanmışsa {@code false} (e-posta gönderilmez) */
    public boolean requestEmailVerification(Long userId) {
        User user = userRepository.findByIdAndIsActiveTrue(userId)
                .orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "User not found"));
        if (Boolean.TRUE.equals(user.getIsEmailVerified())) {
            return false;
        }
        requireDelivery();
        sendEmailVerification(user);
        return true;
    }

    /** Kayıt ve e-posta değişikliğinden sonra çağrılır; e-posta gönderilemeyen kurulumda bir şey yapmaz. */
    public void sendEmailVerification(User user) {
        if (!emailQueue.canDeliver()) {
            return;
        }
        String token = securityTokenService.issue(user, Purpose.EMAIL_VERIFICATION);
        sendAfterCommit(user, "E-posta Doğrulama",
                "E-posta adresinizi doğrulamak için kodunuz: " + token + " (24 saat geçerlidir).");
    }

    public void verifyEmail(VerifyEmailRequestDto dto) {
        User user = consumeToken(dto.getEmail(), Purpose.EMAIL_VERIFICATION, dto.getToken(),
                "Invalid or expired verification token.");
        user.setIsEmailVerified(true);
        userRepository.save(user);
        log.info("E-posta doğrulandı: userId={}", user.getId());
    }

    private User consumeToken(String email, Purpose purpose, String token, String errorMessage) {
        return findActiveUser(email)
                .filter(user -> securityTokenService.consume(user, purpose, token))
                .orElseThrow(() -> ApiException.badRequest(INVALID_TOKEN, errorMessage));
    }

    private Optional<User> findActiveUser(String email) {
        return userRepository.findFirstByEmailIgnoreCase(AuthService.normalizeEmail(email))
                .filter(user -> Boolean.TRUE.equals(user.getIsActive()));
    }

    /** Gönderilemeyecek e-posta için "gönderildi" denmez. */
    private void requireDelivery() {
        if (!emailQueue.canDeliver()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_UNAVAILABLE",
                    "E-posta gönderimi şu anda kullanılamıyor. Lütfen destek ile iletişime geçin.");
        }
    }

    private void sendAfterCommit(User user, String subject, String body) {
        EmailMessage message = new EmailMessage(user.getEmail(), subject, body);
        AfterCommit.run(() -> emailQueue.enqueue(message));
    }
}

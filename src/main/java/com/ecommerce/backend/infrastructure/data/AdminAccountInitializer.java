package com.ecommerce.backend.infrastructure.data;

import com.ecommerce.backend.application.service.AuthService;
import com.ecommerce.backend.domain.entity.User;
import com.ecommerce.backend.infrastructure.config.AuthProperties;
import com.ecommerce.backend.infrastructure.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

/**
 * {@code ADMIN_EMAILS} listesindeki yönetici hesaplarını {@code ADMIN_PASSWORD} ile açar. Doğrulanmış hesaba
 * dokunmaz. Aynı adresi daha önce başkası kaydettiyse (doğrulanmamış hesap) şifreyi değiştirip oturumlarını kapatır.
 */
@Component
@Order(90)
@RequiredArgsConstructor
@Slf4j
public class AdminAccountInitializer implements ApplicationRunner {

    private static final int MIN_PASSWORD_LENGTH = 12;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthProperties authProperties;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String password = authProperties.getAdminPassword();
        if (password == null || password.isBlank()) {
            return;
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException("ADMIN_PASSWORD en az " + MIN_PASSWORD_LENGTH + " karakter olmalı.");
        }
        for (String configured : authProperties.getAdminEmails()) {
            String email = AuthService.normalizeEmail(configured);
            if (!email.isEmpty()) {
                ensureAdmin(email, password);
            }
        }
    }

    private void ensureAdmin(String email, String password) {
        User user = userRepository.findFirstByEmailIgnoreCase(email).orElse(null);
        if (user != null && Boolean.TRUE.equals(user.getIsEmailVerified())) {
            return;
        }
        if (user == null) {
            user = new User();
            user.setEmail(email);
            user.setFirstName("Admin");
            user.setLastName("User");
        } else {
            log.warn("Doğrulanmamış hesap yönetici olarak devralındı: id={}", user.getId());
            user.setTokensRevokedAt(LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS));
            user.setRevokeExceptJti(null);
        }
        user.setPassword(passwordEncoder.encode(password));
        user.setIsEmailVerified(true);
        user.setIsActive(true);
        userRepository.save(user);
        log.info("Yönetici hesabı hazır: id={}", user.getId());
    }
}

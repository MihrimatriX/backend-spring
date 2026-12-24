package com.ecommerce.backend.application.service;

import com.ecommerce.backend.domain.entity.User;
import com.ecommerce.backend.domain.entity.UserSecurityToken;
import com.ecommerce.backend.domain.entity.UserSecurityToken.Purpose;
import com.ecommerce.backend.infrastructure.repository.UserSecurityTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;

/** Tek kullanımlık, süreli kodlar — docs/API_CONTRACT.md §5.7. */
@Service
@RequiredArgsConstructor
@Transactional
public class SecurityTokenService {

    private static final int TOKEN_BYTES = 32;

    private final UserSecurityTokenRepository tokenRepository;
    private final SecureRandom random = new SecureRandom();

    /** Yeni kod üretir; aynı amaçlı önceki kod geçersiz olur. */
    public String issue(User user, Purpose purpose) {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        tokenRepository.deleteAll(user.getId(), purpose);
        tokenRepository.save(new UserSecurityToken(user.getId(), purpose, hash(user, token),
                LocalDateTime.now(ZoneOffset.UTC).plus(purpose.lifetime())));
        return token;
    }

    /** Kod geçerliyse tüketir ve {@code true} döner. */
    public boolean consume(User user, Purpose purpose, String token) {
        return tokenRepository.deleteValid(user.getId(), purpose, hash(user, token),
                LocalDateTime.now(ZoneOffset.UTC)) > 0;
    }

    /**
     * Karma e-postaya bağlıdır: A adresine gönderilen kod, hesap e-postası B'ye çevrildikten sonra B'yi
     * doğrulayamaz ve şifre sıfırlayamaz.
     */
    private static String hash(User user, String token) {
        String value = AuthService.normalizeEmail(user.getEmail()) + ":" + token.trim();
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

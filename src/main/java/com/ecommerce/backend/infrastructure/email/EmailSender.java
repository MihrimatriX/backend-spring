package com.ecommerce.backend.infrastructure.email;

import com.ecommerce.backend.infrastructure.config.EmailProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** E-postayı SMTP ile gönderir; SMTP yoksa ve {@code app.email.log-when-unconfigured} açıksa loga yazar. */
@Component
@Slf4j
public class EmailSender {

    private final JavaMailSenderImpl mailSender;
    private final EmailProperties properties;
    private final boolean smtpConfigured;

    public EmailSender(JavaMailSenderImpl mailSender, EmailProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
        this.smtpConfigured = StringUtils.hasText(mailSender.getHost());
        if (smtpConfigured && !StringUtils.hasText(properties.getFromAddress())) {
            throw new IllegalStateException("SMTP_HOST tanımlı ama EMAIL_FROM boş. Gönderen adresini verin.");
        }
        if (!canDeliver()) {
            log.warn("SMTP_HOST tanımlı değil: şifre sıfırlama ve e-posta doğrulama 503 EMAIL_UNAVAILABLE döner.");
        }
    }

    public boolean canDeliver() {
        return smtpConfigured || properties.isLogWhenUnconfigured();
    }

    public void send(EmailMessage message) {
        if (!smtpConfigured) {
            log.info("E-posta (SMTP yok, yalnızca log) To={} Subject={} Body={}", message.to(), message.subject(),
                    message.body());
            return;
        }
        mailSender.send(mimeMessage -> {
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, "UTF-8");
            helper.setFrom(properties.getFromAddress(), properties.getFromName());
            helper.setTo(message.to());
            helper.setSubject(message.subject());
            helper.setText(message.body());
        });
    }
}

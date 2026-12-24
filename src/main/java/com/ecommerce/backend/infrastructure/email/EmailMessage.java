package com.ecommerce.backend.infrastructure.email;

/** Düz metin e-posta. */
public record EmailMessage(String to, String subject, String body) {
}

package com.ecommerce.backend.application.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** {@code POST /api/auth/forgot-password}. */
@Data
public class ForgotPasswordRequestDto {

    @NotBlank(message = "Email is required")
    @Email(message = "Invalid email format")
    @Size(max = 255, message = "Email cannot exceed 255 characters")
    private String email;

    /** E-posta doğrulamadan önce kırpılır (küçük harfe çevirme serviste). */
    public void setEmail(String email) {
        this.email = email == null ? null : email.trim();
    }
}

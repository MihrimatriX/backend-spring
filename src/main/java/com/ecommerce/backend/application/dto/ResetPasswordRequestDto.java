package com.ecommerce.backend.application.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** {@code POST /api/auth/reset-password}. */
@Data
@PasswordsMatch
public class ResetPasswordRequestDto implements PasswordsMatch.NewPassword {

    @NotBlank(message = "Email is required")
    @Email(message = "Invalid email format")
    @Size(max = 255, message = "Email cannot exceed 255 characters")
    private String email;

    @NotBlank(message = "Token is required")
    @Size(max = 512, message = "Token cannot exceed 512 characters")
    private String token;

    @NotBlank(message = "New password is required")
    @Size(min = 6, max = 72, message = "New password must be between 6 and 72 characters")
    private String newPassword;

    @NotBlank(message = "Confirm password is required")
    private String confirmPassword;

    /** E-posta doğrulamadan önce kırpılır (küçük harfe çevirme serviste). */
    public void setEmail(String email) {
        this.email = email == null ? null : email.trim();
    }
}

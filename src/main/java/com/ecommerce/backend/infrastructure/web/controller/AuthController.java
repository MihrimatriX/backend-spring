package com.ecommerce.backend.infrastructure.web.controller;

import com.ecommerce.backend.application.dto.AuthResponseDto;
import com.ecommerce.backend.application.dto.BaseResponseDto;
import com.ecommerce.backend.application.dto.ForgotPasswordRequestDto;
import com.ecommerce.backend.application.dto.LoginRequestDto;
import com.ecommerce.backend.application.dto.RegisterRequestDto;
import com.ecommerce.backend.application.dto.ResetPasswordRequestDto;
import com.ecommerce.backend.application.dto.VerifyEmailRequestDto;
import com.ecommerce.backend.application.service.AccountEmailService;
import com.ecommerce.backend.application.service.AuthService;
import com.ecommerce.backend.infrastructure.security.CurrentUserService;
import com.ecommerce.backend.infrastructure.web.support.ApiResponses;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "Auth", description = "Kayıt, giriş, çıkış, şifre sıfırlama, e-posta doğrulama")
public class AuthController {

    private final AuthService authService;
    private final AccountEmailService accountEmailService;
    private final CurrentUserService currentUserService;

    @PostMapping("/register")
    @Operation(summary = "Yeni kullanıcı kaydı (201)")
    public ResponseEntity<BaseResponseDto<AuthResponseDto>> register(@Valid @RequestBody RegisterRequestDto request) {
        return ApiResponses.created("User registered successfully", authService.register(request));
    }

    @PostMapping("/login")
    @Operation(summary = "Giriş; hatalı bilgide 401 INVALID_CREDENTIALS")
    public ResponseEntity<BaseResponseDto<AuthResponseDto>> login(@Valid @RequestBody LoginRequestDto request,
            HttpServletRequest http) {
        AuthResponseDto auth = authService.login(request, http.getRemoteAddr(),
                http.getHeader(HttpHeaders.USER_AGENT));
        return ApiResponses.ok("Login successful", auth);
    }

    @PostMapping("/logout")
    @Operation(summary = "Çıkış (JWT durumsuz; istemci token'ı siler)")
    public ResponseEntity<BaseResponseDto<String>> logout() {
        return ApiResponses.ok("User logged out successfully", "Logout successful");
    }

    @PostMapping("/forgot-password")
    @Operation(summary = "Sıfırlama kodunu e-postayla gönderir; hesap yoksa da aynı cevap döner")
    public ResponseEntity<BaseResponseDto<String>> forgotPassword(@Valid @RequestBody ForgotPasswordRequestDto request) {
        accountEmailService.requestPasswordReset(request.getEmail());
        return message("If an account exists for this email, a password reset link has been sent.");
    }

    @PostMapping("/reset-password")
    @Operation(summary = "Kodla yeni şifre belirler ve tüm oturumları kapatır; geçersiz kodda 400 INVALID_TOKEN")
    public ResponseEntity<BaseResponseDto<String>> resetPassword(@Valid @RequestBody ResetPasswordRequestDto request) {
        accountEmailService.resetPassword(request);
        return message("Password has been reset successfully");
    }

    @PostMapping("/request-email-verification")
    @Operation(summary = "Oturum açmış kullanıcıya doğrulama kodu gönderir")
    public ResponseEntity<BaseResponseDto<String>> requestEmailVerification() {
        boolean sent = accountEmailService.requestEmailVerification(currentUserService.requireUserId());
        return message(sent ? "Verification email sent" : "Email is already verified");
    }

    @PostMapping("/verify-email")
    @Operation(summary = "E-postayı kodla doğrular; geçersiz kodda 400 INVALID_TOKEN")
    public ResponseEntity<BaseResponseDto<String>> verifyEmail(@Valid @RequestBody VerifyEmailRequestDto request) {
        accountEmailService.verifyEmail(request);
        return message("Email verified successfully");
    }

    private static ResponseEntity<BaseResponseDto<String>> message(String text) {
        return ApiResponses.ok(text, text);
    }
}

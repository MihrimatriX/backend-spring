package com.ecommerce.backend.application.dto;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Yeni şifre ile tekrarı aynı olmalı; hata {@code confirmPassword} alanına yazılır (.NET {@code [Compare]}). */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = PasswordsMatch.Validator.class)
public @interface PasswordsMatch {

    String message() default "New password and confirm password do not match";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    interface NewPassword {
        String getNewPassword();

        String getConfirmPassword();
    }

    class Validator implements ConstraintValidator<PasswordsMatch, NewPassword> {
        @Override
        public boolean isValid(NewPassword dto, ConstraintValidatorContext context) {
            // Boş alanları @NotBlank bildirir
            if (dto == null || dto.getNewPassword() == null || dto.getConfirmPassword() == null
                    || dto.getConfirmPassword().isEmpty() || dto.getNewPassword().equals(dto.getConfirmPassword())) {
                return true;
            }
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                    .addPropertyNode("confirmPassword")
                    .addConstraintViolation();
            return false;
        }
    }
}

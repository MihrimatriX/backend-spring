package com.ecommerce.backend.infrastructure.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Gönderen bilgisi; SMTP sunucusu {@code spring.mail.*} ile verilir (.NET karşılığı {@code Email:*}). */
@Data
@ConfigurationProperties(prefix = "app.email")
public class EmailProperties {

    private String fromAddress = "";
    private String fromName = "PazarKapısı";

    /** SMTP yoksa e-postayı içindeki kodla birlikte loga yazar; üretimde açmayın. */
    private boolean logWhenUnconfigured = false;
}

package tn.chifaa.api;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Values read from application.yaml and .env. The API refuses to start if a secret is missing. */
@Validated
@ConfigurationProperties("chifaa")
public record Settings(
        @NotBlank String jwtSecret,
        @NotBlank String identityKey,
        @NotBlank String phonePepper,
        boolean simulateSms,
        String demoStaffPassword,
        @NotBlank String consentVersion,
        @NotBlank String surveyWave) {
}

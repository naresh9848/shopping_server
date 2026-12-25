package com.ecommerce.dto.address;

import com.ecommerce.util.PasswordRules;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class AddressDtos {

    private AddressDtos() {
    }

    public record AddressRequest(
            @Size(max = 30, message = "Label must be at most 30 characters")
            String label,

            @NotBlank(message = "Full name is required")
            @Size(max = 120, message = "Full name must be at most 120 characters")
            String fullName,

            @NotBlank(message = "Phone number is required")
            @Pattern(regexp = PasswordRules.PHONE_REGEX, message = PasswordRules.PHONE_MESSAGE)
            String phone,

            @NotBlank(message = "Address line 1 is required")
            @Size(max = 200, message = "Address line 1 must be at most 200 characters")
            String line1,

            @Size(max = 200, message = "Address line 2 must be at most 200 characters")
            String line2,

            @NotBlank(message = "City is required")
            @Size(max = 80, message = "City must be at most 80 characters")
            String city,

            @NotBlank(message = "State is required")
            @Size(max = 80, message = "State must be at most 80 characters")
            String state,

            @NotBlank(message = "PIN code is required")
            @Pattern(regexp = PasswordRules.POSTAL_CODE_REGEX, message = PasswordRules.POSTAL_CODE_MESSAGE)
            String postalCode,

            @Size(max = 60, message = "Country must be at most 60 characters")
            String country,

            Boolean defaultAddress) {
    }

    public record AddressResponse(
            Long id,
            String label,
            String fullName,
            String phone,
            String line1,
            String line2,
            String city,
            String state,
            String postalCode,
            String country,
            boolean defaultAddress,
            Instant createdAt) {
    }
}

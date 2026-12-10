package com.thesismate.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** F21: the company profile a student fills in when the company is not on the approved list. */
public record NewCompanyRequest(
        @NotBlank(message = "Company name is required")
        @Size(max = 200, message = "Company name must be at most 200 characters") String name,
        @Size(max = 300, message = "Website must be at most 300 characters") String website,
        @NotBlank(message = "Company address is required")
        @Size(max = 1000, message = "Address must be at most 1000 characters") String address,
        @NotBlank(message = "Industry is required")
        @Size(max = 120, message = "Industry must be at most 120 characters") String industry,
        @NotBlank(message = "Describe what the company does")
        @Size(max = 2000, message = "Description must be at most 2000 characters") String description) {
}

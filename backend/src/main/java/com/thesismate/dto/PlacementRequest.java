package com.thesismate.dto;

import java.time.LocalDate;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** F21: either companyId (approved list) or newCompany (a proposal) must be given, not both. */
public record PlacementRequest(
        Long companyId,
        @Valid NewCompanyRequest newCompany,
        @NotBlank(message = "Internship role is required")
        @Size(max = 150, message = "Role must be at most 150 characters") String jobRole,
        @NotNull(message = "Start date is required") LocalDate startDate,
        @NotNull(message = "End date is required") LocalDate endDate,
        @NotBlank(message = "Industry supervisor name is required")
        @Size(max = 150, message = "Name must be at most 150 characters") String industrySupervisorName,
        @Size(max = 150, message = "Designation must be at most 150 characters") String industrySupervisorTitle,
        @NotBlank(message = "Industry supervisor email is required")
        @Email(message = "Enter a valid email address")
        @Size(max = 255, message = "Email must be at most 255 characters") String industrySupervisorEmail,
        @Size(max = 40, message = "Phone must be at most 40 characters") String industrySupervisorPhone) {
}

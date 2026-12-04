package com.thesismate.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.thesismate.model.Company;
import com.thesismate.repository.CompanyRepository;

/** Dev-only approved internship companies (fictional), so F21 can be tried end to end. Safe to run repeatedly. */
@Component
@Profile("dev")
@ConditionalOnProperty(name = "thesismate.seed", havingValue = "true")
public class DevCompanySeeder {

    private final CompanyRepository companies;

    public DevCompanySeeder(CompanyRepository companies) {
        this.companies = companies;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void seed() {
        add("Padma Soft Ltd", "Gulshan 1, Dhaka", "Software services", "Builds web and mobile apps for local banks.");
        add("Meghna Data Labs", "Banani, Dhaka", "Data and analytics", "Data engineering and dashboards for retail companies.");
        add("Jamuna Cloud Systems", "Mohakhali DOHS, Dhaka", "Cloud infrastructure", "Managed cloud hosting and DevOps support.");
    }

    private void add(String name, String address, String industry, String description) {
        if (!companies.existsByNameIgnoreCase(name)) {
            companies.save(new Company(name, null, address, industry, description, true, null));
        }
    }
}

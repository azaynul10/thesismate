package com.thesismate.dto;

public record CompanyView(
        Long id,
        String name,
        String website,
        String address,
        String industry,
        String description,
        boolean approved) {
}

package com.thesismate.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.Company;

public interface CompanyRepository extends JpaRepository<Company, Long> {
    List<Company> findByApprovedTrueOrderByNameAsc();
    boolean existsByNameIgnoreCase(String name);
}

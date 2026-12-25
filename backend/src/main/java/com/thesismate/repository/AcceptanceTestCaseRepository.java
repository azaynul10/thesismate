package com.thesismate.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.AcceptanceTestCase;

public interface AcceptanceTestCaseRepository extends JpaRepository<AcceptanceTestCase, Long> {

    List<AcceptanceTestCase> findByRequirement_Group_IdOrderByRequirement_NumberAscIdAsc(Long groupId);

    boolean existsByRequirement_Id(Long requirementId);

    boolean existsByRequirement_Group_Id(Long groupId);
}

package com.thesismate.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.ReportDecision;

public interface ReportDecisionRepository extends JpaRepository<ReportDecision, Long> {

    List<ReportDecision> findByReport_IdOrderByDecidedAtAsc(Long reportId);
}

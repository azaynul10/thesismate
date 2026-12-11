package com.thesismate.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.IndustryEvaluation;

public interface IndustryEvaluationRepository extends JpaRepository<IndustryEvaluation, Long> {

    Optional<IndustryEvaluation> findByPlacementId(Long placementId);

    boolean existsByPlacementId(Long placementId);
}

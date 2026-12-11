package com.thesismate.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.EvaluationWeights;

public interface EvaluationWeightsRepository extends JpaRepository<EvaluationWeights, Integer> {
}

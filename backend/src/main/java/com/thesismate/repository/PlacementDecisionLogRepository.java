package com.thesismate.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.PlacementDecisionLog;

public interface PlacementDecisionLogRepository extends JpaRepository<PlacementDecisionLog, Long> {

    @EntityGraph(attributePaths = "actor")
    List<PlacementDecisionLog> findByApplicationIdOrderByCreatedAtAsc(Long applicationId);
}

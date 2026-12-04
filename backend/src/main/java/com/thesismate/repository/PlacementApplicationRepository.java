package com.thesismate.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.PlacementApplication;

public interface PlacementApplicationRepository extends JpaRepository<PlacementApplication, Long> {

    boolean existsByStudentIdAndStatusIn(Long studentId, Collection<PlacementApplication.Status> statuses);

    @EntityGraph(attributePaths = {"company", "student"})
    List<PlacementApplication> findByStudentIdOrderByCreatedAtDesc(Long studentId);

    @EntityGraph(attributePaths = {"company", "student"})
    List<PlacementApplication> findByStatusOrderByCreatedAtAsc(PlacementApplication.Status status);

    @EntityGraph(attributePaths = {"company", "student"})
    List<PlacementApplication> findAllByOrderByCreatedAtDesc();
}

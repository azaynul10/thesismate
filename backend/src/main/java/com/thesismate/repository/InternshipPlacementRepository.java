package com.thesismate.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.PlacementApplication;

/** F22: reads of F21 placements, kept apart from F21's own repository. */
public interface InternshipPlacementRepository extends JpaRepository<PlacementApplication, Long> {

    @EntityGraph(attributePaths = {"company", "student", "internalSupervisor"})
    Optional<PlacementApplication> findWithPeopleById(Long id);

    @EntityGraph(attributePaths = {"company", "student", "internalSupervisor"})
    Optional<PlacementApplication> findFirstByStudentIdAndStatusOrderByIdDesc(
            Long studentId, PlacementApplication.Status status);

    Optional<PlacementApplication> findFirstByGroupIdAndStatusOrderByIdDesc(
            Long groupId, PlacementApplication.Status status);

    @EntityGraph(attributePaths = {"company", "student", "internalSupervisor"})
    List<PlacementApplication> findByStatus(PlacementApplication.Status status);

    @EntityGraph(attributePaths = {"company", "student", "internalSupervisor"})
    List<PlacementApplication> findByInternalSupervisorIdAndStatus(
            Long supervisorId, PlacementApplication.Status status);
}

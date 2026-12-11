package com.thesismate.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.SupervisorRating;

public interface SupervisorRatingRepository extends JpaRepository<SupervisorRating, Long> {

    boolean existsByAllocationIdAndStudentId(Long allocationId, Long studentId);

    List<SupervisorRating> findByStudentIdAndAllocationIdIn(Long studentId, Collection<Long> allocationIds);

    List<SupervisorRating> findBySupervisorIdAndHiddenFalseOrderByCreatedAtDesc(Long supervisorId);

    @EntityGraph(attributePaths = {"supervisor", "student", "hiddenBy"})
    List<SupervisorRating> findAllByOrderByCreatedAtDesc();
}

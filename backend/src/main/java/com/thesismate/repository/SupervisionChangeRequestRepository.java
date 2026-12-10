package com.thesismate.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.thesismate.model.SupervisionChangeRequest;

import jakarta.persistence.LockModeType;

public interface SupervisionChangeRequestRepository extends JpaRepository<SupervisionChangeRequest, Long> {

    boolean existsByAllocationIdAndStatusIn(Long allocationId, Collection<SupervisionChangeRequest.Status> statuses);

    List<SupervisionChangeRequest> findByGroupIdOrderByCreatedAtDesc(Long groupId);

    List<SupervisionChangeRequest> findByNewSupervisorIdAndStatusOrderByCreatedAtAsc(
            Long supervisorId, SupervisionChangeRequest.Status status);

    List<SupervisionChangeRequest> findByStatusOrderByCreatedAtAsc(SupervisionChangeRequest.Status status);

    /** Locks the change request row so two decisions on the same request cannot both go through. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from SupervisionChangeRequest c where c.id = :id")
    Optional<SupervisionChangeRequest> findByIdForUpdate(@Param("id") Long id);
}
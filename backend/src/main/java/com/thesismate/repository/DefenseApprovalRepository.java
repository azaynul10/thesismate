package com.thesismate.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.DefenseApproval;

public interface DefenseApprovalRepository extends JpaRepository<DefenseApproval, Long> {

    boolean existsByGroup_IdAndSupervisor_Id(Long groupId, Long supervisorId);

    List<DefenseApproval> findBySupervisor_IdOrderBySubmittedAtAsc(Long supervisorId);

    List<DefenseApproval> findAllByOrderBySubmittedAtAsc();
}

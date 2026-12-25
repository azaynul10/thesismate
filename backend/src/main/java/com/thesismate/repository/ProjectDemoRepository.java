package com.thesismate.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.thesismate.model.DemoStatus;
import com.thesismate.model.ProjectDemo;

import jakarta.persistence.LockModeType;

public interface ProjectDemoRepository extends JpaRepository<ProjectDemo, Long> {

    /** Locks the demo, so nobody changes a mark while someone else completes it. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from ProjectDemo d where d.id = :id")
    Optional<ProjectDemo> findByIdForUpdate(@Param("id") Long id);

    List<ProjectDemo> findByGroup_IdOrderByScheduledAtDescIdDesc(Long groupId);

    Optional<ProjectDemo> findFirstByGroup_IdAndStatus(Long groupId, DemoStatus status);

    /** Demos of the groups this person supervises or supervised, and of the F19 panels they are on for that phase. */
    @Query("""
            select d from ProjectDemo d
            where d.status <> com.thesismate.model.DemoStatus.CANCELLED
              and (exists (select a.id from Allocation a where a.group = d.group and a.supervisor.id = :userId
                             and a.status in (com.thesismate.model.Allocation$Status.ACTIVE,
                                              com.thesismate.model.Allocation$Status.COMPLETED))
                or exists (select e.id from PanelEvaluator e where e.evaluator.id = :userId
                             and e.panel.group = d.group and e.panel.phase = d.phase))
            order by d.scheduledAt desc, d.id desc""")
    List<ProjectDemo> findForMarker(@Param("userId") Long userId);
}

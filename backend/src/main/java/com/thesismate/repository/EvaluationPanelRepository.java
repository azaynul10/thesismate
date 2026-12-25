package com.thesismate.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.thesismate.model.AppUser;
import com.thesismate.model.EvaluationPanel;
import com.thesismate.model.Phase;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;

import jakarta.persistence.LockModeType;

public interface EvaluationPanelRepository extends JpaRepository<EvaluationPanel, Long> {

    /** Locks the panel, so when two evaluators submit together one of them is certain to see all scores. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from EvaluationPanel p where p.id = :id")
    Optional<EvaluationPanel> findByIdForUpdate(@Param("id") Long id);

    List<EvaluationPanel> findAllByOrderByCreatedAtDescIdDesc();

    List<EvaluationPanel> findByGroup_IdInOrderByCreatedAtDescIdDesc(Collection<Long> groupIds);

    @Query("select e.panel from PanelEvaluator e where e.evaluator.id = :userId order by e.panel.createdAt desc, e.panel.id desc")
    List<EvaluationPanel> findByEvaluator(@Param("userId") Long userId);

    /** Is this person on a panel of the group for the phase? (F24: the panel marks acceptance tests too.) */
    @Query("""
            select count(e) > 0 from PanelEvaluator e
            where e.evaluator.id = :userId and e.panel.group.id = :groupId and e.panel.phase = :phase""")
    boolean isOnPanel(@Param("userId") Long userId, @Param("groupId") Long groupId, @Param("phase") Phase phase);

    /** F13: has a supervisor put the group on the final defense list? */
    @Query("select count(d) > 0 from DefenseApproval d where d.group.id = :groupId")
    boolean onDefenseList(@Param("groupId") Long groupId);

    @Query("select g from StudentGroup g where g.status = :status order by g.semester desc, g.id")
    List<StudentGroup> findGroups(@Param("status") StudentGroup.Status status);

    @Query("select u from AppUser u where u.role in :roles order by u.fullName, u.id")
    List<AppUser> findUsers(@Param("roles") Collection<Role> roles);
}

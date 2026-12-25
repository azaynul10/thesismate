package com.thesismate.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.thesismate.model.Allocation;
import com.thesismate.model.GroupMember;
import com.thesismate.model.Milestone;
import com.thesismate.model.Phase;
import com.thesismate.model.ReportStatus;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.SupervisionRequest;
import com.thesismate.model.SupervisorCapacity;
import com.thesismate.model.Track;

/** F20: read-only queries over the live records of one semester. */
public interface AnalyticsRepository extends Repository<StudentGroup, Long> {

    record RequestCount(SupervisionRequest.Status status, Long total) {
    }

    record DecisionCount(ReportStatus from, ReportStatus to, Long total) {
    }

    record PhaseCount(Track track, Phase phase, Long total) {
    }

    @Query("select distinct g.semester from StudentGroup g")
    List<String> groupSemesters();

    @Query("select distinct c.semester from SupervisorCapacity c")
    List<String> capacitySemesters();

    @Query("""
            select g from StudentGroup g
            where g.semester = :semester and g.status = com.thesismate.model.StudentGroup$Status.ACTIVE order by g.id""")
    List<StudentGroup> activeGroups(@Param("semester") String semester);

    @Query("""
            select m from GroupMember m join fetch m.member
            where m.active = true and m.group.semester = :semester
              and m.group.status = com.thesismate.model.StudentGroup$Status.ACTIVE order by m.id""")
    List<GroupMember> activeMembers(@Param("semester") String semester);

    @Query("select a from Allocation a join fetch a.supervisor where a.semester = :semester")
    List<Allocation> allocations(@Param("semester") String semester);

    @Query("select c from SupervisorCapacity c join fetch c.profile p join fetch p.user where c.semester = :semester")
    List<SupervisorCapacity> capacities(@Param("semester") String semester);

    @Query("""
            select new com.thesismate.repository.AnalyticsRepository$RequestCount(r.status, count(r))
            from SupervisionRequest r where r.group.semester = :semester group by r.status""")
    List<RequestCount> requestCounts(@Param("semester") String semester);

    /** Requests a supervisor can still answer. An expired one may still be stored as PENDING. */
    @Query("""
            select r from SupervisionRequest r
            where r.group.semester = :semester and r.expiresAt > :now
              and r.status = com.thesismate.model.SupervisionRequest$Status.PENDING""")
    List<SupervisionRequest> openRequests(@Param("semester") String semester, @Param("now") LocalDateTime now);

    @Query("""
            select new com.thesismate.repository.AnalyticsRepository$DecisionCount(d.fromStatus, d.toStatus, count(d))
            from ReportDecision d where d.report.group.semester = :semester group by d.fromStatus, d.toStatus""")
    List<DecisionCount> decisionCounts(@Param("semester") String semester);

    @Query("select count(r) from Report r where r.group.semester = :semester and r.status = :status")
    long reportsWithStatus(@Param("semester") String semester, @Param("status") ReportStatus status);

    /** Overdue by the F16 rule: past the due date and not completed (no tasks, or a task that is not done). */
    @Query("""
            select m from Milestone m join fetch m.group g
            where g.semester = :semester and g.status = com.thesismate.model.StudentGroup$Status.ACTIVE
              and m.dueDate < :today
              and (not exists (select t.id from MilestoneTask t where t.milestone = m)
                or exists (select t.id from MilestoneTask t
                           where t.milestone = m and t.status <> com.thesismate.model.TaskStatus.DONE))
            order by m.dueDate, m.id""")
    List<Milestone> overdueMilestones(@Param("semester") String semester, @Param("today") LocalDate today);

    /** F19: how many groups passed each phase. */
    @Query("""
            select new com.thesismate.repository.AnalyticsRepository$PhaseCount(p.group.track, p.phase, count(distinct p.group.id))
            from EvaluationPanel p
            where p.group.semester = :semester and p.group.status = com.thesismate.model.StudentGroup$Status.ACTIVE
              and p.outcome in (com.thesismate.model.EvaluationOutcome.PROMOTED,
                                com.thesismate.model.EvaluationOutcome.COMPLETED)
            group by p.group.track, p.phase""")
    List<PhaseCount> passedPhases(@Param("semester") String semester);
}

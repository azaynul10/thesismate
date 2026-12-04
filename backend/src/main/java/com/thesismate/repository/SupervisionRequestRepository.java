package com.thesismate.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.thesismate.model.SupervisionRequest;

public interface SupervisionRequestRepository extends JpaRepository<SupervisionRequest, Long> {
    long countByGroupIdAndStatus(Long groupId, SupervisionRequest.Status status);
    boolean existsByGroupIdAndSupervisorIdAndStatus(Long groupId, Long supervisorId, SupervisionRequest.Status status);
    List<SupervisionRequest> findByGroupIdOrderByCreatedAtDesc(Long groupId);
    List<SupervisionRequest> findByGroupIdAndStatus(Long groupId, SupervisionRequest.Status status);
    List<SupervisionRequest> findBySupervisorIdAndStatusOrderByCreatedAtAsc(Long supervisorId, SupervisionRequest.Status status);
    List<SupervisionRequest> findByStatusAndExpiresAtBefore(SupervisionRequest.Status status, LocalDateTime time);

    // F5: topic post e koyta group accepted / pending
    long countByTopicPostIdAndStatus(Long topicPostId, SupervisionRequest.Status status);
    List<SupervisionRequest> findByTopicPostIdAndStatus(Long topicPostId, SupervisionRequest.Status status);

    /** One query for the whole board: rows of [topicPostId, count]. */
    @Query("select r.topicPost.id, count(r) from SupervisionRequest r "
            + "where r.topicPost.id in :ids and r.status = :status group by r.topicPost.id")
    List<Object[]> countPerTopicPost(@Param("ids") Collection<Long> ids,
                                     @Param("status") SupervisionRequest.Status status);

    /** F3 workload: rows of [supervisorId, count] in one query. */
    @Query("select r.supervisor.id, count(r) from SupervisionRequest r where r.status = :status group by r.supervisor.id")
    List<Object[]> countPerSupervisor(@Param("status") SupervisionRequest.Status status);
}

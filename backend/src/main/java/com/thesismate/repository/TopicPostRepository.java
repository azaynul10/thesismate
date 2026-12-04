package com.thesismate.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.thesismate.model.TopicPost;
import com.thesismate.model.Track;

import jakarta.persistence.LockModeType;

public interface TopicPostRepository extends JpaRepository<TopicPost, Long> {

    @EntityGraph(attributePaths = "supervisor")
    List<TopicPost> findBySemesterOrderByDeadlineAscIdAsc(String semester);

    @EntityGraph(attributePaths = "supervisor")
    List<TopicPost> findBySemesterAndTrackOrderByDeadlineAscIdAsc(String semester, Track track);

    @EntityGraph(attributePaths = "supervisor")
    List<TopicPost> findBySupervisorIdOrderByCreatedAtDesc(Long supervisorId);

    /** Locks the post so two accepts cannot both take its last position. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from TopicPost p where p.id = :id")
    Optional<TopicPost> findByIdForUpdate(@Param("id") Long id);
}

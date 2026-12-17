package com.thesismate.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.RegisteredTopic;

public interface RegisteredTopicRepository extends JpaRepository<RegisteredTopic, Long> {

    Optional<RegisteredTopic> findByGroup_Id(Long groupId);

    /** Every registered topic with its group loaded (needed for track and semester in the result list). */
    @EntityGraph(attributePaths = "group")
    List<RegisteredTopic> findAllByOrderByIdAsc();
}

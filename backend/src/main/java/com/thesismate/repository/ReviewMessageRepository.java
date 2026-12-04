package com.thesismate.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.ReviewMessage;

public interface ReviewMessageRepository extends JpaRepository<ReviewMessage, Long> {

    List<ReviewMessage> findByThread_IdOrderByCreatedAtAscIdAsc(Long threadId);
}

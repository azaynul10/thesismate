package com.thesismate.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.ReviewThread;
import com.thesismate.model.ReviewThreadStatus;

public interface ReviewThreadRepository extends JpaRepository<ReviewThread, Long> {

    List<ReviewThread> findByReportVersion_IdOrderByCreatedAtAsc(Long reportVersionId);

    long countByReportVersion_IdAndStatus(Long reportVersionId, ReviewThreadStatus status);
}

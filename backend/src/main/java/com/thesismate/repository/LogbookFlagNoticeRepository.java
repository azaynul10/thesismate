package com.thesismate.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.LogbookFlagNotice;

public interface LogbookFlagNoticeRepository extends JpaRepository<LogbookFlagNotice, Long> {

    boolean existsByPlacementIdAndWeekNumber(Long placementId, int weekNumber);
}

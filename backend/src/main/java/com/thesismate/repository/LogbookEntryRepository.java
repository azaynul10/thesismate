package com.thesismate.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.LogbookEntry;

public interface LogbookEntryRepository extends JpaRepository<LogbookEntry, Long> {

    List<LogbookEntry> findByPlacementIdOrderByWeekNumberAsc(Long placementId);

    Optional<LogbookEntry> findByPlacementIdAndWeekNumber(Long placementId, int weekNumber);
}

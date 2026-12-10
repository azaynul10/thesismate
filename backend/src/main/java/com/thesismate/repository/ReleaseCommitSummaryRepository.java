package com.thesismate.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.thesismate.model.ReleaseCommitSummary;

public interface ReleaseCommitSummaryRepository extends JpaRepository<ReleaseCommitSummary, Long> {

    List<ReleaseCommitSummary> findByRelease_IdOrderByCommitCountDesc(Long releaseId);

    /** Runs at once (not at the end of the transaction), so the summary can be rebuilt right after. */
    @Modifying(flushAutomatically = true)
    @Query("delete from ReleaseCommitSummary s where s.release.id = :releaseId")
    void deleteByReleaseId(@Param("releaseId") Long releaseId);
}

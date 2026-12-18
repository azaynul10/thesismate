package com.thesismate.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.PeerRating;

public interface PeerRatingRepository extends JpaRepository<PeerRating, Long> {

    boolean existsByMilestone_IdAndRater_IdAndRatee_Id(Long milestoneId, Long raterId, Long rateeId);

    /** What one member has already rated, so the form can show who is still open. */
    List<PeerRating> findByMilestone_Group_IdAndRater_Id(Long groupId, Long raterId);

    List<PeerRating> findByMilestone_Group_Id(Long groupId);
}

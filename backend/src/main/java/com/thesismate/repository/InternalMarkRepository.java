package com.thesismate.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.InternalMark;

public interface InternalMarkRepository extends JpaRepository<InternalMark, Long> {

    Optional<InternalMark> findByPlacementId(Long placementId);
}

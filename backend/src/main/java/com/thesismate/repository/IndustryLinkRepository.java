package com.thesismate.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.IndustryLink;

public interface IndustryLinkRepository extends JpaRepository<IndustryLink, Long> {

    Optional<IndustryLink> findByTokenHash(String tokenHash);

    List<IndustryLink> findByPlacementIdAndRevokedAtIsNull(Long placementId);

    Optional<IndustryLink> findFirstByPlacementIdOrderByCreatedAtDesc(Long placementId);
}

package com.thesismate.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.Phase;
import com.thesismate.model.ProjectRelease;

public interface ProjectReleaseRepository extends JpaRepository<ProjectRelease, Long> {

    List<ProjectRelease> findByGroup_Id(Long groupId);

    boolean existsByGroup_Id(Long groupId);

    boolean existsByGroup_IdAndPhase(Long groupId, Phase phase);

    Optional<ProjectRelease> findByRepository_IdAndTagName(Long repositoryId, String tagName);
}

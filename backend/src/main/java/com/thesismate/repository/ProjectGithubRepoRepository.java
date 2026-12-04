package com.thesismate.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.ProjectGithubRepo;

public interface ProjectGithubRepoRepository extends JpaRepository<ProjectGithubRepo, Long> {

    Optional<ProjectGithubRepo> findByGroup_Id(Long groupId);
}

package com.thesismate.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.thesismate.model.MemberGithubAccount;

public interface MemberGithubAccountRepository extends JpaRepository<MemberGithubAccount, Long> {

    List<MemberGithubAccount> findByGroup_Id(Long groupId);

    Optional<MemberGithubAccount> findByGroup_IdAndUser_Id(Long groupId, Long userId);

    Optional<MemberGithubAccount> findByGroup_IdAndGithubLoginIgnoreCase(Long groupId, String githubLogin);
}

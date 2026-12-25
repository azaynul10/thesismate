package com.thesismate.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.thesismate.model.ProjectRequirement;

public interface ProjectRequirementRepository extends JpaRepository<ProjectRequirement, Long> {

    List<ProjectRequirement> findByGroup_IdOrderByNumberAsc(Long groupId);

    @Query("select coalesce(max(r.number), 0) from ProjectRequirement r where r.group.id = :groupId")
    int lastNumber(@Param("groupId") Long groupId);
}

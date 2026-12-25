package com.thesismate.repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.thesismate.model.DemoResult;

public interface DemoResultRepository extends JpaRepository<DemoResult, Long> {

    List<DemoResult> findByDemo_Id(Long demoId);

    Optional<DemoResult> findByDemo_IdAndTestCase_Id(Long demoId, Long testCaseId);

    boolean existsByDemo_Id(Long demoId);

    boolean existsByTestCase_Id(Long testCaseId);

    boolean existsByTestCase_Requirement_Id(Long requirementId);

    /** Test cases of the group that already have a result at some demo. */
    @Query("select distinct r.testCase.id from DemoResult r where r.demo.group.id = :groupId")
    Set<Long> testedCaseIds(@Param("groupId") Long groupId);
}

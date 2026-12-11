package com.thesismate.service;

import org.springframework.stereotype.Component;

import com.thesismate.model.Allocation;

/**
 * F4's completion rule, now backed by the real F7 state: a supervision counts as completed only when
 * its allocation is COMPLETED. An ENDED allocation was replaced through an F8 supervisor change, so
 * its students cannot rate it. SupervisionCompletionService moves allocations to COMPLETED.
 */
@Component
public class EndedAllocationCompletionPolicy implements SupervisionCompletionPolicy {

    @Override
    public boolean isCompleted(Allocation allocation) {
        return allocation.getStatus() == Allocation.Status.COMPLETED;
    }
}
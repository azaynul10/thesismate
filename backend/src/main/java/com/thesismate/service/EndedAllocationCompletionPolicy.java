package com.thesismate.service;

import org.springframework.stereotype.Component;

import com.thesismate.model.Allocation;

/**
 * Temporary rule agreed with F7/F8: an ENDED allocation counts as completed.
 * When F7/F8 adds a real completion event, change this one method; F4 itself does not need to change.
 */
@Component
public class EndedAllocationCompletionPolicy implements SupervisionCompletionPolicy {

    @Override
    public boolean isCompleted(Allocation allocation) {
        return allocation.getStatus() == Allocation.Status.ENDED;
    }
}

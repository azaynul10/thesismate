package com.thesismate.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

import com.thesismate.service.EndedAllocationCompletionPolicy;

class AllocationTest {

    private Allocation allocation() {
        AppUser leader = new AppUser("l@thesismate.test", "Leader", Role.STUDENT, "pw", "20000001");
        AppUser supervisor = new AppUser("s@thesismate.test", "Supervisor", Role.SUPERVISOR, "pw", null);
        StudentGroup group = new StudentGroup(Track.THESIS, "Fall 2026", leader);
        return new Allocation(group, supervisor, SupervisorRole.SUPERVISOR, "Fall 2026", null);
    }

    @Test
    void completingAnActiveAllocationSetsStatusAndTime() {
        Allocation a = allocation();
        assertNull(a.getCompletedAt());
        a.complete();
        assertEquals(Allocation.Status.COMPLETED, a.getStatus());
        assertNotNull(a.getCompletedAt());
    }

    @Test
    void anEndedAllocationCannotBeCompleted() {
        Allocation a = allocation();
        a.end();
        assertThrows(IllegalStateException.class, a::complete);
    }

    @Test
    void aCompletedAllocationCannotBeCompletedAgain() {
        Allocation a = allocation();
        a.complete();
        assertThrows(IllegalStateException.class, a::complete);
    }

    @Test
    void onlyACompletedAllocationCountsAsCompletedForRatings() {
        EndedAllocationCompletionPolicy policy = new EndedAllocationCompletionPolicy();
        Allocation active = allocation();
        Allocation ended = allocation();
        ended.end();
        Allocation completed = allocation();
        completed.complete();
        assertEquals(false, policy.isCompleted(active));
        assertEquals(false, policy.isCompleted(ended));
        assertEquals(true, policy.isCompleted(completed));
    }
}
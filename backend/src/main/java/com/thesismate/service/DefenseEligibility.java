package com.thesismate.service;

import com.thesismate.model.StudentGroup;

/**
 * F22 port used by F13's final defense list: a track can refuse to let a group onto the list until its own
 * requirements are met. Implementations throw a 409 with the reason; groups they do not care about pass.
 */
public interface DefenseEligibility {

    void requireReady(StudentGroup group);
}

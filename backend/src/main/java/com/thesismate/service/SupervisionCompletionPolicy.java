package com.thesismate.service;

import com.thesismate.model.Allocation;

/**
 * F4 port: decides whether a supervision is "formally completed", which is when its students may rate it.
 * The real rule belongs to F7/F8 (Prisun); F4 only asks this question.
 */
public interface SupervisionCompletionPolicy {

    boolean isCompleted(Allocation allocation);
}

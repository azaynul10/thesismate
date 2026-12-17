package com.thesismate.dto;

import com.thesismate.model.Track;

/**
 * F14: one similar topic. source is REGISTERED_TOPIC (another group's topic) or TOPIC_POST (a supervisor's F5 post).
 * scorePercent is the cosine similarity times 100; level is HIGH, MEDIUM or LOW.
 */
public record SimilarMatchView(
        String source,
        String title,
        String excerpt,
        Track track,
        String semester,
        int scorePercent,
        String level) {
}

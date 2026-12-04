package com.thesismate.dto;

import com.thesismate.model.Phase;

/**
 * F23: one phase of the release page. canPublish is true when the viewer may publish or edit now;
 * note says why not (no repository, window closed, release locked, and so on). release is empty before publishing.
 */
public record PhaseReleaseView(Phase phase, boolean canPublish, String note, ProjectReleaseView release) {
}

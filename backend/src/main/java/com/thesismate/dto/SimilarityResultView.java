package com.thesismate.dto;

import java.util.List;

/** F14: the top matches (best first), whether any is similar enough to warn, and how many topics were compared. */
public record SimilarityResultView(List<SimilarMatchView> matches, boolean warning, int comparedWith) {
}

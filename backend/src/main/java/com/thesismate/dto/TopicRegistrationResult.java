package com.thesismate.dto;

/** F14: the saved topic plus the similarity warning computed for it (the topic is saved even with a warning). */
public record TopicRegistrationResult(RegisteredTopicView topic, SimilarityResultView similarity) {
}

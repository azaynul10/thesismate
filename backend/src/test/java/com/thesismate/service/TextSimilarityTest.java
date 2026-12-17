package com.thesismate.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/** F14: the TF-IDF engine on its own (no database, no Spring). */
class TextSimilarityTest {

    private static final String PHISHING = TextSimilarity.compose("Phishing email detection with machine learning",
            "We classify phishing emails using retrieval augmented generation and a language model.");
    private static final String FARMING = TextSimilarity.compose("Bangla speech recognition for rural farmers",
            "A voice assistant that answers crop questions in spoken Bangla.");

    @Test
    void tokensDropStopWordsShortWordsAndEndings() {
        assertEquals(List.of("detect", "phish", "email", "machine", "learn"),
                TextSimilarity.tokens("Detecting phishing emails using machine learning"));
    }

    @Test
    void stemmerMakesRelatedFormsEqual() {
        assertEquals("learn", TextSimilarity.stem("learning"));
        assertEquals("learn", TextSimilarity.stem("learned"));
        assertEquals("model", TextSimilarity.stem("models"));
        assertEquals("class", TextSimilarity.stem("classes"));
        assertEquals("process", TextSimilarity.stem("process"));
    }

    @Test
    void nullAndBlankTextGiveNoTokens() {
        assertTrue(TextSimilarity.tokens(null).isEmpty());
        assertTrue(TextSimilarity.tokens("  the of a  ").isEmpty());
    }

    @Test
    void identicalTextsScoreOne() {
        double[] scores = TextSimilarity.scores(PHISHING, List.of(PHISHING));
        assertEquals(1.0, scores[0], 0.0001);
    }

    @Test
    void textsWithNoSharedWordsScoreZero() {
        double[] scores = TextSimilarity.scores(PHISHING, List.of(FARMING));
        assertEquals(0.0, scores[0], 0.0000001);
    }

    @Test
    void relatedTextScoresHigherThanUnrelatedText() {
        String related = TextSimilarity.compose("Detecting phishing emails with a language model",
                "Machine learning classifier for phishing email messages.");
        double[] scores = TextSimilarity.scores(PHISHING, List.of(FARMING, related));
        assertEquals(2, scores.length);
        assertTrue(scores[1] > scores[0]);
        assertTrue(scores[1] > 0.3);
    }

    @Test
    void scoresStayBetweenZeroAndOne() {
        double[] scores = TextSimilarity.scores(PHISHING, List.of(PHISHING, FARMING, "", "email"));
        for (double s : scores) {
            assertTrue(s >= 0.0 && s <= 1.0);
        }
    }

    @Test
    void emptyQueryScoresZeroEverywhere() {
        double[] scores = TextSimilarity.scores("", List.of(PHISHING, FARMING));
        assertEquals(0.0, scores[0], 0.0);
        assertEquals(0.0, scores[1], 0.0);
    }

    @Test
    void noDocumentsGiveNoScores() {
        assertEquals(0, TextSimilarity.scores(PHISHING, List.of()).length);
    }

    @Test
    void titleCountsMoreThanTheAbstract() {
        // same words, but in the first text they are in the title and in the second only in the abstract
        String inTitle = TextSimilarity.compose("Drone", "Crop survey in rural areas.");
        String inAbstract = TextSimilarity.compose("Crop", "Drone survey in rural areas.");
        double[] scores = TextSimilarity.scores(TextSimilarity.compose("Drone", ""), List.of(inTitle, inAbstract));
        assertTrue(scores[0] > scores[1]);
    }
}

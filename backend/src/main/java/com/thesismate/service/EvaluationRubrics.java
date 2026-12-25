package com.thesismate.service;

import java.util.List;

import com.thesismate.model.Track;

/**
 * F19: the presentation rubric of each track. The points of a rubric always add up to 100, so an evaluator's
 * total is a percentage. Keys are stored with the scores, so never rename one that has been used.
 */
public final class EvaluationRubrics {

    public record Criterion(String key, String label, String description, int maxPoints) {
    }

    private static final List<Criterion> THESIS = List.of(
            new Criterion("problem", "Problem and literature", "Clear research problem, grounded in related work", 20),
            new Criterion("method", "Methodology", "Sound method, data and evaluation plan", 25),
            new Criterion("results", "Progress and results", "Results or progress expected for this phase", 25),
            new Criterion("presentation", "Presentation", "Clear structure, slides and delivery", 15),
            new Criterion("answers", "Questions and answers", "Understands and defends the work", 15));

    private static final List<Criterion> PROJECT = List.of(
            new Criterion("requirements", "Requirements and scope", "Real need, clear and testable requirements", 15),
            new Criterion("design", "System design", "Suitable architecture, data model and interface", 20),
            new Criterion("demo", "Working demonstration", "The prototype works as expected for this phase", 30),
            new Criterion("engineering", "Code quality and testing", "Maintainable code, tests and version control", 20),
            new Criterion("answers", "Presentation and answers", "Clear demonstration, understands the work", 15));

    private static final List<Criterion> INTERNSHIP = List.of(
            new Criterion("work", "Work performed", "Substance and quality of the assigned work", 30),
            new Criterion("learning", "Learning outcomes", "Skills gained and linked to the degree", 25),
            new Criterion("professional", "Professional conduct", "Responsibility, teamwork and work ethic", 15),
            new Criterion("presentation", "Presentation", "Clear structure, slides and delivery", 15),
            new Criterion("answers", "Questions and answers", "Understands and explains the work", 15));

    private EvaluationRubrics() {
    }

    public static List<Criterion> forTrack(Track track) {
        return switch (track) {
            case THESIS -> THESIS;
            case PROJECT -> PROJECT;
            case INTERNSHIP -> INTERNSHIP;
        };
    }
}

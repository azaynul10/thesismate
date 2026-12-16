package com.thesismate.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * F14: TF-IDF cosine similarity written in plain Java (no library does the matching).
 *
 * Steps: lower-case the text, split it into words, drop stop words and very short words, cut simple endings
 * (learning, learned, models, classes), count each word (sublinear tf = 1 + ln(count)), weight it by a smoothed
 * idf = ln((n + 1) / (df + 1)) + 1 over the compared texts plus the query, and take the cosine of the two vectors.
 * The result is between 0 (no shared words) and 1 (same words with the same weights).
 */
public final class TextSimilarity {

    private static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList((
            "the a an and or but of to in on at by for with from as is are was were be been being this that these "
            + "those it its into over under about we our us you your they their than then also can could may might "
            + "will would should such using use used based via new not no yes more most other some any each which "
            + "who whom what when where how while during between among through study paper research system proposed "
            + "approach").split(" ")));

    private TextSimilarity() {
    }

    /** The title counts three times as much as the abstract because it states the topic most directly. */
    public static String compose(String title, String abstractText) {
        String t = title == null ? "" : title;
        String a = abstractText == null ? "" : abstractText;
        return t + " " + t + " " + t + " " + a;
    }

    /** Words of a text after cleaning, in order (duplicates kept so that counting works). */
    public static List<String> tokens(String text) {
        List<String> words = new ArrayList<>();
        if (text == null) {
            return words;
        }
        for (String raw : text.toLowerCase().split("[^a-z0-9]+")) {
            if (raw.length() < 3 || STOP_WORDS.contains(raw)) {
                continue;
            }
            String word = stem(raw);
            if (word.length() >= 3) {
                words.add(word);
            }
        }
        return words;
    }

    /** Very small stemmer: removes ing, ed, es or a plural s so that learn, learning and learned match. */
    static String stem(String w) {
        if (w.length() > 5 && w.endsWith("ing")) {
            return w.substring(0, w.length() - 3);
        }
        if (w.length() > 4 && w.endsWith("ed")) {
            return w.substring(0, w.length() - 2);
        }
        if (w.length() > 4 && w.endsWith("es")) {
            return w.substring(0, w.length() - 2);
        }
        if (w.length() > 3 && w.endsWith("s") && !w.endsWith("ss")) {
            return w.substring(0, w.length() - 1);
        }
        return w;
    }

    /** Cosine similarity of the query with every document, in the same order as the documents. */
    public static double[] scores(String query, List<String> documents) {
        List<Map<String, Integer>> counts = new ArrayList<>();
        counts.add(count(tokens(query)));
        for (String document : documents) {
            counts.add(count(tokens(document)));
        }

        // document frequency: in how many of the texts (query included) does each word appear
        Map<String, Integer> df = new HashMap<>();
        for (Map<String, Integer> c : counts) {
            for (String word : c.keySet()) {
                df.merge(word, 1, Integer::sum);
            }
        }
        int n = counts.size();

        List<Map<String, Double>> vectors = new ArrayList<>();
        for (Map<String, Integer> c : counts) {
            vectors.add(weigh(c, df, n));
        }

        double[] result = new double[documents.size()];
        Map<String, Double> q = vectors.get(0);
        double qNorm = norm(q);
        for (int i = 0; i < result.length; i++) {
            Map<String, Double> d = vectors.get(i + 1);
            double dNorm = norm(d);
            if (qNorm == 0 || dNorm == 0) {
                result[i] = 0;
                continue;
            }
            double dot = 0;
            for (Map.Entry<String, Double> e : q.entrySet()) {
                Double other = d.get(e.getKey());
                if (other != null) {
                    dot += e.getValue() * other;
                }
            }
            result[i] = Math.min(1.0, dot / (qNorm * dNorm));
        }
        return result;
    }

    private static Map<String, Integer> count(List<String> words) {
        Map<String, Integer> counts = new HashMap<>();
        for (String word : words) {
            counts.merge(word, 1, Integer::sum);
        }
        return counts;
    }

    private static Map<String, Double> weigh(Map<String, Integer> counts, Map<String, Integer> df, int n) {
        Map<String, Double> vector = new HashMap<>();
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            double tf = 1 + Math.log(e.getValue());
            double idf = Math.log((n + 1.0) / (df.get(e.getKey()) + 1.0)) + 1;
            vector.put(e.getKey(), tf * idf);
        }
        return vector;
    }

    private static double norm(Map<String, Double> vector) {
        double sum = 0;
        for (double v : vector.values()) {
            sum += v * v;
        }
        return Math.sqrt(sum);
    }
}

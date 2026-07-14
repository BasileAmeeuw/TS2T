package com.jdc.speechtotext.summary;

import java.util.*;

/**
 * Extractive text summariser using a TF-based sentence scoring algorithm.
 *
 * How it works (a real NLP technique):
 *  1. Tokenise the input into sentences.
 *  2. Compute term-frequency for each word (excluding stop-words).
 *  3. Score each sentence by the average TF of its content words.
 *  4. Apply positional weighting (first sentences get a bonus).
 *  5. Return the top-N sentences in their original order.
 *
 * This works for both French and English text.
 */
public class TextSummarizer {

    private static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList(
            // French
            "le", "la", "les", "un", "une", "des", "de", "du", "d", "l",
            "et", "ou", "mais", "donc", "or", "ni", "car",
            "je", "tu", "il", "elle", "on", "nous", "vous", "ils", "elles",
            "me", "te", "se", "lui", "leur", "y", "en",
            "ce", "cette", "ces", "mon", "ma", "mes", "ton", "ta", "tes",
            "son", "sa", "ses", "notre", "nos", "votre", "vos", "leurs",
            "qui", "que", "quoi", "dont", "ou", "quel", "quelle",
            "ne", "pas", "plus", "jamais", "rien", "tout", "tous", "toute", "toutes",
            "est", "a", "ai", "as", "sont", "ont", "suis", "es", "sommes", "avons", "avez",
            "au", "aux", "avec", "dans", "sur", "sous", "par", "pour", "sans", "chez",
            "si", "que", "qu", "quand", "comme", "ca", "c", "j", "n", "s",
            "etre", "avoir", "faire", "aller", "dire", "voir", "pouvoir",
            "aussi", "tres", "bien", "peu", "trop", "plus", "moins",
            // English
            "the", "a", "an", "is", "are", "was", "were", "be", "been", "being",
            "have", "has", "had", "do", "does", "did", "will", "would", "shall",
            "should", "may", "might", "can", "could", "must",
            "i", "you", "he", "she", "it", "we", "they", "me", "him", "her", "us", "them",
            "my", "your", "his", "its", "our", "their",
            "this", "that", "these", "those",
            "in", "on", "at", "to", "for", "of", "with", "by", "from", "as",
            "and", "or", "but", "not", "so", "if", "then", "than", "when", "where",
            "what", "which", "who", "whom", "how", "why",
            "very", "just", "also", "only", "even"
    ));

    /**
     * Summarise the text, returning up to {@code maxSentences} key sentences.
     */
    public String summarize(String text) {
        return summarize(text, 0);
    }

    /**
     * @param maxSentences maximum sentences to keep; 0 = auto (roughly 30 % of input)
     */
    public String summarize(String text, int maxSentences) {
        if (text == null || text.trim().isEmpty()) return "";

        // Split into sentences
        List<String> sentences = splitSentences(text);
        if (sentences.size() <= 2) return text; // already very short

        if (maxSentences <= 0) {
            maxSentences = Math.max(1, (int) Math.ceil(sentences.size() * 0.3));
        }
        maxSentences = Math.min(maxSentences, sentences.size());

        // Term frequency
        Map<String, Double> tf = computeTF(sentences);

        // Score sentences
        double[] scores = new double[sentences.size()];
        for (int i = 0; i < sentences.size(); i++) {
            scores[i] = scoreSentence(sentences.get(i), tf);
            // Positional bonus – first & second sentences often carry key info
            if (i == 0) scores[i] *= 1.4;
            else if (i == 1) scores[i] *= 1.2;
            else if (i == sentences.size() - 1) scores[i] *= 1.1; // last sentence bonus
        }

        // Select top-scored sentences
        Integer[] indices = new Integer[sentences.size()];
        for (int i = 0; i < indices.length; i++) indices[i] = i;
        Arrays.sort(indices, (a, b) -> Double.compare(scores[b], scores[a]));

        List<Integer> selected = new ArrayList<>();
        for (int i = 0; i < maxSentences; i++) {
            selected.add(indices[i]);
        }
        Collections.sort(selected); // restore original order

        StringBuilder sb = new StringBuilder();
        for (int idx : selected) {
            String s = sentences.get(idx).trim();
            if (s.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(s);
            char last = s.charAt(s.length() - 1);
            if (last != '.' && last != '!' && last != '?') sb.append('.');
        }

        return sb.toString();
    }

    /* ========== INTERNALS ========== */

    private List<String> splitSentences(String text) {
        List<String> sentences = new ArrayList<>();
        // Split on .!? followed by spaces/newlines, or on double newlines
        String[] parts = text.split("(?<=[.!?])\\s+|\\n\\n+");
        for (String p : parts) {
            p = p.trim();
            if (!p.isEmpty()) sentences.add(p);
        }
        // If we got very few sentences, try splitting on newlines
        if (sentences.size() <= 1) {
            sentences.clear();
            for (String line : text.split("\\n")) {
                line = line.trim();
                if (!line.isEmpty()) sentences.add(line);
            }
        }
        return sentences;
    }

    private Map<String, Double> computeTF(List<String> sentences) {
        Map<String, Integer> counts = new HashMap<>();
        int totalWords = 0;
        for (String s : sentences) {
            for (String w : tokenize(s)) {
                if (!STOP_WORDS.contains(w)) {
                    counts.merge(w, 1, Integer::sum);
                    totalWords++;
                }
            }
        }
        Map<String, Double> tf = new HashMap<>();
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            tf.put(e.getKey(), (double) e.getValue() / Math.max(totalWords, 1));
        }
        return tf;
    }

    private double scoreSentence(String sentence, Map<String, Double> tf) {
        String[] tokens = tokenize(sentence);
        double score = 0;
        int count = 0;
        for (String w : tokens) {
            if (!STOP_WORDS.contains(w)) {
                score += tf.getOrDefault(w, 0.0);
                count++;
            }
        }
        return count > 0 ? score / count : 0;
    }

    private String[] tokenize(String text) {
        return text.toLowerCase()
                .replaceAll("[^a-z\u00e0\u00e2\u00e4\u00e9\u00e8\u00ea\u00eb\u00ef\u00ee\u00f4\u00f9\u00fb\u00fc\u00ff\u00e7\u0153\u00e6\\s]", "")
                .split("\\s+");
    }
}

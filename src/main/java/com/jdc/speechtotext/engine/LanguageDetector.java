package com.jdc.speechtotext.engine;

import java.util.*;

/**
 * Simple word-frequency-based language detector for FR, EN, NL, DE.
 */
public class LanguageDetector {

    private static final Map<String, Set<String>> COMMON_WORDS = new HashMap<>();

    static {
        COMMON_WORDS.put("fr", new HashSet<>(Arrays.asList(
                "le", "la", "les", "de", "des", "du", "un", "une", "et", "est",
                "en", "que", "qui", "dans", "ce", "il", "ne", "sur", "pas", "plus",
                "par", "je", "avec", "tout", "faire", "son", "mais", "nous", "comme",
                "ou", "si", "leur", "cette", "aussi", "elle", "pour", "sont",
                "se", "au", "aux", "ont", "ses", "sa", "a", "y", "mais",
                "bien", "peut", "tous", "fait", "deux", "avoir",
                "où", "avant", "nos", "entre", "sous", "sans", "chez",
                "bonjour", "merci", "oui", "non", "votre", "notre", "vous"
        )));
        COMMON_WORDS.put("en", new HashSet<>(Arrays.asList(
                "the", "be", "to", "of", "and", "a", "in", "that", "have", "i",
                "it", "for", "not", "on", "with", "he", "as", "you", "do", "at",
                "this", "but", "his", "by", "from", "they", "we", "say", "her",
                "she", "or", "an", "will", "my", "one", "all", "would", "there",
                "their", "what", "so", "up", "out", "if", "about", "who", "get",
                "which", "go", "me", "when", "make", "can", "like", "time", "no",
                "just", "him", "know", "take", "people", "into", "year", "your",
                "good", "some", "could", "them", "see", "other", "than", "then",
                "hello", "yes", "please", "thank", "thanks"
        )));
        COMMON_WORDS.put("nl", new HashSet<>(Arrays.asList(
                "de", "het", "een", "van", "en", "in", "is", "dat", "op", "te",
                "zijn", "voor", "met", "niet", "aan", "er", "maar", "om", "ook",
                "als", "bij", "nog", "wel", "dan", "die", "wat", "uit", "worden",
                "naar", "kan", "ze", "meer", "al", "heeft", "tot", "werd", "over",
                "heb", "hun", "daar", "deze", "hebben", "veel", "door", "twee"
        )));
        COMMON_WORDS.put("de", new HashSet<>(Arrays.asList(
                "der", "die", "und", "in", "den", "von", "zu", "das", "mit", "sich",
                "des", "auf", "ist", "im", "dem", "nicht", "ein", "eine",
                "als", "auch", "es", "an", "werden", "aus", "er", "hat", "dass",
                "sie", "nach", "wird", "bei", "einer", "um", "am", "sind", "noch",
                "wie", "einem", "so", "zum", "war", "haben", "nur", "oder",
                "aber", "vor", "zur", "bis", "mehr", "durch", "man", "dann"
        )));
    }

    /**
     * Detect language from text.
     *
     * @return language code ("fr", "en", "nl", "de") or null if uncertain
     */
    public static String detect(String text) {
        if (text == null || text.trim().length() < 10) return null;

        String[] words = text.toLowerCase().split("\\s+");
        if (words.length < 3) return null;

        Map<String, Integer> scores = new HashMap<>();
        for (String lang : COMMON_WORDS.keySet()) {
            scores.put(lang, 0);
        }

        for (String word : words) {
            word = word.replaceAll("[^a-z\u00e0\u00e2\u00e4\u00e9\u00e8\u00ea\u00eb\u00ef\u00ee\u00f4\u00f9\u00fb\u00fc\u00e7\u0153\u00e6\u00f6\u00df]", "");
            if (word.isEmpty()) continue;
            for (Map.Entry<String, Set<String>> entry : COMMON_WORDS.entrySet()) {
                if (entry.getValue().contains(word)) {
                    scores.put(entry.getKey(), scores.get(entry.getKey()) + 1);
                }
            }
        }

        String best = null;
        int bestScore = 0;
        int secondBest = 0;
        for (Map.Entry<String, Integer> entry : scores.entrySet()) {
            if (entry.getValue() > bestScore) {
                secondBest = bestScore;
                bestScore = entry.getValue();
                best = entry.getKey();
            } else if (entry.getValue() > secondBest) {
                secondBest = entry.getValue();
            }
        }

        if (bestScore < 2 || bestScore <= secondBest) return null;
        return best;
    }

    /**
     * Detect STT language (fr/en/nl supported by Vosk models).
     *
     * @return "fr", "en", or "nl", or null if uncertain
     */
    public static String detectSttLanguage(String text) {
        String lang = detect(text);
        if ("fr".equals(lang)) return "fr";
        if ("en".equals(lang)) return "en";
        if ("nl".equals(lang)) return "nl";
        return null;
    }
}

package com.jdc.speechtotext.translate;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.*;

/**
 * Offline multi-language translator using bundled dictionaries.
 * Supported languages: FR, EN, NL, DE
 *
 * Direct dictionaries: fr↔en, fr↔nl, fr↔de
 * Other pairs use pivot translation through French.
 */
public class OfflineTranslator {

    public static final String[][] LANGUAGES = {
            {"fr", "Fran\u00e7ais"},
            {"en", "English"},
            {"nl", "Nederlands"},
            {"de", "Deutsch"},
    };

    // Cache: "fr_en" → {phrases, words}
    private final Map<String, Map<String, String>> phrasesCache = new HashMap<>();
    private final Map<String, Map<String, String>> wordsCache = new HashMap<>();

    public OfflineTranslator() {
    }

    /* ========== PUBLIC API ========== */

    public String translate(String text, String sourceLang, String targetLang) {
        if (text == null || text.isEmpty()) return "";
        if (sourceLang.equals(targetLang)) return text;

        // Check for direct dictionary
        String directKey = sourceLang + "_" + targetLang;
        if (hasDictionary(directKey)) {
            return translateDirect(text, directKey);
        }

        // Pivot through French
        if (!sourceLang.equals("fr") && !targetLang.equals("fr")) {
            String pivotKey1 = sourceLang + "_fr";
            String pivotKey2 = "fr_" + targetLang;
            if (hasDictionary(pivotKey1) && hasDictionary(pivotKey2)) {
                String intermediate = translateDirect(text, pivotKey1);
                return translateDirect(intermediate, pivotKey2);
            }
        }

        return "[Pas de dictionnaire " + sourceLang + " \u2192 " + targetLang + "] " + text;
    }

    /** Backward-compatible: FR → EN */
    public String translate(String text) {
        return translate(text, "fr", "en");
    }

    /* ========== DICTIONARY MANAGEMENT ========== */

    private boolean hasDictionary(String key) {
        ensureLoaded(key);
        return wordsCache.containsKey(key);
    }

    private void ensureLoaded(String key) {
        if (wordsCache.containsKey(key)) return;

        String resource = "/dict/" + key + ".txt";
        try (InputStream is = getClass().getResourceAsStream(resource)) {
            if (is != null) {
                Map<String, String> phrases = new LinkedHashMap<>();
                Map<String, String> words = new HashMap<>();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, "UTF-8"))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        line = line.trim();
                        if (line.isEmpty() || line.startsWith("#")) continue;
                        int eq = line.indexOf('=');
                        if (eq <= 0) continue;
                        String src = line.substring(0, eq).trim().toLowerCase();
                        String tgt = line.substring(eq + 1).trim();
                        if (src.contains(" ")) {
                            phrases.put(src, tgt);
                        } else {
                            words.put(src, tgt);
                        }
                    }
                }
                phrasesCache.put(key, phrases);
                wordsCache.put(key, words);
            }
        } catch (Exception ignored) {
        }
    }

    /* ========== TRANSLATION ENGINE ========== */

    private String translateDirect(String text, String dictKey) {
        Map<String, String> phrases = phrasesCache.getOrDefault(dictKey, Collections.<String, String>emptyMap());
        Map<String, String> words = wordsCache.getOrDefault(dictKey, Collections.<String, String>emptyMap());

        StringBuilder result = new StringBuilder();
        String[] blocks = text.split("(?<=[\\.!?\\n])\\s*");
        for (String block : blocks) {
            block = block.trim();
            if (block.isEmpty()) continue;
            if (result.length() > 0) result.append(" ");
            result.append(translateSentence(block, phrases, words));
        }
        return result.toString().trim();
    }

    private String translateSentence(String sentence,
                                     Map<String, String> phrases,
                                     Map<String, String> words) {
        if (sentence.isEmpty()) return "";

        String lower = sentence.toLowerCase();

        // 1. Replace known multi-word phrases first (longest first)
        List<Map.Entry<String, String>> sorted = new ArrayList<>(phrases.entrySet());
        sorted.sort((a, b) -> Integer.compare(b.getKey().length(), a.getKey().length()));
        for (Map.Entry<String, String> entry : sorted) {
            lower = lower.replace(entry.getKey(), entry.getValue());
        }

        // 2. Tokenise and translate word by word
        String[] tokens = lower.split("\\s+");
        StringBuilder translated = new StringBuilder();

        for (String token : tokens) {
            String punct = "";
            String raw = token;
            while (!raw.isEmpty() && !Character.isLetterOrDigit(raw.charAt(raw.length() - 1))
                    && raw.charAt(raw.length() - 1) != '\'') {
                punct = raw.charAt(raw.length() - 1) + punct;
                raw = raw.substring(0, raw.length() - 1);
            }

            if (raw.contains("'")) {
                String[] parts = raw.split("'", 2);
                String prefix = lookupWord(parts[0] + "'", words);
                if (prefix == null) prefix = lookupWord(parts[0], words);
                if (prefix == null) prefix = parts[0];
                String suffix = parts.length > 1 ? lookupWord(parts[1], words) : "";
                if (suffix == null) suffix = parts.length > 1 ? parts[1] : "";
                raw = (prefix + " " + suffix).trim();
            } else {
                String found = lookupWord(raw, words);
                if (found != null) raw = found;
            }

            if (translated.length() > 0) translated.append(' ');
            translated.append(raw).append(punct);
        }

        String out = translated.toString();
        if (!out.isEmpty()) {
            out = Character.toUpperCase(out.charAt(0)) + out.substring(1);
        }
        return out;
    }

    private String lookupWord(String word, Map<String, String> dict) {
        if (word == null || word.isEmpty()) return null;
        String key = word.toLowerCase().replace("'", "");
        String found = dict.get(key);
        if (found != null) return found;
        return dict.get(word.toLowerCase());
    }
}

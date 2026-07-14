package com.jdc.speechtotext.engine;

import org.vosk.Model;
import org.vosk.Recognizer;

/**
 * Wraps the Vosk speech recognition engine.
 * Processes raw PCM audio (16 kHz, 16-bit mono) and fires callbacks with recognised text.
 */
public class SpeechEngine implements AutoCloseable {

    public interface TextCallback {
        void onText(String text, boolean isFinal);
    }

    private final Model model;
    private final Recognizer recognizer;

    public SpeechEngine(String modelPath) throws Exception {
        model = new Model(modelPath);
        recognizer = new Recognizer(model, 16000);
    }

    /**
     * Feed raw PCM data to the recogniser.
     * The callback is invoked with partial or final results.
     */
    public synchronized void processAudio(byte[] data, int length, TextCallback callback) {
        if (recognizer.acceptWaveForm(data, length)) {
            String result = recognizer.getResult();
            String text = extractField(result, "text");
            if (!text.isEmpty()) {
                callback.onText(text, true);
            }
        } else {
            String partial = recognizer.getPartialResult();
            String text = extractField(partial, "partial");
            if (!text.isEmpty()) {
                callback.onText(text, false);
            }
        }
    }

    /**
     * Simple JSON field extractor for Vosk output like {"text" : "hello"}.
     * Avoids adding a JSON dependency for this trivial structure.
     */
    private static String extractField(String json, String key) {
        String search = "\"" + key + "\"";
        int idx = json.indexOf(search);
        if (idx == -1) return "";

        idx = json.indexOf(':', idx + search.length());
        if (idx == -1) return "";

        int start = json.indexOf('"', idx + 1);
        if (start == -1) return "";

        int end = json.indexOf('"', start + 1);
        if (end == -1) return "";

        String raw = json.substring(start + 1, end);
        raw = decodeJsonEscapes(raw);
        return fixEncoding(raw);
    }

    /**
     * Decode JSON string escape sequences (unicode, \\, \", \n, etc.)
     */
    private static String decodeJsonEscapes(String s) {
        if (s.indexOf('\\') == -1) return s;
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char next = s.charAt(i + 1);
                switch (next) {
                    case '"':  sb.append('"');  i++; break;
                    case '\\': sb.append('\\'); i++; break;
                    case '/':  sb.append('/');  i++; break;
                    case 'n':  sb.append('\n'); i++; break;
                    case 'r':  sb.append('\r'); i++; break;
                    case 't':  sb.append('\t'); i++; break;
                    case 'u':
                        if (i + 5 < s.length()) {
                            try {
                                int cp = Integer.parseInt(s.substring(i + 2, i + 6), 16);
                                sb.append((char) cp);
                                i += 5;
                            } catch (NumberFormatException e) {
                                sb.append(c);
                            }
                        } else {
                            sb.append(c);
                        }
                        break;
                    default:
                        sb.append(c);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /**
     * Fix encoding issues where UTF-8 bytes were incorrectly decoded as Latin-1.
     * Example: "Ã§" (C3 A7 as Latin-1) should be "ç" (C3 A7 as UTF-8).
     */
    private static String fixEncoding(String text) {
        // Detect common UTF-8-as-Latin1 signatures: chars in C0-FF range followed by 80-BF
        boolean needsFix = false;
        for (int i = 0; i < text.length() - 1; i++) {
            char c = text.charAt(i);
            char n = text.charAt(i + 1);
            if (c >= 0xC0 && c <= 0xDF && n >= 0x80 && n <= 0xBF) {
                needsFix = true;
                break;
            }
        }
        if (!needsFix) return text;

        try {
            byte[] bytes = text.getBytes("ISO-8859-1");
            return new String(bytes, "UTF-8");
        } catch (Exception e) {
            return text;
        }
    }

    @Override
    public void close() {
        if (recognizer != null) recognizer.close();
        if (model != null) model.close();
    }
}

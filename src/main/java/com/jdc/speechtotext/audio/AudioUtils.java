package com.jdc.speechtotext.audio;

/**
 * Utility methods for PCM 16-bit audio processing.
 */
public class AudioUtils {

    /**
     * Compute RMS level from PCM 16-bit signed little-endian mono data.
     *
     * @return level 0-100
     */
    public static int computeLevel(byte[] data, int length) {
        if (length < 2) return 0;
        long sum = 0;
        int samples = length / 2;
        for (int i = 0; i < length - 1; i += 2) {
            int sample = (data[i] & 0xFF) | (data[i + 1] << 8);
            sum += (long) sample * sample;
        }
        double rms = Math.sqrt((double) sum / samples);
        int level = (int) (rms * 100.0 / 32768.0);
        return Math.min(100, Math.max(0, level));
    }

    /**
     * Check if audio level passes the noise gate.
     *
     * @param level          current audio level 0-100
     * @param noiseThreshold 0 = no filtering (everything passes), higher = more filtering
     */
    public static boolean passesNoiseGate(int level, int noiseThreshold) {
        if (noiseThreshold <= 0) return true;
        return level >= noiseThreshold;
    }
}

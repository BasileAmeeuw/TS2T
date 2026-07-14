package com.jdc.speechtotext.audio;

import com.jdc.speechtotext.engine.SpeechEngine;

import javax.sound.sampled.*;
import java.util.function.IntConsumer;

/**
 * Captures audio from a selected microphone / line-in device.
 * Audio format: 16 kHz, 16-bit, mono, signed, little-endian (Vosk requirement).
 */
public class MicrophoneCapture {

    private static final AudioFormat FORMAT = new AudioFormat(16000, 16, 1, true, false);
    private final String mixerName;
    private TargetDataLine line;
    private volatile boolean running = false;

    public MicrophoneCapture(String mixerName) {
        this.mixerName = mixerName;
    }

    public void start(SpeechEngine engine, SpeechEngine.TextCallback callback,
                      IntConsumer levelCallback, int noiseThreshold) throws Exception {
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, FORMAT);

        Mixer selectedMixer = null;
        for (Mixer.Info mi : AudioSystem.getMixerInfo()) {
            if (mi.getName().equals(mixerName)) {
                Mixer mixer = AudioSystem.getMixer(mi);
                if (mixer.isLineSupported(info)) {
                    selectedMixer = mixer;
                    break;
                }
            }
        }

        if (selectedMixer != null) {
            line = (TargetDataLine) selectedMixer.getLine(info);
        } else {
            line = (TargetDataLine) AudioSystem.getLine(info);
        }

        line.open(FORMAT);
        line.start();
        running = true;

        byte[] buffer = new byte[4096];
        while (running) {
            int bytesRead = line.read(buffer, 0, buffer.length);
            if (bytesRead > 0) {
                int level = AudioUtils.computeLevel(buffer, bytesRead);
                if (levelCallback != null) {
                    levelCallback.accept(level);
                }
                if (AudioUtils.passesNoiseGate(level, noiseThreshold)) {
                    engine.processAudio(buffer, bytesRead, callback);
                }
            }
        }
    }

    public void stop() {
        running = false;
        if (line != null) {
            line.stop();
            line.close();
        }
    }
}

package com.jdc.speechtotext.audio;

import com.jdc.speechtotext.engine.SpeechEngine;

import java.io.InputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.function.IntConsumer;

/**
 * Captures audio data arriving on a network port (UDP or TCP).
 * Expected format: raw PCM 16 kHz, 16-bit, mono, signed, little-endian.
 *
 * Usage example with ffmpeg to send audio:
 *   ffmpeg -i input.wav -ar 16000 -ac 1 -f s16le udp://localhost:5000
 */
public class NetworkAudioCapture {

    private final String bindAddress;
    private final int port;
    private final boolean udp;
    private volatile boolean running = false;
    private DatagramSocket udpSocket;
    private ServerSocket tcpServer;

    private IntConsumer levelCallback;
    private int noiseThreshold;

    public NetworkAudioCapture(String bindAddress, int port, boolean udp) {
        this.bindAddress = bindAddress;
        this.port = port;
        this.udp = udp;
    }

    public void start(SpeechEngine engine, SpeechEngine.TextCallback callback,
                      IntConsumer levelCallback, int noiseThreshold) throws Exception {
        this.levelCallback = levelCallback;
        this.noiseThreshold = noiseThreshold;
        running = true;
        if (udp) {
            startUDP(engine, callback);
        } else {
            startTCP(engine, callback);
        }
    }

    private void processBuffer(SpeechEngine engine, SpeechEngine.TextCallback callback,
                               byte[] data, int length) {
        int level = AudioUtils.computeLevel(data, length);
        if (levelCallback != null) {
            levelCallback.accept(level);
        }
        if (AudioUtils.passesNoiseGate(level, noiseThreshold)) {
            engine.processAudio(data, length, callback);
        }
    }

    private void startUDP(SpeechEngine engine, SpeechEngine.TextCallback callback) throws Exception {
        InetAddress addr = InetAddress.getByName(bindAddress);
        udpSocket = new DatagramSocket(port, addr);
        udpSocket.setSoTimeout(500);
        byte[] buffer = new byte[4096];

        while (running) {
            DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
            try {
                udpSocket.receive(packet);
                if (packet.getLength() > 0) {
                    processBuffer(engine, callback, packet.getData(), packet.getLength());
                }
            } catch (java.net.SocketTimeoutException ignored) {
            }
        }
    }

    private void startTCP(SpeechEngine engine, SpeechEngine.TextCallback callback) throws Exception {
        InetAddress addr = InetAddress.getByName(bindAddress);
        tcpServer = new ServerSocket(port, 50, addr);
        tcpServer.setSoTimeout(500);

        while (running) {
            Socket client;
            try {
                client = tcpServer.accept();
            } catch (java.net.SocketTimeoutException ignored) {
                continue;
            }

            try {
                InputStream is = client.getInputStream();
                byte[] buffer = new byte[4096];
                int bytesRead;
                while (running && (bytesRead = is.read(buffer)) != -1) {
                    processBuffer(engine, callback, buffer, bytesRead);
                }
            } finally {
                client.close();
            }
        }
    }

    public void stop() {
        running = false;
        try {
            if (udpSocket != null) udpSocket.close();
        } catch (Exception ignored) {
        }
        try {
            if (tcpServer != null) tcpServer.close();
        } catch (Exception ignored) {
        }
    }
}

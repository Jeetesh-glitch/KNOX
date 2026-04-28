package com.knox.voice;

import javax.sound.sampled.*;
import java.io.*;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Text-to-Speech engine for KNOX.
 * <p>
 * Uses a simple approach: on Windows, delegates to PowerShell's
 * {@code System.Speech.Synthesis.SpeechSynthesizer} for natural-sounding TTS.
 * Falls back to a basic beep notification if speech synthesis is unavailable.
 * <p>
 * All speech requests are queued and processed sequentially on a background thread
 * to avoid blocking the caller.
 */
public class SpeechSynthesizer {

    private static final Logger LOG = Logger.getLogger(SpeechSynthesizer.class.getName());

    private final BlockingQueue<String> speechQueue = new LinkedBlockingQueue<>();
    private volatile boolean running = true;
    private Thread speechThread;

    /**
     * Initializes and starts the TTS background thread.
     */
    public void start() {
        speechThread = new Thread(this::processQueue, "KNOX-TTS");
        speechThread.setDaemon(true);
        speechThread.start();
        LOG.info("SpeechSynthesizer started.");
    }

    /**
     * Enqueues text to be spoken. Non-blocking.
     *
     * @param text the text to speak
     */
    public void speak(String text) {
        if (text == null || text.isBlank()) return;
        speechQueue.offer(text);
    }

    /**
     * Stops the TTS engine and releases resources.
     */
    public void stop() {
        running = false;
        if (speechThread != null) {
            speechThread.interrupt();
        }
        LOG.info("SpeechSynthesizer stopped.");
    }

    /**
     * Background loop that drains the speech queue one message at a time.
     */
    private void processQueue() {
        while (running) {
            try {
                String text = speechQueue.take(); // blocks until available
                speakNow(text);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    /**
     * Speaks the given text synchronously using Windows SAPI via PowerShell.
     * This approach gives natural-sounding speech on Windows without any
     * external dependencies.
     */
    private void speakNow(String text) {
        try {
            // Escape single quotes for PowerShell
            String escaped = text.replace("'", "''");

            ProcessBuilder pb = new ProcessBuilder(
                "powershell", "-Command",
                "Add-Type -AssemblyName System.Speech; " +
                "$synth = New-Object System.Speech.Synthesis.SpeechSynthesizer; " +
                "$synth.Rate = 1; " +
                "$synth.Speak('" + escaped + "');"
            );
            pb.redirectErrorStream(true);
            Process process = pb.start();

            // Consume output to prevent process from blocking
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream()))) {
                while (reader.readLine() != null) { /* drain */ }
            }

            int exitCode = process.waitFor();
            if (exitCode != 0) {
                LOG.warning("TTS process exited with code: " + exitCode);
            }
        } catch (IOException | InterruptedException e) {
            LOG.log(Level.WARNING, "TTS failed, falling back to console output.", e);
            System.out.println("[KNOX speaks]: " + text);
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
        }
    }
}

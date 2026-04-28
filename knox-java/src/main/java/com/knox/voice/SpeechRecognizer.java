package com.knox.voice;

import com.knox.core.Config;
import org.vosk.Model;
import org.vosk.Recognizer;

import javax.sound.sampled.*;
import java.io.File;
import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Speech-to-Text engine using Vosk (offline recognition).
 * <p>
 * Captures audio from the default microphone at 16kHz, 16-bit mono,
 * and feeds it to the Vosk recognizer on a daemon thread.
 * When a phrase is finalized, the registered callback is invoked.
 */
public class SpeechRecognizer {

    private static final Logger LOG = Logger.getLogger(SpeechRecognizer.class.getName());

    @FunctionalInterface
    public interface SpeechCallback {
        void onSpeechRecognized(String text);
    }

    private Model model;
    private Recognizer recognizer;
    private TargetDataLine microphone;
    private Thread recognitionThread;
    private volatile boolean listening = false;
    private SpeechCallback callback;

    /**
     * Initializes the Vosk model. Call this before {@link #startListening()}.
     *
     * @return true if initialization succeeded
     */
    public boolean initialize() {
        try {
            File modelDir = new File(Config.VOSK_MODEL_PATH);
            if (!modelDir.exists() || !modelDir.isDirectory()) {
                LOG.severe("Vosk model not found at: " + modelDir.getAbsolutePath());
                LOG.severe("Download from https://alphacephei.com/vosk/models " +
                           "and extract to " + Config.VOSK_MODEL_PATH);
                return false;
            }

            model = new Model(Config.VOSK_MODEL_PATH);
            recognizer = new Recognizer(model, Config.VOSK_SAMPLE_RATE);
            LOG.info("Vosk model loaded successfully from " + Config.VOSK_MODEL_PATH);
            return true;

        } catch (IOException e) {
            LOG.log(Level.SEVERE, "Failed to load Vosk model.", e);
            return false;
        }
    }

    /**
     * Registers the callback that fires when speech is recognized.
     */
    public void setCallback(SpeechCallback callback) {
        this.callback = callback;
    }

    /**
     * Starts capturing audio and recognizing speech.
     */
    public void startListening() {
        if (listening) return;

        try {
            AudioFormat format = new AudioFormat(
                Config.VOSK_SAMPLE_RATE, 16, 1, true, false
            );
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);

            if (!AudioSystem.isLineSupported(info)) {
                LOG.severe("Microphone not supported with required format.");
                return;
            }

            microphone = (TargetDataLine) AudioSystem.getLine(info);
            microphone.open(format);
            microphone.start();

            listening = true;
            recognitionThread = new Thread(this::recognitionLoop, "KNOX-STT");
            recognitionThread.setDaemon(true);
            recognitionThread.start();

            LOG.info("Speech recognition started — listening...");

        } catch (LineUnavailableException e) {
            LOG.log(Level.SEVERE, "Microphone unavailable.", e);
        }
    }

    /**
     * Stops listening and releases audio resources.
     */
    public void stopListening() {
        listening = false;
        if (microphone != null) {
            microphone.stop();
            microphone.close();
        }
        if (recognitionThread != null) {
            recognitionThread.interrupt();
        }
        LOG.info("Speech recognition stopped.");
    }

    /**
     * Returns whether the recognizer is currently listening.
     */
    public boolean isListening() {
        return listening;
    }

    /**
     * Releases all Vosk resources.
     */
    public void dispose() {
        stopListening();
        if (recognizer != null) recognizer.close();
        if (model != null) model.close();
    }

    // ── Recognition Loop ─────────────────────────────────────────

    private void recognitionLoop() {
        byte[] buffer = new byte[4096];

        while (listening && !Thread.currentThread().isInterrupted()) {
            int bytesRead = microphone.read(buffer, 0, buffer.length);

            if (bytesRead > 0) {
                if (recognizer.acceptWaveForm(buffer, bytesRead)) {
                    String result = recognizer.getResult();
                    String text = extractText(result);
                    if (!text.isEmpty()) {
                        LOG.info("Recognized: " + text);
                        if (callback != null) {
                            callback.onSpeechRecognized(text);
                        }
                    }
                }
                // Partial results could be logged for UI feedback:
                // String partial = recognizer.getPartialResult();
            }
        }

        // Get any remaining text
        if (recognizer != null) {
            String finalResult = recognizer.getFinalResult();
            String text = extractText(finalResult);
            if (!text.isEmpty() && callback != null) {
                callback.onSpeechRecognized(text);
            }
        }
    }

    /**
     * Extracts the "text" field from Vosk's JSON result.
     * Example input: {"text" : "hello knox"}
     */
    private String extractText(String jsonResult) {
        if (jsonResult == null) return "";
        // Simple extraction without a JSON library to keep it lightweight
        int idx = jsonResult.indexOf("\"text\"");
        if (idx < 0) return "";
        int colon = jsonResult.indexOf(':', idx);
        if (colon < 0) return "";
        int firstQuote = jsonResult.indexOf('"', colon + 1);
        int lastQuote = jsonResult.indexOf('"', firstQuote + 1);
        if (firstQuote < 0 || lastQuote < 0) return "";
        return jsonResult.substring(firstQuote + 1, lastQuote).trim();
    }
}

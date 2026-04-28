package com.knox.core;

import com.knox.ai.GeminiClient;
import com.knox.gesture.GestureClient;
import com.knox.system.SystemController;
import com.knox.voice.SpeechRecognizer;
import com.knox.voice.SpeechSynthesizer;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/**
 * Central orchestration engine for KNOX.
 * <p>
 * Wires together all subsystems: voice recognition (Vosk), TTS,
 * command processing, AI (Gemini), system controller, and gesture client.
 * Modules communicate via the event listener pattern.
 */
public class KnoxEngine {

    private static final Logger LOG = Logger.getLogger(KnoxEngine.class.getName());

    // ── Core components ──────────────────────────────────────────
    private final CommandProcessor commandProcessor;
    private final SpeechSynthesizer tts;
    private final SystemController systemController;

    // ── Optional components (may be null if unavailable) ─────────
    private SpeechRecognizer stt;
    private GeminiClient geminiClient;
    private GestureClient gestureClient;

    // ── State ────────────────────────────────────────────────────
    private boolean micEnabled = false;
    private boolean gestureEnabled = false;

    // ── Event listeners ──────────────────────────────────────────
    private final List<KnoxEventListener> listeners = new ArrayList<>();

    /**
     * Callback interface for UI and other consumers to receive KNOX events.
     */
    public interface KnoxEventListener {
        /** Called when KNOX produces a response. */
        void onResponse(String sender, String message);

        /** Called when the mic status changes. */
        default void onMicStatusChanged(boolean listening) {}

        /** Called when a gesture is detected. */
        default void onGestureDetected(String gesture) {}

        /** Called when KNOX is shutting down. */
        default void onShutdown() {}
    }

    public KnoxEngine() {
        this.commandProcessor = new CommandProcessor();
        this.tts = new SpeechSynthesizer();
        this.systemController = new SystemController();

        // Wire system commands into the command processor
        commandProcessor.setSystemHandler(systemController::execute);
    }

    /**
     * Initializes all subsystems and starts the engine.
     */
    public void start() {
        LOG.info("Starting " + Config.APP_NAME + " v" + Config.APP_VERSION);

        // ── TTS ──────────────────────────────────────────────────
        tts.start();

        // ── AI (Gemini) ──────────────────────────────────────────
        geminiClient = GeminiClient.create();
        if (geminiClient != null) {
            commandProcessor.setAIHandler(geminiClient::ask);
            LOG.info("Gemini AI enabled.");
        } else {
            LOG.info("Gemini AI disabled (no API key).");
        }

        // ── Speech Recognition (Vosk) ────────────────────────────
        stt = new SpeechRecognizer();
        if (stt.initialize()) {
            stt.setCallback(this::handleInput);
            LOG.info("Vosk STT initialized (not yet listening).");
        } else {
            LOG.warning("Vosk STT unavailable — voice input disabled.");
            stt = null;
        }

        // ── Gesture Client ───────────────────────────────────────
        gestureClient = new GestureClient();
        gestureClient.setCallback((gesture, command) -> {
            LOG.info("Gesture: " + gesture + " → " + command);
            for (KnoxEventListener l : listeners) {
                l.onGestureDetected(gesture);
            }
            handleGestureCommand(command);
        });
        gestureClient.start();
        gestureEnabled = true;

        // ── Startup greeting ─────────────────────────────────────
        String greeting = "Hello! I'm " + Config.APP_NAME + ". Ready to assist you.";
        tts.speak(greeting);
        fireResponse(Config.APP_NAME, greeting);

        LOG.info(Config.APP_NAME + " engine started successfully.");
    }

    /**
     * Processes user input (from keyboard or voice).
     */
    public void handleInput(String userInput) {
        if (userInput == null || userInput.isBlank()) return;

        LOG.info("User input: " + userInput);
        fireResponse("You", userInput);

        String response = commandProcessor.processCommand(userInput);

        LOG.info("KNOX response: " + response);
        tts.speak(response);
        fireResponse(Config.APP_NAME, response);

        if (commandProcessor.isExitRequested()) {
            shutdown();
        }
    }

    // ── Voice Control ────────────────────────────────────────────

    /**
     * Toggles microphone listening on/off.
     */
    public void toggleMic() {
        if (stt == null) {
            fireResponse(Config.APP_NAME, "Voice input is not available. " +
                    "Please install the Vosk model.");
            return;
        }

        if (micEnabled) {
            stt.stopListening();
            micEnabled = false;
            fireResponse(Config.APP_NAME, "Microphone off.");
        } else {
            stt.startListening();
            micEnabled = true;
            fireResponse(Config.APP_NAME, "Listening...");
        }

        for (KnoxEventListener l : listeners) {
            l.onMicStatusChanged(micEnabled);
        }
    }

    public boolean isMicEnabled() {
        return micEnabled;
    }

    // ── Gesture Commands ─────────────────────────────────────────

    private void handleGestureCommand(String command) {
        switch (command) {
            case "pause", "listen" -> toggleMic();
            case "stop" -> {
                fireResponse(Config.APP_NAME, "Action stopped.");
                tts.speak("Action stopped.");
            }
            case "confirm" -> {
                fireResponse(Config.APP_NAME, "Confirmed! ✓");
                tts.speak("Confirmed.");
            }
            case "reject" -> {
                fireResponse(Config.APP_NAME, "Rejected. ✗");
                tts.speak("Rejected.");
            }
            case "screenshot" -> {
                fireResponse(Config.APP_NAME, "Screenshot feature coming soon!");
            }
            default -> LOG.info("Unhandled gesture command: " + command);
        }
    }

    // ── Shutdown ─────────────────────────────────────────────────

    /**
     * Gracefully shuts down all subsystems.
     */
    public void shutdown() {
        LOG.info("Shutting down " + Config.APP_NAME + "...");
        if (stt != null) stt.dispose();
        if (gestureClient != null) gestureClient.stop();
        tts.stop();
        for (KnoxEventListener l : listeners) {
            l.onShutdown();
        }
        LOG.info(Config.APP_NAME + " shut down complete.");
    }

    // ── Listener Management ──────────────────────────────────────

    public void addEventListener(KnoxEventListener listener) {
        listeners.add(listener);
    }

    public void removeEventListener(KnoxEventListener listener) {
        listeners.remove(listener);
    }

    private void fireResponse(String sender, String message) {
        for (KnoxEventListener l : listeners) {
            l.onResponse(sender, message);
        }
    }

    // ── Accessors ────────────────────────────────────────────────

    public CommandProcessor getCommandProcessor() {
        return commandProcessor;
    }

    public SpeechSynthesizer getTts() {
        return tts;
    }

    public boolean isGeminiAvailable() {
        return geminiClient != null;
    }

    public boolean isVoiceAvailable() {
        return stt != null;
    }

    public boolean isGestureEnabled() {
        return gestureEnabled;
    }
}

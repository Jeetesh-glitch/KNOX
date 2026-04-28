package com.knox.core;

/**
 * Centralized configuration constants for KNOX.
 * All tunable parameters and paths are defined here.
 */
public final class Config {

    private Config() {} // Utility class — no instantiation

    // ── Application ──────────────────────────────────────────────
    public static final String APP_NAME    = "KNOX";
    public static final String APP_VERSION = "1.0.0";

    // ── Vosk Speech-to-Text ──────────────────────────────────────
    public static final String VOSK_MODEL_PATH = "models/vosk-model-small-en-us-0.15";
    public static final float  VOSK_SAMPLE_RATE = 16000f;

    // ── Gemini AI ────────────────────────────────────────────────
    public static final String GEMINI_MODEL = "gemini-2.0-flash";
    public static final String GEMINI_SYSTEM_PROMPT =
            "You are KNOX, a helpful and friendly personal AI assistant. " +
            "Keep your responses concise, conversational, and to the point. " +
            "If the user asks you to do something you cannot do, politely say so.";
    public static final int    AI_TIMEOUT_SECONDS = 10;
    public static final int    AI_MAX_HISTORY = 10;

    // ── Gesture Service (Python Flask) ───────────────────────────
    public static final String GESTURE_API_URL = "http://localhost:5000";
    public static final int    GESTURE_POLL_INTERVAL_MS = 500;
    public static final int    GESTURE_DEBOUNCE_MS = 1000;

    // ── TTS ──────────────────────────────────────────────────────
    public static final float  TTS_RATE = 150f; // words per minute (approximate)

    // ── Helper ───────────────────────────────────────────────────

    /**
     * Reads the Gemini API key from the environment variable {@code GOOGLE_API_KEY}.
     *
     * @return the API key, or {@code null} if not set
     */
    public static String getGeminiApiKey() {
        return System.getenv("GOOGLE_API_KEY");
    }
}

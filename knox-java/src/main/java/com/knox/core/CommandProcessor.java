package com.knox.core;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.logging.Logger;

/**
 * Routes user input to the appropriate handler.
 * <p>
 * Processing priority:
 * <ol>
 *   <li>Built-in commands (greet, time, date, exit)</li>
 *   <li>System commands (open apps, web search) — added in Phase 3</li>
 *   <li>AI fallback (Gemini) — added in Phase 4</li>
 * </ol>
 */
public class CommandProcessor {

    private static final Logger LOG = Logger.getLogger(CommandProcessor.class.getName());

    /** Functional interface for the AI fallback handler (set in Phase 4). */
    @FunctionalInterface
    public interface AIHandler {
        String ask(String prompt);
    }

    /** Functional interface for system command handler (set in Phase 3). */
    @FunctionalInterface
    public interface SystemHandler {
        String execute(String command);
    }

    private AIHandler aiHandler;
    private SystemHandler systemHandler;
    private boolean exitRequested = false;

    /**
     * Registers the AI fallback handler.
     */
    public void setAIHandler(AIHandler handler) {
        this.aiHandler = handler;
    }

    /**
     * Registers the system command handler.
     */
    public void setSystemHandler(SystemHandler handler) {
        this.systemHandler = handler;
    }

    /**
     * Returns true if the user has requested to exit.
     */
    public boolean isExitRequested() {
        return exitRequested;
    }

    /**
     * Processes raw user input and returns a response string.
     *
     * @param rawInput the user's command text
     * @return KNOX's response
     */
    public String processCommand(String rawInput) {
        if (rawInput == null || rawInput.isBlank()) {
            return "I didn't catch that. Could you repeat?";
        }

        String input = rawInput.trim().toLowerCase();
        LOG.info("Processing command: " + input);

        // ── 1. Built-in Commands ─────────────────────────────────

        // Greeting
        if (matches(input, "hello", "hi", "hey", "greet", "good morning",
                           "good afternoon", "good evening")) {
            return getGreeting();
        }

        // Time
        if (matches(input, "time", "what time", "current time", "tell me the time",
                           "what's the time", "whats the time")) {
            String time = LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a"));
            return "The current time is " + time + ".";
        }

        // Date
        if (matches(input, "date", "what date", "today's date", "todays date",
                           "what day", "what's the date")) {
            String date = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy"));
            return "Today is " + date + ".";
        }

        // Exit
        if (matches(input, "exit", "quit", "bye", "goodbye", "stop",
                           "shutdown", "shut down", "turn off")) {
            exitRequested = true;
            return "Goodbye! Shutting down KNOX. Have a great day!";
        }

        // About / Help
        if (matches(input, "who are you", "what are you", "your name",
                           "about", "help", "what can you do")) {
            return "I'm " + Config.APP_NAME + " v" + Config.APP_VERSION +
                   ", your AI-powered personal assistant. " +
                   "I can tell you the time, open apps, search the web, " +
                   "answer questions using AI, and respond to hand gestures!";
        }

        // ── 2. System Commands (Phase 3) ─────────────────────────
        if (systemHandler != null) {
            String systemResult = trySystemCommand(input);
            if (systemResult != null) {
                return systemResult;
            }
        }

        // ── 3. AI Fallback (Phase 4) ─────────────────────────────
        if (aiHandler != null) {
            LOG.info("No built-in match — forwarding to AI.");
            return aiHandler.ask(rawInput);
        }

        return "I'm not sure how to handle that yet. " +
               "Try 'help' to see what I can do.";
    }

    // ── System Command Matching ──────────────────────────────────

    private String trySystemCommand(String input) {
        // Open application
        if (input.startsWith("open ")) {
            String appName = input.substring(5).trim();
            return systemHandler.execute("open:" + appName);
        }

        // Web search
        if (input.startsWith("search ") || input.startsWith("search for ") ||
            input.startsWith("google ") || input.startsWith("look up ")) {
            String query = input
                    .replaceFirst("^(search for|search|google|look up)\\s+", "")
                    .trim();
            return systemHandler.execute("search:" + query);
        }

        // Lock screen
        if (matches(input, "lock", "lock screen", "lock computer", "lock pc")) {
            return systemHandler.execute("lock");
        }

        return null; // not a system command
    }

    // ── Helpers ──────────────────────────────────────────────────

    private String getGreeting() {
        int hour = LocalTime.now().getHour();
        String timeOfDay;
        if (hour < 12) {
            timeOfDay = "Good morning";
        } else if (hour < 17) {
            timeOfDay = "Good afternoon";
        } else {
            timeOfDay = "Good evening";
        }
        return timeOfDay + "! I'm " + Config.APP_NAME + ". How can I help you today?";
    }

    /**
     * Returns true if the input contains any of the given keywords.
     */
    private boolean matches(String input, String... keywords) {
        for (String kw : keywords) {
            if (input.contains(kw)) {
                return true;
            }
        }
        return false;
    }
}

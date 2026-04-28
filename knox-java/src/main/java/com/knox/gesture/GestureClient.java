package com.knox.gesture;

import com.knox.core.Config;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.*;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Polls the Python gesture detection Flask API and translates gestures
 * to KNOX commands.
 * <p>
 * Runs on a daemon thread, polling every {@link Config#GESTURE_POLL_INTERVAL_MS}ms.
 * Implements debounce logic — a gesture must be held for
 * {@link Config#GESTURE_DEBOUNCE_MS}ms before it fires a command.
 */
public class GestureClient {

    private static final Logger LOG = Logger.getLogger(GestureClient.class.getName());

    @FunctionalInterface
    public interface GestureCallback {
        void onGesture(String gesture, String mappedCommand);
    }

    private final HttpClient httpClient;
    private Thread pollThread;
    private volatile boolean running = false;
    private GestureCallback callback;

    // Debounce state
    private String lastGesture = "none";
    private long lastGestureTime = 0;
    private boolean gestureFired = false;

    public GestureClient() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();
    }

    /**
     * Sets the callback invoked when a debounced gesture is detected.
     */
    public void setCallback(GestureCallback callback) {
        this.callback = callback;
    }

    /**
     * Starts polling the gesture API in the background.
     */
    public void start() {
        if (running) return;
        running = true;
        pollThread = new Thread(this::pollLoop, "KNOX-Gesture");
        pollThread.setDaemon(true);
        pollThread.start();
        LOG.info("GestureClient started — polling " + Config.GESTURE_API_URL);
    }

    /**
     * Stops polling.
     */
    public void stop() {
        running = false;
        if (pollThread != null) {
            pollThread.interrupt();
        }
        LOG.info("GestureClient stopped.");
    }

    /**
     * Returns whether the gesture client is currently running.
     */
    public boolean isRunning() {
        return running;
    }

    // ── Poll Loop ────────────────────────────────────────────────

    private void pollLoop() {
        while (running && !Thread.currentThread().isInterrupted()) {
            try {
                String gesture = fetchGesture();
                if (gesture != null) {
                    processGesture(gesture);
                }
                Thread.sleep(Config.GESTURE_POLL_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                // Connection refused = Python server not running — silent retry
                try {
                    Thread.sleep(2000); // back off
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    /**
     * Fetches the current gesture from the Flask API.
     */
    private String fetchGesture() throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(Config.GESTURE_API_URL + "/gesture"))
                .timeout(Duration.ofSeconds(2))
                .GET()
                .build();

        HttpResponse<String> response = httpClient.send(request, BodyHandlers.ofString());

        if (response.statusCode() == 200) {
            JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
            return json.has("gesture") ? json.get("gesture").getAsString() : "none";
        }
        return null;
    }

    /**
     * Debounce logic: a gesture must be held consistently for
     * {@link Config#GESTURE_DEBOUNCE_MS} before it triggers a command.
     */
    private void processGesture(String gesture) {
        long now = System.currentTimeMillis();

        if (!gesture.equals(lastGesture)) {
            // Gesture changed — reset debounce
            lastGesture = gesture;
            lastGestureTime = now;
            gestureFired = false;
            return;
        }

        // Same gesture held long enough and not yet fired
        if (!gestureFired && !gesture.equals("none") &&
            (now - lastGestureTime) >= Config.GESTURE_DEBOUNCE_MS) {

            gestureFired = true;
            String command = mapGestureToCommand(gesture);
            LOG.info("Gesture triggered: " + gesture + " → " + command);

            if (callback != null && command != null) {
                callback.onGesture(gesture, command);
            }
        }
    }

    /**
     * Maps gesture names to KNOX commands.
     */
    private String mapGestureToCommand(String gesture) {
        return switch (gesture) {
            case "palm"       -> "pause";       // Pause/resume listening
            case "fist"       -> "stop";        // Stop current action
            case "thumbs_up"  -> "confirm";     // Yes / confirm
            case "thumbs_down"-> "reject";      // No / reject
            case "peace"      -> "screenshot";  // Take screenshot
            case "point"      -> "listen";      // Activate listening
            default           -> null;
        };
    }
}

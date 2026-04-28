package com.knox.system;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Handles system-level operations: launching applications, web searches,
 * and power commands (lock/shutdown/restart).
 * <p>
 * All commands use {@link ProcessBuilder} for safe, non-blocking execution.
 */
public class SystemController {

    private static final Logger LOG = Logger.getLogger(SystemController.class.getName());

    /** Map of friendly app names → executable paths / commands. */
    private final Map<String, String[]> appRegistry = new HashMap<>();

    public SystemController() {
        // ── Register known applications ──────────────────────────
        register("notepad",    "notepad.exe");
        register("calculator", "calc.exe");
        register("explorer",   "explorer.exe");
        register("file explorer", "explorer.exe");
        register("cmd",        "cmd.exe");
        register("command prompt", "cmd.exe");
        register("terminal",   "cmd.exe");
        register("paint",      "mspaint.exe");
        register("snipping tool", "SnippingTool.exe");
        register("task manager", "taskmgr.exe");
        register("settings",   "ms-settings:");

        // Chrome — try common install locations
        register("chrome",
                "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe");
        register("google chrome",
                "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe");

        // Edge
        register("edge",
                "C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe");
        register("microsoft edge",
                "C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe");

        // VS Code
        register("vscode", "code");
        register("visual studio code", "code");
    }

    /**
     * Executes a system command string.
     * <p>
     * Command format:
     * <ul>
     *   <li>{@code open:<app>} — launches an application</li>
     *   <li>{@code search:<query>} — web search</li>
     *   <li>{@code lock} — locks the workstation</li>
     * </ul>
     *
     * @param command the structured command string
     * @return human-readable result message
     */
    public String execute(String command) {
        if (command == null || command.isBlank()) {
            return "No command provided.";
        }

        if (command.startsWith("open:")) {
            return openApplication(command.substring(5).trim());
        }

        if (command.startsWith("search:")) {
            return searchWeb(command.substring(7).trim());
        }

        if (command.equals("lock")) {
            return lockScreen();
        }

        return "Unknown system command: " + command;
    }

    // ── Application Launcher ─────────────────────────────────────

    /**
     * Opens an application by its friendly name.
     */
    public String openApplication(String appName) {
        String key = appName.toLowerCase().trim();
        String[] cmd = appRegistry.get(key);

        if (cmd == null) {
            // Try to open it as a raw command (user might say "open mspaint")
            cmd = new String[]{appName};
        }

        try {
            LOG.info("Opening application: " + String.join(" ", cmd));

            // Handle ms-settings: and other URI-style commands
            if (cmd[0].contains(":") && !cmd[0].contains("\\")) {
                Desktop.getDesktop().browse(URI.create(cmd[0]));
                return "Opening " + appName + ".";
            }

            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            pb.start(); // don't wait for it
            return "Opening " + appName + ".";

        } catch (IOException e) {
            LOG.log(Level.WARNING, "Failed to open: " + appName, e);
            return "Sorry, I couldn't open " + appName + ". It may not be installed.";
        }
    }

    // ── Web Search ───────────────────────────────────────────────

    /**
     * Opens a Google search in the default browser.
     */
    public String searchWeb(String query) {
        try {
            String encoded = URLEncoder.encode(query, StandardCharsets.UTF_8);
            String url = "https://www.google.com/search?q=" + encoded;

            LOG.info("Web search: " + url);
            Desktop.getDesktop().browse(URI.create(url));
            return "Searching the web for: " + query;

        } catch (IOException e) {
            LOG.log(Level.WARNING, "Failed to open browser for search.", e);
            return "Sorry, I couldn't open the browser.";
        }
    }

    // ── Power Commands ───────────────────────────────────────────

    /**
     * Locks the Windows workstation.
     */
    public String lockScreen() {
        try {
            new ProcessBuilder("rundll32.exe", "user32.dll,LockWorkStation").start();
            return "Locking the screen.";
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Failed to lock screen.", e);
            return "Sorry, I couldn't lock the screen.";
        }
    }

    // ── Helpers ──────────────────────────────────────────────────

    private void register(String name, String... command) {
        appRegistry.put(name.toLowerCase(), command);
    }
}

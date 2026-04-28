"""
gesture_server.py
Flask REST API that runs gesture detection on a background thread
and exposes the latest detected gesture via HTTP endpoints.

Endpoints:
  GET  /gesture  → {"gesture": "palm", "confidence": 0.95}
  GET  /status   → {"camera": true, "running": true, "fps": 15.2}
  POST /stop     → graceful shutdown
"""

import threading
import time
import cv2
from flask import Flask, jsonify, request
from gesture_detector import GestureDetector

app = Flask(__name__)

# ── Shared state (thread-safe via lock) ───────────────────────────
lock = threading.Lock()
current_gesture = {"gesture": "none", "confidence": 0.0}
server_status = {"camera": False, "running": False, "fps": 0.0}

# ── Gesture detection background thread ──────────────────────────
detector = GestureDetector()
stop_event = threading.Event()


def detection_loop():
    """Continuously capture frames and detect gestures."""
    global current_gesture, server_status

    cap = cv2.VideoCapture(0)

    if not cap.isOpened():
        print("[ERROR] Could not open camera.")
        with lock:
            server_status["camera"] = False
            server_status["running"] = False
        return

    with lock:
        server_status["camera"] = True
        server_status["running"] = True

    print("[INFO] Camera opened. Gesture detection running...")

    frame_count = 0
    fps_start_time = time.time()

    while not stop_event.is_set():
        ret, frame = cap.read()
        if not ret:
            print("[WARNING] Failed to read frame. Retrying...")
            time.sleep(0.5)
            continue

        # Flip for mirror effect
        frame = cv2.flip(frame, 1)

        # Detect gesture
        result = detector.detect(frame)

        with lock:
            current_gesture = {
                "gesture": result["gesture"],
                "confidence": result["confidence"],
            }

        # FPS calculation
        frame_count += 1
        elapsed = time.time() - fps_start_time
        if elapsed >= 1.0:
            with lock:
                server_status["fps"] = round(frame_count / elapsed, 1)
            frame_count = 0
            fps_start_time = time.time()

        # Optional: show preview window (can be disabled in production)
        # cv2.imshow("KNOX Gesture Detection", result["annotated_frame"])
        # if cv2.waitKey(1) & 0xFF == ord('q'):
        #     break

    # Cleanup
    cap.release()
    cv2.destroyAllWindows()
    detector.release()

    with lock:
        server_status["camera"] = False
        server_status["running"] = False

    print("[INFO] Gesture detection stopped.")


# ── Flask Routes ──────────────────────────────────────────────────

@app.route("/gesture", methods=["GET"])
def get_gesture():
    """Returns the currently detected gesture."""
    with lock:
        return jsonify(current_gesture)


@app.route("/status", methods=["GET"])
def get_status():
    """Returns server health and camera status."""
    with lock:
        return jsonify(server_status)


@app.route("/stop", methods=["POST"])
def stop_server():
    """Gracefully stops the gesture detection and server."""
    stop_event.set()
    # Give the detection loop time to clean up
    threading.Timer(1.0, _shutdown).start()
    return jsonify({"message": "Shutting down..."})


def _shutdown():
    """Force exit after cleanup."""
    import os
    os._exit(0)


# ── Main ──────────────────────────────────────────────────────────

if __name__ == "__main__":
    print("=" * 50)
    print("  KNOX Gesture Detection Server")
    print("  Endpoints:")
    print("    GET  http://localhost:5000/gesture")
    print("    GET  http://localhost:5000/status")
    print("    POST http://localhost:5000/stop")
    print("=" * 50)

    # Start detection in background thread
    detection_thread = threading.Thread(target=detection_loop, daemon=True)
    detection_thread.start()

    # Start Flask (disable reloader to avoid duplicate threads)
    app.run(host="0.0.0.0", port=5000, debug=False, use_reloader=False)

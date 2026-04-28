"""
gesture_detector.py
Gesture classification logic using MediaPipe hand landmarks.

Detects the following gestures from 21 hand landmarks:
  - palm       (all fingers extended)
  - fist       (all fingers curled)
  - thumbs_up  (thumb extended up, others curled)
  - thumbs_down(thumb extended down, others curled)
  - peace      (index + middle extended, others curled)
  - point      (index extended only)
  - none       (no hand detected or unrecognized gesture)
"""

import mediapipe as mp
import cv2
import numpy as np


class GestureDetector:
    """Detects hand gestures from video frames using MediaPipe."""

    def __init__(self, max_hands=1, min_detection_confidence=0.7, min_tracking_confidence=0.5):
        self.mp_hands = mp.solutions.hands
        self.hands = self.mp_hands.Hands(
            static_image_mode=False,
            max_num_hands=max_hands,
            min_detection_confidence=min_detection_confidence,
            min_tracking_confidence=min_tracking_confidence,
        )
        self.mp_draw = mp.solutions.drawing_utils

        # Landmark indices
        # Finger tips: thumb=4, index=8, middle=12, ring=16, pinky=20
        # Finger PIPs: thumb=3, index=6, middle=10, ring=14, pinky=18
        self.TIP_IDS = [4, 8, 12, 16, 20]
        self.PIP_IDS = [3, 6, 10, 14, 18]

    def detect(self, frame):
        """
        Detect gesture from a BGR video frame.

        Args:
            frame: BGR numpy array from OpenCV

        Returns:
            dict with keys:
              - gesture (str): detected gesture name
              - confidence (float): detection confidence
              - landmarks (list | None): 21 (x, y, z) tuples if hand detected
              - annotated_frame: frame with landmarks drawn
        """
        rgb = cv2.cvtColor(frame, cv2.COLOR_BGR2RGB)
        results = self.hands.process(rgb)

        gesture = "none"
        confidence = 0.0
        landmarks = None

        if results.multi_hand_landmarks:
            hand_lms = results.multi_hand_landmarks[0]

            # Draw landmarks on the frame
            self.mp_draw.draw_landmarks(
                frame, hand_lms, self.mp_hands.HAND_CONNECTIONS
            )

            # Extract landmark coordinates
            h, w, _ = frame.shape
            landmarks = []
            for lm in hand_lms.landmark:
                landmarks.append((lm.x, lm.y, lm.z))

            # Classify gesture
            gesture, confidence = self._classify(landmarks)

        return {
            "gesture": gesture,
            "confidence": round(confidence, 2),
            "landmarks": landmarks,
            "annotated_frame": frame,
        }

    def _classify(self, landmarks):
        """
        Classify a gesture from normalized landmark coordinates.

        Returns:
            (gesture_name, confidence)
        """
        fingers_up = self._fingers_extended(landmarks)
        # fingers_up = [thumb, index, middle, ring, pinky]

        thumb_up = fingers_up[0]
        index_up = fingers_up[1]
        middle_up = fingers_up[2]
        ring_up = fingers_up[3]
        pinky_up = fingers_up[4]

        total_up = sum(fingers_up)

        # ── All fingers extended → palm ──────────────────────────
        if total_up == 5:
            return "palm", 0.95

        # ── No fingers extended → fist ───────────────────────────
        if total_up == 0:
            return "fist", 0.90

        # ── Only thumb extended ──────────────────────────────────
        if thumb_up and total_up == 1:
            # Check thumb direction (up vs down)
            thumb_tip_y = landmarks[4][1]
            thumb_base_y = landmarks[2][1]
            wrist_y = landmarks[0][1]

            if thumb_tip_y < thumb_base_y and thumb_tip_y < wrist_y:
                return "thumbs_up", 0.85
            else:
                return "thumbs_down", 0.85

        # ── Index + middle extended (peace sign) ─────────────────
        if index_up and middle_up and not ring_up and not pinky_up:
            return "peace", 0.90

        # ── Only index extended (pointing) ───────────────────────
        if index_up and total_up == 1:
            return "point", 0.85

        # ── Unrecognized ─────────────────────────────────────────
        return "none", 0.0

    def _fingers_extended(self, landmarks):
        """
        Determine which fingers are extended.

        Returns:
            list of 5 booleans: [thumb, index, middle, ring, pinky]
        """
        extended = []

        # Thumb: compare x-coordinate (thumb opens sideways)
        # For right hand: tip.x > ip.x means extended
        # We check both directions and use wrist-to-thumb-base direction
        thumb_tip = landmarks[4]
        thumb_ip = landmarks[3]
        thumb_mcp = landmarks[2]
        wrist = landmarks[0]

        # Determine if right or left hand by comparing x of mcp to wrist
        if thumb_mcp[0] > wrist[0]:
            # Right hand (or left hand facing camera)
            extended.append(thumb_tip[0] > thumb_ip[0])
        else:
            extended.append(thumb_tip[0] < thumb_ip[0])

        # Other fingers: compare y-coordinate (tip above pip = extended)
        # Note: y increases downward in image coordinates
        for tip_id, pip_id in zip(self.TIP_IDS[1:], self.PIP_IDS[1:]):
            extended.append(landmarks[tip_id][1] < landmarks[pip_id][1])

        return extended

    def release(self):
        """Release MediaPipe resources."""
        self.hands.close()

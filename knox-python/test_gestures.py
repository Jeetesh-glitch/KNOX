"""
test_gestures.py
Unit tests for the GestureDetector class.
"""

import pytest
from gesture_detector import GestureDetector


class TestGestureDetector:
    """Tests for gesture classification logic."""

    def setup_method(self):
        self.detector = GestureDetector()

    def teardown_method(self):
        self.detector.release()

    def _make_landmarks(self, finger_states, thumb_direction="up"):
        """
        Create mock landmarks based on desired finger states.

        Args:
            finger_states: list of 5 bools [thumb, index, middle, ring, pinky]
                          True = extended, False = curled
            thumb_direction: 'up' or 'down' (only relevant when thumb is extended)

        Returns:
            list of 21 (x, y, z) tuples
        """
        # Base positions for a right hand facing camera
        landmarks = [(0.0, 0.0, 0.0)] * 21

        # Wrist
        landmarks[0] = (0.5, 0.8, 0.0)

        # Thumb CMC, MCP, IP, TIP (landmarks 1-4)
        landmarks[1] = (0.55, 0.7, 0.0)
        landmarks[2] = (0.6, 0.6, 0.0)  # MCP

        if finger_states[0]:  # Thumb extended
            landmarks[3] = (0.65, 0.5, 0.0)  # IP
            if thumb_direction == "up":
                landmarks[4] = (0.7, 0.3, 0.0)  # TIP - above base
            else:
                landmarks[4] = (0.7, 0.9, 0.0)  # TIP - below wrist
        else:  # Thumb curled
            landmarks[3] = (0.55, 0.55, 0.0)
            landmarks[4] = (0.5, 0.6, 0.0)

        # For each finger: MCP, PIP, DIP, TIP
        # Index: 5-8, Middle: 9-12, Ring: 13-16, Pinky: 17-20
        finger_bases = [
            (5, 0.45),   # Index
            (9, 0.40),   # Middle
            (13, 0.45),  # Ring
            (17, 0.50),  # Pinky
        ]

        for i, (base_idx, base_x) in enumerate(finger_bases):
            finger_extended = finger_states[i + 1]
            mcp_y = 0.6
            landmarks[base_idx] = (base_x, mcp_y, 0.0)       # MCP

            if finger_extended:
                landmarks[base_idx + 1] = (base_x, 0.45, 0.0)  # PIP
                landmarks[base_idx + 2] = (base_x, 0.3, 0.0)   # DIP
                landmarks[base_idx + 3] = (base_x, 0.2, 0.0)   # TIP (above PIP)
            else:
                landmarks[base_idx + 1] = (base_x, 0.55, 0.0)  # PIP
                landmarks[base_idx + 2] = (base_x, 0.6, 0.0)   # DIP
                landmarks[base_idx + 3] = (base_x, 0.65, 0.0)  # TIP (below PIP)

        return landmarks

    def test_palm_all_fingers_extended(self):
        lm = self._make_landmarks([True, True, True, True, True])
        gesture, confidence = self.detector._classify(lm)
        assert gesture == "palm"
        assert confidence > 0.8

    def test_fist_no_fingers_extended(self):
        lm = self._make_landmarks([False, False, False, False, False])
        gesture, confidence = self.detector._classify(lm)
        assert gesture == "fist"
        assert confidence > 0.8

    def test_thumbs_up(self):
        lm = self._make_landmarks([True, False, False, False, False], thumb_direction="up")
        gesture, confidence = self.detector._classify(lm)
        assert gesture == "thumbs_up"
        assert confidence > 0.7

    def test_thumbs_down(self):
        lm = self._make_landmarks([True, False, False, False, False], thumb_direction="down")
        gesture, confidence = self.detector._classify(lm)
        assert gesture == "thumbs_down"
        assert confidence > 0.7

    def test_peace_sign(self):
        lm = self._make_landmarks([False, True, True, False, False])
        gesture, confidence = self.detector._classify(lm)
        assert gesture == "peace"
        assert confidence > 0.8

    def test_point(self):
        lm = self._make_landmarks([False, True, False, False, False])
        gesture, confidence = self.detector._classify(lm)
        assert gesture == "point"
        assert confidence > 0.7

    def test_unrecognized_gesture(self):
        # Ring + pinky extended, others curled — not a recognized gesture
        lm = self._make_landmarks([False, False, False, True, True])
        gesture, _ = self.detector._classify(lm)
        assert gesture == "none"

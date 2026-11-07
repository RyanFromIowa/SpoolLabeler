import importlib.util
from pathlib import Path
import unittest

import numpy as np

spec = importlib.util.spec_from_file_location("inspect_raw_capture", Path(__file__).with_name("inspect-raw-capture.py"))
raw_tool = importlib.util.module_from_spec(spec)
spec.loader.exec_module(raw_tool)


class RawCaptureTest(unittest.TestCase):
    def test_bayer_patterns_and_both_green_black_levels(self):
        for pattern in ([[0, 1], [3, 2]], [[1, 0], [2, 3]], [[1, 2], [0, 3]], [[2, 1], [3, 0]]):
            with self.subTest(pattern=pattern):
                colors = np.tile(pattern, (2, 2))
                black = np.array([10, 20, 30, 40])
                white = black + 100
                mosaic = black[colors] + np.array([25, 50, 75, 50])[colors]
                rgb, floor, saturation = raw_tool.sensor_rgb(mosaic, colors, black, white, "RGBG")
                np.testing.assert_allclose(rgb, np.broadcast_to([0.25, 0.5, 0.75], (2, 2, 3)))
                self.assertEqual(0, floor.sum())
                self.assertEqual(0, saturation.sum())

    def test_channel_floor_and_saturation_are_not_hidden(self):
        rgb, floor, saturation = raw_tool.sensor_rgb(
            np.array([[0, 10], [110, 120]]), np.array([[0, 1], [3, 2]]),
            [10] * 4, [110] * 4, "RGBG",
        )
        np.testing.assert_allclose(rgb[0, 0], [-0.1, 0.5, 1.1])
        np.testing.assert_allclose(floor[0, 0], [1, 0.5, 0])
        np.testing.assert_allclose(saturation[0, 0], [0, 0.5, 1])

    def test_non_bayer_and_invalid_levels_rejected(self):
        for colors, white in [(np.zeros((2, 2), dtype=int), [100] * 4), (np.array([[0, 1], [3, 2]]), [0] * 4)]:
            with self.assertRaises(ValueError):
                raw_tool.sensor_rgb(np.zeros((2, 2)), colors, [0] * 4, white, "RGBG")

    def test_shading_preserves_original_sensor_clipping_diagnostics(self):
        rgb, floor, saturation = raw_tool.sensor_rgb(
            np.full((2, 2), 80), np.array([[0, 1], [3, 2]]),
            [0.5] * 4, [100.5] * 4, "RGBG", np.full((2, 2), 2.0),
        )
        np.testing.assert_allclose(rgb, 1.59)
        self.assertEqual(0, floor.sum())
        self.assertEqual(0, saturation.sum())


if __name__ == "__main__":
    unittest.main()

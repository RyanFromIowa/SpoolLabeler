import importlib.util
from pathlib import Path
import unittest

import numpy as np

spec = importlib.util.spec_from_file_location("compare_raw_card", Path(__file__).with_name("compare-raw-card.py"))
comparison = importlib.util.module_from_spec(spec)
spec.loader.exec_module(comparison)


class RawCardComparisonTest(unittest.TestCase):
    def test_color_math_matches_android_reference_values(self):
        lab = comparison.linear_to_lab(np.array([[1, 0, 0], [1, 1, 1], [0, 0, 0]]))
        np.testing.assert_allclose(lab[0], [53.2408, 80.0925, 67.2032], atol=0.0001)
        np.testing.assert_allclose(lab[1], [100, 0, 0], atol=0.0001)
        np.testing.assert_allclose(lab[2], [0, 0, 0], atol=0.0001)

    def test_linear_lab_round_trip_including_dark_and_out_of_gamut(self):
        colors = np.array([[0.001, 0.002, 0.003], [0.8, 0.2, 0.4], [-0.01, 0.5, 0.8]])
        np.testing.assert_allclose(comparison.lab_to_linear(comparison.linear_to_lab(colors)), colors, atol=1e-6)

    def test_held_out_prediction_recovers_known_sensor_transform(self):
        _, references = comparison.read_references()
        targets = comparison.lab_to_linear(references)
        transform = np.array([[0.8, 0.1, 0.2], [0.1, 0.7, 0.1], [0.2, 0.1, 0.9]])
        sources = targets @ transform
        self.assertLess(comparison.held_out(sources, references).max(), 0.001)
        np.testing.assert_allclose(comparison.held_out(sources * [0.1, 7, 2], references), comparison.held_out(sources, references), atol=1e-8)

    def test_ridge_matches_android_identity_prior(self):
        sources = np.array([[0.1, 0.2, 0.3], [0.8, 0.1, 0.2], [0.4, 0.7, 0.3], [0.1, 0.4, 0.9]])
        np.testing.assert_allclose(comparison.fit_matrix(sources, sources, 0.003), np.eye(3), atol=1e-12)

    def test_degenerate_sensor_channels_rejected(self):
        with self.assertRaises(ValueError):
            comparison.fit_matrix(np.ones((18, 3)), np.ones((18, 3)))

    def test_reference_order_and_patch_geometry(self):
        names, values = comparison.read_references()
        self.assertEqual((18, 3), values.shape)
        self.assertEqual("Yellow", names[7])
        self.assertEqual("Cyan", names[9])
        reference_rgb = comparison.lab_to_linear(values)
        self.assertLess(reference_rgb[9, 0], 0)
        self.assertGreater(reference_rgb[7, 0], 1)
        transform = comparison.projection([[0.1, 0.2], [0.9, 0.2], [0.9, 0.8], [0.1, 0.8]])
        np.testing.assert_array_equal(comparison.coordinates(transform, np.array([[0, 0], [1, 1]]), 101, 101), [[10, 20], [90, 80]])


if __name__ == "__main__":
    unittest.main()

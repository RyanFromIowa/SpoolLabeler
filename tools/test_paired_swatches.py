import importlib.util
from pathlib import Path
import unittest

import numpy as np

spec = importlib.util.spec_from_file_location("paired", Path(__file__).with_name("compare-paired-swatches.py"))
paired = importlib.util.module_from_spec(spec)
spec.loader.exec_module(paired)


class PairedSwatchesTest(unittest.TestCase):
    def setUp(self):
        self.image = np.random.default_rng(42).uniform(.1, .9, (200, 200, 3))
        self.corners = [[0, 0], [1, 0], [1, 1], [0, 1]]
        self.entry = {"position": "left", "id": "test", "material": "test", "catalog_name": "test", "hex": "#AE96D4", "roi": [.2, .2, .4, .4], "raw_roi": [.6, .6, .8, .8]}

    def test_linear_baseline_matches_existing_diagnostic(self):
        result = paired.evaluate(self.image, self.corners, [self.entry], ridge=.003)
        baseline = paired.swatches.measure(self.image, self.corners, [self.entry])
        np.testing.assert_allclose(result["card_loo_mean"], baseline["card_all_18_loo_mean"])
        np.testing.assert_allclose(result["swatches"][0]["corrected_lab"], baseline["swatches"][0]["corrected_lab"])

    def test_root_preserves_black_exposure_scaling_and_identity_prior(self):
        colors = self.image[0, :30]
        np.testing.assert_allclose(paired.features(colors * 2, "root"), paired.features(colors, "root") * 2)
        np.testing.assert_equal(paired.features(np.zeros((1, 3)), "root"), np.zeros((1, 6)))
        coefficients = paired.fit_model(colors, colors, "root", .03)
        np.testing.assert_allclose(coefficients, np.eye(6, 3), atol=1e-12)

    def test_catalog_targets_do_not_affect_any_fitted_prediction(self):
        changed = dict(self.entry, hex="#00FF00", catalog_name="different")
        for sensor, expansion, ridge in [(False, "linear", .003), (False, "root", .03), (True, "linear", 0)]:
            with self.subTest(sensor=sensor, expansion=expansion):
                first = paired.evaluate(self.image, self.corners, [self.entry], sensor, expansion, ridge)
                second = paired.evaluate(self.image, self.corners, [changed], sensor, expansion, ridge)
                np.testing.assert_equal(first["card_errors"], second["card_errors"])
                np.testing.assert_equal(first["swatches"][0]["corrected_lab"], second["swatches"][0]["corrected_lab"])
                self.assertNotEqual(first["swatches"][0]["nominal_catalog_lab"], second["swatches"][0]["nominal_catalog_lab"])

    def test_sensor_uses_its_own_roi_without_srgb_linearization(self):
        first = paired.evaluate(self.image, self.corners, [self.entry], sensor=True)
        changed = dict(self.entry, roi=[.01, .01, .1, .1])
        second = paired.evaluate(self.image, self.corners, [changed], sensor=True)
        np.testing.assert_equal(first, second)
        self.assertNotIn("uncorrected_lab", first["swatches"][0])
        observed, _ = paired.swatches.sample_region(self.image, self.entry["raw_roi"])
        readings = paired.card.patch_samples(self.image, self.corners, np.zeros_like(self.image), np.zeros_like(self.image))
        sources = np.array([reading["rgb"] for reading in readings])
        _, references = paired.card.read_references()
        coefficients = paired.card.fit_matrix(sources, paired.card.lab_to_linear(references))
        expected = paired.card.linear_to_lab((observed @ coefficients)[None])[0]
        np.testing.assert_allclose(first["swatches"][0]["corrected_lab"], expected)

    def test_invalid_inputs_and_unshaded_or_mismatched_metadata_rejected(self):
        for image in (np.ones((20, 20)), np.ones((20, 20, 4)), np.full((20, 20, 3), np.nan)):
            with self.assertRaises(ValueError):
                paired.evaluate(image, self.corners, [self.entry])
        with self.assertRaises(ValueError):
            paired.features(np.ones((2, 3)), "unknown")
        for source, method in [("other.dng", "dng-black-gainmap-bayer-cell-rgb-v1"), ("capture.dng", "black-normalized-bayer-cell-rgb-v1")]:
            with self.assertRaises(ValueError):
                paired.read_pair({"jpeg": "capture.jpg"}, {"source": source, "method": method})


if __name__ == "__main__":
    unittest.main()


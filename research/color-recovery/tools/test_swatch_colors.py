import importlib.util
import json
from pathlib import Path
import unittest

import numpy as np

spec = importlib.util.spec_from_file_location("swatches", Path(__file__).with_name("check-swatch-colors.py"))
swatches = importlib.util.module_from_spec(spec)
spec.loader.exec_module(swatches)


class SwatchColorsTest(unittest.TestCase):
    def test_region_sampling_and_invalid_bounds(self):
        image = np.broadcast_to([0.2, 0.3, 0.4], (100, 100, 3))
        rgb, diagnostics = swatches.sample_region(image, [0.2, 0.2, 0.8, 0.8])
        np.testing.assert_allclose(rgb, [0.2, 0.3, 0.4])
        self.assertEqual(1681, diagnostics["sampled_pixels"])
        for bounds in ([0.5, 0, 0.2, 1], [-0.1, 0, 0.2, 1], [0, 0, 2, 1], [0, np.nan, 1, 1]):
            with self.assertRaises(ValueError):
                swatches.sample_region(image, bounds)

    def test_catalog_and_expected_names_cannot_affect_measurement(self):
        generator = np.random.default_rng(42)
        image = generator.uniform(0.1, 0.9, (200, 200, 3))
        fixture = {"id": "example", "hex": "#FF0000", "roi": [0.2, 0.2, 0.4, 0.4], "expected_basic_names": ["red"]}
        corners = [[0, 0], [1, 0], [1, 1], [0, 1]]
        first = swatches.measure(image, corners, [fixture])["swatches"][0]
        second = swatches.measure(image, corners, [dict(fixture, hex="#0000FF", expected_basic_names=["blue"])])["swatches"][0]
        np.testing.assert_equal(first["corrected_lab"], second["corrected_lab"])
        self.assertNotEqual(first["nominal_catalog_lab"], second["nominal_catalog_lab"])

    def test_fixture_vocabulary_and_normalized_rois(self):
        for filename in ("bambu-swatches.json", "bambu-paired-swatches.json"):
            with self.subTest(filename=filename):
                manifest = json.loads((Path(__file__).parent / "fixtures" / filename).read_text())
                for image in manifest["images"]:
                    self.assertEqual(4, len(image["card_corners"]))
                    for fixture in image["swatches"]:
                        self.assertTrue(set(fixture["expected_basic_names"]) <= {"pink", "light pink", "purple", "gray", "dark gray", "blue", "sky blue", "yellow"})
                        swatches.sample_region(np.ones((100, 100, 3)), fixture["roi"])


if __name__ == "__main__":
    unittest.main()

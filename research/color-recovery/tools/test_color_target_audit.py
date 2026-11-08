import importlib.util
from pathlib import Path
import tempfile
import unittest

import numpy as np

spec = importlib.util.spec_from_file_location("audit", Path(__file__).with_name("audit-color-targets.py"))
audit = importlib.util.module_from_spec(spec)
spec.loader.exec_module(audit)


class ColorTargetAuditTest(unittest.TestCase):
    def test_consistency_selection_matches_minimum_coverage_rules(self):
        indices = np.arange(18)
        errors = np.full(18, 5.0)
        errors[[7, 9]] = 40
        np.testing.assert_equal(audit.consistency_selection(indices, errors), np.delete(indices, [7, 9]))
        errors[[6, 8, 10, 11]] = 40
        np.testing.assert_equal(audit.consistency_selection(indices, errors), indices)
        for values in (np.full(18, np.nan), np.full(18, -1), np.ones(17)):
            with self.assertRaises(ValueError):
                audit.consistency_selection(indices, values)

    def test_candidate_fits_preserve_identity_and_zero_without_learning_swatches(self):
        _, references = audit.card.read_references()
        sources = audit.card.lab_to_linear(references)
        predictors, _ = audit.fit_candidates(sources, references, np.ones(18, dtype=bool))
        for name, predictor in predictors.items():
            if name in ("root_prior", "neutral_power"):
                continue
            with self.subTest(name=name):
                np.testing.assert_allclose(predictor(sources), sources, atol=1e-9)
                np.testing.assert_allclose(predictor(np.zeros((1, 3))), np.zeros((1, 3)), atol=1e-9)

    def test_neutral_gain_and_power_recover_known_neutral_response(self):
        _, references = audit.card.read_references()
        targets = audit.card.lab_to_linear(references)
        gains = np.array([.8, 1.1, .6])
        predictors, _ = audit.fit_candidates(targets / gains, references, np.ones(18, dtype=bool))
        np.testing.assert_allclose(predictors["neutral_diagonal"](targets[:6] / gains), targets[:6], atol=1e-10)
        exponent = np.array([1.2, 1.1, .8])
        sources = np.maximum(targets, 1e-8) ** (1 / exponent)
        predictors, _ = audit.fit_candidates(sources, references, np.ones(18, dtype=bool))
        np.testing.assert_allclose(predictors["neutral_power"](sources[:6]), targets[:6], atol=1e-10)

    def test_group_holdout_excludes_every_observation_of_product(self):
        sources = np.random.default_rng(42).uniform(.1, .9, (8, 3))
        targets = sources.copy()
        groups = ["same", "same", "other_1", "other_2", "other_3", "other_4", "other_5", "other_6"]
        first = audit.grouped_target_predictions(sources, targets, groups)
        changed = targets.copy()
        changed[:2] = [1, 0, 0]
        second = audit.grouped_target_predictions(sources, changed, groups)
        np.testing.assert_equal(first[:2], second[:2])
        self.assertFalse(np.allclose(first[2:], second[2:]))

    def test_joint_clipping_does_not_reject_saturated_single_channel(self):
        image = np.broadcast_to([1.0, .2, 0], (200, 200, 3)).copy()
        readings = audit.patch_data(image, [[0, 0], [1, 0], [1, 1], [0, 1]])
        self.assertEqual(0, max(reading["clipped_fraction"] for reading in readings))
        readings = audit.patch_data(np.ones_like(image), [[0, 0], [1, 0], [1, 1], [0, 1]])
        self.assertEqual(1, min(reading["clipped_fraction"] for reading in readings))

    def test_argb_export_is_big_endian_with_exact_channel_order(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "sample.argb"
            audit.export_argb(path, np.array([[[1, 0, .5]]]))
            self.assertEqual(bytes.fromhex("0000000100000001ffff0080"), path.read_bytes())


if __name__ == "__main__":
    unittest.main()


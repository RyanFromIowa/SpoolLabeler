import unittest

import numpy as np

from color_recovery_models import ShadingCorrection, SmoothCorrection, lab_to_xyz, select_smoothing, xyz_to_lab


class ReferenceRecoveryTest(unittest.TestCase):
    def setUp(self):
        self.sources = np.random.default_rng(93).uniform(.05, .9, (18, 3))

    def test_lab_round_trip_preserves_unclipped_values(self):
        values = np.array([[110, -30, 80], [-5, 40, -70], [50, 0, 0]])
        np.testing.assert_allclose(xyz_to_lab(lab_to_xyz(values)), values, atol=1e-10)

    def test_spline_reproduces_affine_mapping_and_unclipped_targets(self):
        matrix = np.array([[1.3, .1, -.2], [.2, .8, .1], [-.1, .2, 1.2]])
        targets = self.sources @ matrix + [.2, -.1, .3]
        for smoothing in (0, .001, 1):
            correction = SmoothCorrection(self.sources, targets, smoothing)
            queries = np.array([[0, 0, 0], [.4, .5, .6], [1.2, -.1, .7]])
            np.testing.assert_allclose(correction(queries), queries @ matrix + [.2, -.1, .3], atol=1e-11)

    def test_unsmoothed_spline_interpolates_nonlinear_targets(self):
        targets = self.sources ** 1.6
        np.testing.assert_allclose(SmoothCorrection(self.sources, targets, 0)(self.sources), targets, atol=1e-11)

    def test_card_only_selection_is_deterministic(self):
        first = select_smoothing(self.sources, self.sources ** 1.4)
        second = select_smoothing(self.sources, self.sources ** 1.4)
        self.assertEqual(first.diagnostics, second.diagnostics)
        self.assertEqual(4, len(first.diagnostics['candidates']))

    def test_shading_recovers_chromaticity_despite_scalar_intensity(self):
        matrix = np.array([[.8, .1, .05], [.1, .9, .1], [.05, .05, 1.1]])
        factors = np.linspace(.6, 1.7, len(self.sources))
        targets = (self.sources @ matrix) * factors[:, None]
        correction = ShadingCorrection(self.sources, targets, max_iterations=5000)
        actual = correction(self.sources)
        np.testing.assert_allclose(actual / actual.sum(axis=1, keepdims=True), targets / targets.sum(axis=1, keepdims=True), atol=2e-7)
        self.assertAlmostEqual(targets[0, 1], actual[0, 1], places=12)
        self.assertTrue(correction.diagnostics['converged'])

    def test_invalid_references_fail_explicitly(self):
        for correction in (lambda values: SmoothCorrection(values, values, .01), lambda values: ShadingCorrection(values, values)):
            with self.assertRaises(ValueError):
                correction(np.ones((18, 3)))
            with self.assertRaises(ValueError):
                correction(np.full((18, 3), np.nan))


if __name__ == '__main__':
    unittest.main()

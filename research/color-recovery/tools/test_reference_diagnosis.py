import importlib.util
from pathlib import Path
import unittest

import numpy as np

from color_recovery_models import lab_to_xyz


specification = importlib.util.spec_from_file_location("diagnosis", Path(__file__).with_name("diagnose-reference-recovery.py"))
diagnosis = importlib.util.module_from_spec(specification)
specification.loader.exec_module(diagnosis)


class ReferenceDiagnosisTest(unittest.TestCase):
    def test_lab_selection_reproduces_affine_targets(self):
        sources = np.random.default_rng(72).uniform(.1, .8, (18, 3))
        targets = sources @ np.diag([60, 40, 30]) + [20, -20, -15]
        model = diagnosis.select_lab_smoothing(sources, targets)
        np.testing.assert_allclose(model(sources), targets, atol=1e-10)

    def test_chromatic_error_removes_only_scalar_intensity(self):
        targets = lab_to_xyz(np.array([[50, 20, -30], [70, -10, 20]]))
        errors = diagnosis.chromatic_errors(targets * [[.4], [2]], targets)
        np.testing.assert_allclose(errors, [0, 0], atol=1e-10)
        invalid = targets.copy()
        invalid[0, 1] = 0
        self.assertIsNone(diagnosis.chromatic_errors(invalid, targets)[0])

    def test_outer_holdout_never_enters_parameter_selection(self):
        sources = np.random.default_rng(19).uniform(.1, .8, (7, 3))
        targets = sources @ np.array([[.4, .2, .1], [.3, .7, .1], [.2, .1, .9]])
        original = diagnosis.select_smoothing
        observed_lengths = []

        def record_selection(training_sources, training_targets):
            observed_lengths.append(len(training_sources))
            return original(training_sources, training_targets)

        diagnosis.select_smoothing = record_selection
        try:
            diagnosis.held_out_card(sources, targets, "raw")
        finally:
            diagnosis.select_smoothing = original
        self.assertEqual([6] * 7, observed_lengths)


if __name__ == "__main__":
    unittest.main()

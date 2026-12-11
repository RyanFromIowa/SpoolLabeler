import unittest

import numpy as np

import rescore_gray_only as rescore
from color_recovery_models import lab_to_xyz


def from_hex(value):
    return rescore.linearize(np.array([int(value[index:index + 2], 16) for index in (1, 3, 5)]) / 255)


class GrayRescoreTest(unittest.TestCase):
    def setUp(self):
        self.targets = lab_to_xyz(rescore.CARD_LAB) @ rescore.XYZ_TO_RGB.T

    def test_catalog_colours_receive_their_own_plain_names(self):
        expected = {"#5E43B7": "purple", "#0A2989": "blue", "#0086D6": "blue", "#56B7E6": "sky blue", "#00B1B7": "teal",
                    "#00AE42": "green", "#C0DF16": "lime", "#789D4A": "olive", "#F4EE2A": "yellow", "#FF6A13": "orange",
                    "#9D432C": "brown", "#C12E1F": "red", "#F55A74": "pink", "#EC008C": "magenta", "#8E9089": "gray",
                    "#FFFFFF": "white", "#000000": "black"}
        for value, name in expected.items():
            self.assertEqual(rescore.describe(from_hex(value))["name"], name, value)

    def test_pure_blue_and_catalog_purple_are_separated_in_hue(self):
        blue, purple = rescore.oklch(from_hex("#0000FF"))[2], rescore.oklch(from_hex("#5E43B7"))[2]
        self.assertAlmostEqual(blue, 264.05, places=1)
        self.assertGreater(purple - blue, 20)

    def test_boundary_colours_are_flagged_as_near_their_neighbour(self):
        lavender_blue = rescore.describe(from_hex("#6667AB"))
        self.assertEqual(lavender_blue["name"], "purple")
        self.assertIn("blue", lavender_blue["near"])

    def test_gray_gain_removes_a_per_channel_tint(self):
        tint = np.array([0.5, 0.7, 0.9])
        correction, gains = rescore.gray_gain(self.targets * tint, self.targets)
        np.testing.assert_allclose(gains, 1 / tint)
        np.testing.assert_allclose(correction(self.targets[9] * tint), self.targets[9])

    def test_gray_curve_passes_through_every_neutral_and_holds_end_gains(self):
        sources = self.targets.copy()
        sources[rescore.NEUTRAL] = self.targets[rescore.NEUTRAL] ** 1.3 * 0.8
        curve = rescore.gray_curve(sources, self.targets)
        np.testing.assert_allclose(curve(sources[rescore.NEUTRAL]), self.targets[rescore.NEUTRAL], rtol=1e-9)
        white_gain = self.targets[0] / sources[0]
        np.testing.assert_allclose(curve(sources[0] * 1.5), sources[0] * 1.5 * white_gain)
        self.assertTrue(np.all(curve(np.array([0.0, 0.0, 0.0])) == 0))

    def test_gray_curve_is_refused_when_neutrals_are_out_of_order(self):
        sources = self.targets.copy()
        sources[[1, 2]] = sources[[2, 1]]
        self.assertIsNone(rescore.gray_curve(sources, self.targets))

    def test_per_channel_corrections_commute_with_channel_medians(self):
        pixels = np.random.default_rng(7).uniform(0.02, 0.9, (501, 3))
        sources = self.targets * np.array([0.6, 0.65, 0.7])
        for correction in (rescore.gray_gain(sources, self.targets)[0], rescore.gray_curve(sources, self.targets)):
            np.testing.assert_allclose(np.median(correction(pixels), axis=0), correction(np.median(pixels, axis=0)))

    def test_agreement_distinguishes_same_borderline_and_different(self):
        purple, near_blue, blue = ({"name": "purple", "near": []}, {"name": "purple", "near": ["blue"]}, {"name": "blue", "near": []})
        self.assertEqual(rescore.agreement(purple, purple), "same")
        self.assertEqual(rescore.agreement(blue, near_blue), "borderline")
        self.assertEqual(rescore.agreement(blue, purple), "different")


if __name__ == "__main__":
    unittest.main()

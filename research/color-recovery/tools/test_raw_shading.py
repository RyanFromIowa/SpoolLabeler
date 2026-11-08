import struct
import unittest
from unittest.mock import patch

import numpy as np

from dng_shading import gain_maps, interpolate_gains, shading_inputs


def opcode(values, area=(0, 0, 4, 4), pitch=(1, 1), origin=(0.25, 0.25), spacing=(0.5, 0.5)):
    rows, columns = values.shape
    payload = struct.pack(">10I4dI", *area, 0, 1, *pitch, rows, columns, *spacing, *origin, 1) + np.asarray(values, dtype=">f4").tobytes()
    return struct.pack(">5I", 1, 9, 0x01030000, 1, len(payload)) + payload


class RawShadingTest(unittest.TestCase):
    def test_bilinear_half_pixel_and_edge_replication(self):
        maps = gain_maps(opcode(np.array([[1, 3], [5, 7]])))
        result = interpolate_gains((4, 4), maps)
        np.testing.assert_allclose(result, [[1, 1.5, 2.5, 3], [2, 2.5, 3.5, 4], [4, 4.5, 5.5, 6], [5, 5.5, 6.5, 7]])

    def test_cfa_pitch_and_sequential_multiplication(self):
        first = gain_maps(opcode(np.array([[2]]), area=(1, 0, 4, 4), pitch=(2, 2)))
        second = gain_maps(opcode(np.array([[3]]), area=(1, 0, 4, 4), pitch=(2, 2)))
        result = interpolate_gains((4, 4), first + second)
        expected = np.ones((4, 4)); expected[1::2, ::2] = 6
        np.testing.assert_equal(result, expected)

    def test_malformed_or_unsupported_data_is_not_skipped(self):
        valid = opcode(np.array([[2]]))
        invalid_identifier = bytearray(valid); struct.pack_into(">I", invalid_identifier, 4, 10)
        invalid_pitch = bytearray(valid); struct.pack_into(">I", invalid_pitch, 20 + 24, 0)
        for payload in (b"", valid[:-1], valid + b"x", invalid_identifier, invalid_pitch, opcode(np.array([[np.nan]])), opcode(np.array([[-1]]))):
            with self.subTest(payload=payload[:24]), self.assertRaises(ValueError):
                gain_maps(payload)

    def test_out_of_image_area_rejected(self):
        with self.assertRaises(ValueError):
            interpolate_gains((2, 2), gain_maps(opcode(np.array([[2]]))))

    def test_fractional_black_tile_follows_cfa_not_rgb_order(self):
        tags = {256: 2, 257: 2, 50829: (0, 0, 2, 2), 262: 32803, 50713: (2, 2), 50714: (10.1, 20.2, 30.3, 40.4)}
        with patch("dng_shading.read_directory", return_value=tags):
            black, gains, metadata = shading_inputs(None, (2, 2), np.array([[3, 2], [0, 1]]))
        np.testing.assert_allclose(black, [30.3, 40.4, 20.2, 10.1])
        np.testing.assert_equal(gains, 1)
        self.assertEqual(0, metadata["gain_map_count"])

    def test_unsupported_processing_is_rejected(self):
        tags = {256: 2, 257: 2, 50829: (0, 0, 2, 2), 262: 32803, 50713: (2, 2), 50714: (10, 20, 30, 40)}
        for extra in ({50829: (1, 0, 2, 2)}, {50715: (0,)}, {51008: b""}):
            with patch("dng_shading.read_directory", return_value={**tags, **extra}), self.assertRaises(ValueError):
                shading_inputs(None, (2, 2), np.array([[0, 1], [3, 2]]))


if __name__ == "__main__":
    unittest.main()

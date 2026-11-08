import importlib.util
import json
from pathlib import Path
import tempfile
import unittest

import numpy as np

spec = importlib.util.spec_from_file_location('families', Path(__file__).with_name('compare-color-families.py'))
families = importlib.util.module_from_spec(spec)
spec.loader.exec_module(families)


class ColorFamiliesTest(unittest.TestCase):
    def test_pixel_selection_exactly_matches_existing_sampler(self):
        image = np.random.default_rng(42).uniform(0, 1, (300, 220, 3))
        bounds = [.2, .3, .7, .8]
        expected, stats = families.audit.swatches.sample_region(image, bounds)
        pixels = families.region_pixels(image, bounds)
        np.testing.assert_array_equal(expected, np.median(pixels, axis=0))
        self.assertEqual(stats['retained_pixels'], len(pixels))

    def test_bad_roi_is_rejected(self):
        for bounds in [[0, 0, 2, 1], [.5, .5, .2, .8], [0, float('nan'), 1, 1]]:
            with self.assertRaises(ValueError):
                families.region_pixels(np.ones((10, 10, 3)), bounds)

    def test_published_rgb_index_order_and_extremes(self):
        table = np.zeros((32768, 11))
        table[31, 8] = 1
        table[32 * 31, 4] = 1
        table[1024 * 31, 1] = 1
        table[32767, 9] = 1
        for rgb, name in [([1, 0, 0], 'red'), ([0, 1, 0], 'green'), ([0, 0, 1], 'blue'), ([1, 1, 1], 'white')]:
            self.assertEqual(name, families.color_names(np.asarray([rgb]), table)['family'])

    def test_evidence_is_pooled_not_median_color(self):
        table = np.zeros((32768, 11))
        table[31, 8] = 1
        table[1024 * 31, 1] = 1
        result = families.color_names(np.asarray([[1, 0, 0], [0, 0, 1], [1, 0, 0]]), table)
        self.assertEqual('red', result['family'])
        self.assertAlmostEqual(2 / 3, result['evidence']['red'])
        self.assertAlmostEqual(1 / 3, result['evidence']['blue'])

    def test_survey_sparse_counts_and_gray_spelling(self):
        terms = ['grey' if name == 'gray' else name for name in families.FAMILIES] + ['lavender']
        counts = [3 * 12 + 3, 2, 3 * 12 + 11, 8]
        colors = np.arange(33).tolist()
        data = {'terms': terms, 'color': colors, 'T': counts}
        data['color'] = [50, 0, 0] * 3 + [40, 0, 0] + [60, 0, 0] * 7
        for index in range(11):
            if index != 3:
                data['T'].extend([index * 12 + 3, 1])
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / 'model.json'
            path.write_text(json.dumps(data))
            colors, basic, native, loaded_terms = families.load_c3(path)
        self.assertEqual(1, basic[3, families.FAMILIES.index('gray')])
        self.assertAlmostEqual(.8, native[3, 11])
        self.assertEqual(terms, loaded_terms)

    def test_nearest_lab_cell_uses_all_three_channels(self):
        queries = np.array([[1, 2, 3], [10, -1, 7]])
        references = np.array([[10, -1, 7], [1, 2, 3], [1, 2, 9]])
        np.testing.assert_array_equal([1, 0], families.nearest_indices(queries, references))

    def test_station_knn_normalizes_and_discloses_missing_families(self):
        colors = np.array([[.5, .1, .8], [.1, .1, .8], [.1, .8, .1]])
        result = families.station_names(colors[:1], families.to_lab(colors), ['purple', 'blue', 'green'])
        self.assertEqual('purple', result['family'])
        self.assertIn('brown', result['unsupported_families'])
        self.assertAlmostEqual(1, sum(result['evidence'].values()))

    def test_invalid_evidence_rejected_and_hex_rounding_preserved(self):
        for scores in [np.zeros(11), np.full(11, np.nan), np.full(11, -1), np.zeros(10)]:
            with self.assertRaises(ValueError):
                families.summarize(scores)
        self.assertEqual('#8000FF', families.encoded_hex([.5, 0, 1]))

    def test_baseline_requires_exact_frozen_request_and_completed_model(self):
        config = {'model': 'frozen-model', 'temperature': 0, 'max_tokens': 512, 'system': 'unchanged'}
        request = dict(config, messages=[{'role': 'user', 'content': '#8000FF'}])
        response = {'model': config['model'], 'stop_reason': 'end_turn', 'content': [{'type': 'text', 'text': '```json\n{"family": "purple", "description": "violet"}\n```'}]}
        record = {'request': request, 'http_status': 200, 'response_text': json.dumps(response)}
        self.assertEqual('purple', families.parse_response(record, '#8000FF', config)['family'])
        with self.assertRaises(ValueError):
            families.parse_response(record, '#8000FE', config)
        response['model'] = 'other-model'
        record['response_text'] = json.dumps(response)
        with self.assertRaises(ValueError):
            families.parse_response(record, '#8000FF', config)


if __name__ == '__main__':
    unittest.main()

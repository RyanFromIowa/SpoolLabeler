import importlib.util
import io
import json
from pathlib import Path
import unittest
from unittest.mock import MagicMock, patch

import numpy as np

spec = importlib.util.spec_from_file_location("naming", Path(__file__).with_name("probe-local-naming.py"))
naming = importlib.util.module_from_spec(spec)
spec.loader.exec_module(naming)


class LocalNamingTest(unittest.TestCase):
    def body(self, result, stop="end_turn"):
        return {"stop_reason": stop, "content": [{"type": "text", "text": json.dumps(result)}]}

    def named(self):
        return {"status": "named", "name": "red", "alternatives": [], "uses": ["stop signs", "ripe strawberries"]}

    def test_named_and_ambiguous_outputs(self):
        result = self.named()
        self.assertEqual(result, naming.validate_response(self.body(result)))
        result = {"status": "uncertain", "name": None, "alternatives": ["blue", "purple"], "uses": []}
        self.assertEqual(result, naming.validate_response(self.body(result)))

    def test_schema_vocabulary_and_incomplete_responses_rejected(self):
        invalid = [dict(self.named(), name="witch green"), dict(self.named(), print=True), dict(self.named(), uses=["one"]), dict(self.named(), alternatives=["blue"]), dict(self.named(), uses=["same", "same"]), dict(self.named(), uses=["bad\ntext", "other"]), {"status": "uncertain", "name": "purple", "alternatives": ["blue", "purple"], "uses": []}, {"status": "uncertain", "name": None, "alternatives": ["blue", "blue"], "uses": []}]
        for result in invalid:
            with self.subTest(result=result), self.assertRaises(ValueError):
                naming.validate_response(self.body(result))
        for body in ([], self.body(self.named(), "max_tokens"), {"stop_reason": "end_turn", "content": [None]}, {"stop_reason": "end_turn", "content": [{"type": "text", "text": 7}]}, {"stop_reason": "end_turn", "content": [{"type": "tool_use"}]}, {"stop_reason": "end_turn", "content": [{"type": "text", "text": "not JSON"}]}):
            with self.subTest(body=body), self.assertRaises(ValueError):
                naming.validate_response(body)

    def test_numeric_color_conversion_and_invalid_lab(self):
        result = naming.estimate("control", [53.2408, 80.0925, 67.2032])
        self.assertEqual("#FF0000", result["display_hex"])
        self.assertFalse(result["display_clipped"])
        for lab in ([1, 2], [-1, 0, 0], [101, 0, 0], [50, np.nan, 0], [50, np.inf, 0]):
            with self.assertRaises(ValueError):
                naming.estimate("control", lab)

    def test_numeric_only_transport_and_retry_bound(self):
        bad = {"stop_reason": "end_turn", "content": [{"type": "text", "text": "not JSON"}]}
        good = self.body(self.named())
        opener = MagicMock()
        opener.open.side_effect = [io.BytesIO(json.dumps(bad).encode()), io.BytesIO(json.dumps(good).encode())]
        entry = {"method": "synthetic_srgb_control", "lab": [53.2408, 80.0925, 67.2032], "id": "NEVER_SEND_PRODUCT_ID", "catalog_name": "NEVER_SEND_CATALOG_NAME", "photo": "NEVER_SEND_IMAGE"}
        with patch.object(naming.urllib.request, "build_opener", return_value=opener):
            result = naming.name_color("http://127.0.0.1:1234", "test-model", [entry], "Synthetic control")
        self.assertEqual(2, result["attempts"])
        self.assertEqual("red", result["result"]["name"])
        self.assertEqual(2, opener.open.call_count)
        request = opener.open.call_args_list[0].args[0]
        payload = json.loads(request.data)
        self.assertEqual("http://127.0.0.1:1234/v1/messages", request.full_url)
        self.assertEqual(768, payload["max_tokens"])
        for secret in ("NEVER_SEND_PRODUCT_ID", "NEVER_SEND_CATALOG_NAME", "NEVER_SEND_IMAGE"):
            self.assertNotIn(secret, request.data.decode())

    def test_invalid_outputs_do_not_become_names(self):
        body = self.body(dict(self.named(), name="invented"))
        opener = MagicMock()
        opener.open.side_effect = [io.BytesIO(json.dumps(body).encode()), io.BytesIO(json.dumps(body).encode())]
        with patch.object(naming.urllib.request, "build_opener", return_value=opener):
            result = naming.name_color("http://127.0.0.1", "test", [{"method": "test", "lab": [50, 0, 0]}], "test")
        self.assertIsNone(result["result"])
        self.assertEqual(2, len(result["validation_failures"]))
        for endpoint in ("file:///tmp/test", "http://user:password@localhost", "http://localhost/other", "http://localhost?secret=1"):
            with self.assertRaises(ValueError):
                naming.name_color(endpoint, "test", [{"method": "test", "lab": [50, 0, 0]}], "test")

    def test_redirects_are_not_followed(self):
        self.assertIsNone(naming.NoRedirect().redirect_request(None, None, 302, "redirect", {}, "https://example.org"))


if __name__ == "__main__":
    unittest.main()


import importlib.util
import json
from pathlib import Path
import unittest


specification = importlib.util.spec_from_file_location("gemma_card", Path(__file__).with_name("probe-gemma-card-images.py"))
gemma = importlib.util.module_from_spec(specification)
specification.loader.exec_module(gemma)


class GemmaCardImagesTest(unittest.TestCase):
    def setUp(self):
        self.result = {"color_hex": "#7248BD", "color_certainty": {"level": "medium", "reason": "Lighting may affect the estimate"}, "color_names": ["violet", "purple"], "color_uses": ["flowers", "decorative accents"]}

    def test_card_values_and_subject_are_in_both_requests(self):
        references = gemma.reference_data()
        self.assertEqual(18, len(references["patches"]))
        self.assertEqual([18.0, -3.0, -25.0], references["patches"][10]["lab"])
        for mode in ("jpeg", "raw"):
            payload = gemma.make_payload(b"example image", "image/jpeg", mode, references)
            self.assertNotIn("system", payload)
            self.assertEqual(1, len(payload["messages"]))
            blocks = payload["messages"][0]["content"]
            self.assertEqual(["text", "image"], [block["type"] for block in blocks])
            self.assertIn("filament wound on the main large spool", blocks[0]["text"])
            self.assertIn("Ignore the spool plastic body", blocks[0]["text"])
            self.assertIn(json.dumps(references, separators=(",", ":")), blocks[0]["text"])

    def test_paired_request_has_two_ordered_images_and_one_target(self):
        specification = importlib.util.spec_from_file_location("gemma_paired", Path(__file__).with_name("probe-gemma-paired-images.py"))
        paired = importlib.util.module_from_spec(specification)
        specification.loader.exec_module(paired)
        references = gemma.reference_data()
        payload = paired.make_payload(b"jpeg", b"raw", references)
        blocks = payload["messages"][0]["content"]
        self.assertNotIn("system", payload)
        self.assertEqual(["text", "image", "text", "image"], [block["type"] for block in blocks])
        self.assertEqual("anBlZw==", blocks[1]["source"]["data"])
        self.assertEqual("cmF3", blocks[3]["source"]["data"])
        self.assertIn("return ONE estimate", blocks[0]["text"])
        self.assertIn("filament wound on the main large spool", blocks[0]["text"])
        self.assertIn(json.dumps(references, separators=(",", ":")), blocks[0]["text"])
        self.assertNotIn("PLA Basic Purple", blocks[0]["text"])

    def test_requested_json_is_preserved(self):
        self.assertEqual(self.result, gemma.validate_reply(json.dumps(self.result)))
        self.assertEqual(self.result, gemma.validate_reply("```json\n" + json.dumps(self.result) + "\n```"))

    def test_malformed_confidence_or_hex_is_rejected(self):
        for replacement in ({"color_hex": "purple"}, {"color_certainty": 0.95}, {"color_hex": None}, {"color_uses": ["one"]}, {"extra": "field"}):
            with self.assertRaises(ValueError):
                gemma.validate_reply(json.dumps({**self.result, **replacement}))

    def test_insufficient_evidence_can_be_reported(self):
        result = {**self.result, "color_hex": None, "color_certainty": {"level": "low", "reason": "Cannot distinguish competing hues"}}
        self.assertEqual(result, gemma.validate_reply(json.dumps(result)))

    def test_expected_spool_reference_does_not_invent_hex_or_enter_prompt(self):
        specification = importlib.util.spec_from_file_location("gemma_report", Path(__file__).with_name("report-gemma-card-images.py"))
        report = importlib.util.module_from_spec(specification)
        specification.loader.exec_module(report)
        reference = report.expected_reference("PLA Basic Purple")
        self.assertIsNone(reference["color_hex"])
        self.assertEqual("PLA Basic Purple", reference["color_name"])
        payload = gemma.make_payload(b"image", "image/png", "jpeg", gemma.reference_data())
        self.assertNotIn(reference["color_name"], payload["messages"][0]["content"][0]["text"])


if __name__ == "__main__":
    unittest.main()

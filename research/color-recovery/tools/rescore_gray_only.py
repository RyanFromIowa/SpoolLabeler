"""Re-score the saved JPEG benchmark readings with gray-patch-only correction and plain names.

Read-only use of the frozen results.json written by run-reference-recovery.py on
November 7, 2026. No photograph is re-read, no pixel is re-sampled, and nothing is
fitted to a swatch target, winding reading or spool label.

Every rule below (corrections, name boundaries, tolerance bands, label word sets) was
written before this script was first run on the saved readings. The name boundaries
come from the names in Bambu's colour catalog and standard web colours, not from any
photographed result. They are one person's reading of those names, not a validated
model of how people name colours.
"""
import argparse
import hashlib
import json
from pathlib import Path

import numpy as np

from color_recovery_models import RGB_TO_XYZ, lab_to_xyz, xyz_to_lab

XYZ_TO_RGB = np.linalg.inv(RGB_TO_XYZ)

# The 18 DKC-Pro manufacturer CIELAB values, in card order, as recorded in
# app/src/main/java/com/spoollabeler/measurement/DkcProReference.kt at commit b2f0b8e.
# D65 / 2 degrees is still an assumption; it does not affect the six neutral patches.
CARD = [("White", 97, 0, 1), ("Gray 73", 73, 0, 0), ("Gray 62", 62, 0, 0), ("Gray 50", 50, 0, 0),
        ("Gray 38", 38, 0, 0), ("Black", 23, 0, 0), ("Red", 48, 59, 39), ("Yellow", 92, 1, 95),
        ("Green", 64, -40, 54), ("Cyan", 57, -41, -42), ("Blue", 18, -3, -25), ("Magenta", 49, 60, -3),
        ("CIE TSC 01", 41, 51, 26), ("CIE TSC 02", 61, 29, 57), ("CIE TSC 06", 52, -24, -24),
        ("CIE TSC 08", 52, 47, -14), ("CIE TSC 09", 69, 14, 17), ("CIE TSC 10", 64, 12, 17)]
CARD_NAMES = [entry[0] for entry in CARD]
CARD_LAB = np.array([entry[1:] for entry in CARD], dtype=float)
NEUTRAL = np.arange(6)
CHROMATIC = np.arange(6, 18)

# Tolerance bands used only to flag a name as sitting next to a boundary.
NEAR_HUE, NEAR_LIGHTNESS, NEAR_CHROMA = 5.0, 0.03, 0.01

# Words printed on each spool label, mapped to the plain names that would agree with
# them. These are the maker's words, not verified colours.
LABEL_NAMES = {
    "winding-001": {"gray"}, "winding-002": {"brown"}, "winding-003": {"purple"}, "winding-004": {"red"},
    "winding-005": {"gray"}, "winding-006": {"purple"}, "winding-007": {"blue", "sky blue"},
    "winding-008": {"green"}, "winding-009": {"yellow"}, "winding-010": {"pink", "orange", "tan"},
    "winding-011": {"pink", "orange", "tan"}, "winding-012": {"teal", "sky blue"}, "winding-013": {"orange"},
}

SAVED_COMPARATORS = ("linear_control", "smooth", "shading", "root_control", "production_control")


def linearize(encoded):
    encoded = np.asarray(encoded, dtype=float)
    return np.where(encoded <= 0.04045, encoded / 12.92, np.maximum((encoded + 0.055) / 1.055, 0) ** 2.4)


def encode_hex(linear):
    display = np.clip(np.asarray(linear, dtype=float), 0, 1)
    encoded = np.where(display <= 0.0031308, 12.92 * display, 1.055 * display ** (1 / 2.4) - 0.055)
    return "#" + "".join(f"{int(round(value * 255)):02X}" for value in encoded)


def oklch(linear):
    """Oklab lightness, chroma and hue angle from unclipped linear sRGB."""
    red, green, blue = np.asarray(linear, dtype=float)
    cones = np.cbrt([0.4122214708 * red + 0.5363325363 * green + 0.0514459929 * blue,
                     0.2119034982 * red + 0.6806995451 * green + 0.1073969566 * blue,
                     0.0883024619 * red + 0.2817188376 * green + 0.6299787005 * blue])
    lightness = 0.2104542553 * cones[0] + 0.7936177850 * cones[1] - 0.0040720468 * cones[2]
    a = 1.9779984951 * cones[0] - 2.4285922050 * cones[1] + 0.4505937099 * cones[2]
    b = 0.0259040371 * cones[0] + 0.7827717662 * cones[1] - 0.8086757660 * cones[2]
    return float(lightness), float(np.hypot(a, b)), float(np.degrees(np.arctan2(b, a)) % 360)


def base_name(lightness, chroma, hue):
    if chroma < 0.04:
        return "black" if lightness < 0.30 else "white" if lightness >= 0.92 else "gray"
    if hue >= 345 or hue < 14:
        return "pink" if lightness >= 0.65 else "magenta"
    if hue < 34:
        return "pink" if lightness >= 0.65 else "brown" if chroma < 0.10 else "red"
    if hue < 68:
        return "brown" if lightness < 0.62 else "tan" if chroma < 0.10 else "orange"
    if hue < 88:
        return "brown" if lightness < 0.62 else "tan" if chroma < 0.10 else "yellow-orange"
    if hue < 112:
        return "olive" if lightness < 0.70 else "beige" if chroma < 0.10 else "yellow"
    if hue < 135:
        return "olive" if lightness < 0.70 else "lime"
    if hue < 165:
        return "green"
    if hue < 205:
        return "teal"
    if hue < 240:
        return "sky blue" if lightness >= 0.55 else "blue"
    if hue < 277.5:
        return "blue"
    if hue < 325:
        return "purple"
    return "purple" if lightness < 0.55 else "pink" if lightness >= 0.65 else "magenta"


def describe(linear):
    lightness, chroma, hue = oklch(linear)
    name = base_name(lightness, chroma, hue)
    nearby = {base_name(lightness + step, chroma, hue) for step in (-NEAR_LIGHTNESS, NEAR_LIGHTNESS)}
    nearby |= {base_name(lightness, max(chroma + step, 0), hue) for step in (-NEAR_CHROMA, NEAR_CHROMA)}
    nearby |= {base_name(lightness, chroma, (hue + step) % 360) for step in (-NEAR_HUE, NEAR_HUE)}
    return {"name": name, "near": sorted(nearby - {name}), "lightness": lightness, "chroma": chroma, "hue": hue,
            "hex": encode_hex(linear), "outside_srgb": bool(np.any(np.asarray(linear) < 0) or np.any(np.asarray(linear) > 1))}


def agreement(measured, target):
    if measured["name"] == target["name"]:
        return "same"
    if target["name"] in measured["near"] or measured["name"] in target["near"]:
        return "borderline"
    return "different"


def label_agreement(described, accepted):
    return "same" if described["name"] in accepted else "borderline" if accepted & set(described["near"]) else "different"


def hue_offset(measured, target):
    """Signed hue difference in degrees; positive is toward larger hue angles (cyan -> blue -> purple)."""
    return (measured["hue"] - target["hue"] + 180) % 360 - 180


def hue_difference(measured, target):
    return abs(hue_offset(measured, target))


def compared(described, target):
    described.update(agreement=agreement(described, target), hue_difference=hue_difference(described, target),
                     hue_offset=hue_offset(described, target), lightness_difference=described["lightness"] - target["lightness"])
    return described


def gray_gain(sources, targets):
    """One gain per channel, least squares through the origin over the six neutral patches."""
    gains = np.sum(sources[NEUTRAL] * targets[NEUTRAL], axis=0) / np.sum(sources[NEUTRAL] ** 2, axis=0)
    return (lambda values: np.asarray(values, dtype=float) * gains), gains


def gray_curve(sources, targets):
    """Per-channel curve through all six neutral patches, straight in log-log between them.

    Outside the measured white-to-black range the nearest end patch's gain is held, so the
    curve never extrapolates a slope. Returns None when the neutral readings are not
    positive and strictly ordered like their targets.
    """
    order = NEUTRAL[::-1]
    measured, wanted = sources[order], targets[order]
    if np.any(measured <= 0) or np.any(wanted <= 0) or np.any(np.diff(measured, axis=0) <= 0):
        return None

    def apply(values):
        values = np.atleast_2d(np.asarray(values, dtype=float))
        result = np.zeros_like(values)
        for channel in range(3):
            logs = np.log(np.maximum(values[:, channel], 1e-12))
            xs, ys = np.log(measured[:, channel]), np.log(wanted[:, channel])
            inside = np.interp(logs, xs, ys)
            mapped = np.where(logs < xs[0], logs + ys[0] - xs[0], np.where(logs > xs[-1], logs + ys[-1] - xs[-1], inside))
            result[:, channel] = np.where(values[:, channel] > 0, np.exp(mapped), 0)
        return result[0] if result.shape[0] == 1 else result

    return apply


def full_card_matrix(sources, target_xyz, keep):
    matrix, _, rank, _ = np.linalg.lstsq(sources[keep], target_xyz[keep], rcond=None)
    if rank < 3:
        raise ValueError("Card samples do not span three channels")
    return matrix


def rescore(results):
    target_xyz = lab_to_xyz(CARD_LAB)
    target_linear = target_xyz @ XYZ_TO_RGB.T
    card_targets = [describe(target_linear[index]) for index in range(18)]
    records = []
    for record in results["records"]:
        mode = record["modes"]["jpeg"]
        sources = linearize(np.array([patch["rgb"] for patch in mode["card_readings"]]))
        saved_fit = np.array(mode["methods"]["linear_control"]["card_fit_delta_e76"])
        refit = np.linalg.norm(xyz_to_lab(sources @ full_card_matrix(sources, target_xyz, np.arange(18))) - CARD_LAB, axis=1)
        if not np.allclose(saved_fit, refit, atol=1e-6):
            raise ValueError(f"{record['id']}: saved card readings do not reproduce the saved full-card fit")
        gain, gains = gray_gain(sources, target_linear)
        curve = gray_curve(sources, target_linear)
        corrections = {"as_taken": lambda values: np.asarray(values, dtype=float), "gray_gain": gain}
        if curve is not None:
            corrections["gray_curve"] = curve
        patches = []
        for index in CHROMATIC:
            entry = {"patch": CARD_NAMES[index], "target": card_targets[index], "methods": {}}
            predictions = {name: correction(sources[index]) for name, correction in corrections.items()}
            others = np.arange(18) != index
            predictions["full_card_left_out"] = (sources[index] @ full_card_matrix(sources, target_xyz, others)) @ XYZ_TO_RGB.T
            for name, linear in predictions.items():
                entry["methods"][name] = compared(describe(linear), card_targets[index])
            patches.append(entry)
        cases = []
        for case in mode["cases"]:
            observed = np.array(case["predictions"]["observed"]["xyz"]) @ XYZ_TO_RGB.T
            entry = {"id": case["id"], "label": case["label"], "methods": {name: describe(correction(observed)) for name, correction in corrections.items()}}
            for name in SAVED_COMPARATORS:
                if name in case["predictions"]:
                    entry["methods"][name] = describe(np.array(case["predictions"][name]["xyz"]) @ XYZ_TO_RGB.T)
            if "target_lab" in case:
                target = describe(lab_to_xyz(np.array([case["target_lab"]]))[0] @ XYZ_TO_RGB.T)
                entry.update(target=target, target_hex=case["target_hex"])
                for described in entry["methods"].values():
                    compared(described, target)
            elif case["id"] in LABEL_NAMES:
                accepted = LABEL_NAMES[case["id"]]
                entry["label_names"] = sorted(accepted)
                for described in entry["methods"].values():
                    described["label_agreement"] = label_agreement(described, accepted)
            cases.append(entry)
        # Saved RAW full-card predictions, named by the same rule. Sensor values have no colour meaning
        # without a colour matrix, so there is no gray-only RAW reading to set beside them.
        raw_cases = []
        for case in record["modes"].get("raw", {}).get("cases", []):
            entry = {"id": case["id"], "label": case["label"],
                     "methods": {name: describe(np.array(case["predictions"][name]["xyz"]) @ XYZ_TO_RGB.T) for name in SAVED_COMPARATORS if name in case.get("predictions", {})}}
            if "target_lab" in case:
                target = describe(lab_to_xyz(np.array([case["target_lab"]]))[0] @ XYZ_TO_RGB.T)
                entry["target"] = target
                for described in entry["methods"].values():
                    compared(described, target)
            elif case["id"] in LABEL_NAMES:
                entry["label_names"] = sorted(LABEL_NAMES[case["id"]])
                for described in entry["methods"].values():
                    described["label_agreement"] = label_agreement(described, LABEL_NAMES[case["id"]])
            raw_cases.append(entry)
        records.append({"id": record["id"], "gray_gains": gains.tolist(), "gray_curve_available": curve is not None,
                        "black_over_gray50": float(np.mean(sources[5] / sources[3])), "card_patches": patches, "cases": cases, "raw_cases": raw_cases})
    return {"rules": {"near_hue_degrees": NEAR_HUE, "near_lightness": NEAR_LIGHTNESS, "near_chroma": NEAR_CHROMA,
                      "input": "Saved JPEG channel-median readings only; inverse sRGB before correction",
                      "names": "base_name() in rescore_gray_only.py; boundaries from catalog and web colour names, not photographed results"},
            "records": records}


def shown(described, key="agreement"):
    near = f", near {'/'.join(described['near'])}" if described["near"] else ""
    verdict = f" [{described[key]}]" if key in described else ""
    return f"{described['name']}{near} (hue {described['hue']:.0f}, light {described['lightness']:.2f}, {described['hex']}){verdict}"


def tally(items, key="agreement"):
    counts = {"same": 0, "borderline": 0, "different": 0}
    for item in items:
        counts[item[key]] += 1
    return counts


def tables(rescored):
    lines = []
    records = rescored["records"]
    target_cases = [(record["id"], case) for record in records for case in record["cases"] if "target" in case]
    label_cases = [(record["id"], case) for record in records for case in record["cases"] if "label_names" in case]
    other_cases = [(record["id"], case) for record in records for case in record["cases"] if "target" not in case and "label_names" not in case]

    lines += ["### Known swatches: every observation", "",
              "| Photo / swatch | Known colour | Phone as taken | Gray gain | Gray curve | Full card fit (linear) |", "| --- | --- | --- | --- | --- | --- |"]
    for identifier, case in target_cases:
        cells = [shown(case["methods"][name]) if name in case["methods"] else "not available" for name in ("as_taken", "gray_gain", "gray_curve", "linear_control")]
        lines.append(f"| {identifier} / {case['id']} {case['label']} | {shown(case['target'])} | " + " | ".join(cells) + " |")

    lines += ["", "### Known swatches: name agreement by method", "",
              "| Method | Observations | Same name | Borderline | Different name | Mean hue difference (coloured swatches) | Mean lightness difference |", "| --- | ---: | ---: | ---: | ---: | ---: | ---: |"]
    for name in ("as_taken", "gray_gain", "gray_curve") + SAVED_COMPARATORS:
        items = [case["methods"][name] for _, case in target_cases if name in case["methods"]]
        coloured = [case["methods"][name]["hue_difference"] for _, case in target_cases if name in case["methods"] and case["target"]["chroma"] >= 0.04]
        counts = tally(items)
        lines.append(f"| {name} | {len(items)} | {counts['same']} | {counts['borderline']} | {counts['different']} | {np.mean(coloured):.1f} | {np.mean([item['lightness_difference'] for item in items]):+.3f} |")

    methods = ("as_taken", "gray_gain", "gray_curve", "full_card_left_out")
    lines += ["", "### Card colour patches predicted without being used: all photos", "",
              "| Method | Patch checks | Same name | Borderline | Different name | Mean hue difference | Mean absolute lightness difference |", "| --- | ---: | ---: | ---: | ---: | ---: | ---: |"]
    for name in methods:
        items = [patch["methods"][name] for record in records for patch in record["card_patches"] if name in patch["methods"]]
        counts = tally(items)
        lines.append(f"| {name} | {len(items)} | {counts['same']} | {counts['borderline']} | {counts['different']} | {np.mean([item['hue_difference'] for item in items]):.1f} | {np.mean([abs(item['lightness_difference']) for item in items]):.3f} |")

    lines += ["", "### Card colour patches: different-name counts by patch", "",
              "| Card patch | Name of its published value | " + " | ".join(methods) + " |", "| --- | --- |" + " ---: |" * len(methods)]
    for index, patch_name in enumerate(CARD_NAMES[6:]):
        target = records[0]["card_patches"][index]["target"]
        cells = []
        for name in methods:
            items = [record["card_patches"][index]["methods"][name] for record in records if name in record["card_patches"][index]["methods"]]
            counts = tally(items)
            cells.append(f"{counts['different']} of {len(items)} (hue off {np.mean([item['hue_difference'] for item in items]):.0f})")
        near = f", near {'/'.join(target['near'])}" if target["near"] else ""
        lines.append(f"| {patch_name} | {target['name']}{near} (hue {target['hue']:.0f}, light {target['lightness']:.2f}) | " + " | ".join(cells) + " |")

    lines += ["", "### The 13 spools: name against the words on the label", "",
              "| Spool / label | Phone as taken | Gray gain | Gray curve | Full card fit (linear) |", "| --- | --- | --- | --- | --- |"]
    for identifier, case in label_cases:
        cells = [shown(case["methods"][name], "label_agreement") if name in case["methods"] else "not available" for name in ("as_taken", "gray_gain", "gray_curve", "linear_control")]
        lines.append(f"| {identifier} {case['label']} (accepts {'/'.join(case['label_names'])}) | " + " | ".join(cells) + " |")

    lines += ["", "### The 13 spools: label agreement by method", "", "| Method | Spools | Same | Borderline | Different |", "| --- | ---: | ---: | ---: | ---: |"]
    for name in ("as_taken", "gray_gain", "gray_curve") + SAVED_COMPARATORS:
        items = [case["methods"][name] for _, case in label_cases if name in case["methods"]]
        counts = tally(items, "label_agreement")
        lines.append(f"| {name} | {len(items)} | {counts['same']} | {counts['borderline']} | {counts['different']} |")

    lines += ["", "### Older winding photos without labels or targets", "", "| Photo | Phone as taken | Gray gain | Gray curve | Full card fit (linear) |", "| --- | --- | --- | --- | --- |"]
    for identifier, case in other_cases:
        cells = [shown(case["methods"][name]) if name in case["methods"] else "not available" for name in ("as_taken", "gray_gain", "gray_curve", "linear_control")]
        lines.append(f"| {identifier} | " + " | ".join(cells) + " |")

    lines += ["", "### Gray correction fitted in each photo", "",
              "| Photo | Red gain | Green gain | Blue gain | Gray curve available | Black patch brightness relative to Gray 50 |", "| --- | ---: | ---: | ---: | --- | ---: |"]
    for record in records:
        lines.append(f"| {record['id']} | " + " | ".join(f"{gain:.2f}" for gain in record["gray_gains"]) + f" | {'yes' if record['gray_curve_available'] else 'no'} | {record['black_over_gray50']:.2f} |")

    # Descriptive tables added after the first run showed where gray-only and full-card results part ways.
    # They report signed hue offsets only; no correction, name boundary or tolerance was changed.
    blue_side = [index for index, name in enumerate(CARD_NAMES[6:]) if name in ("Cyan", "Blue", "CIE TSC 06")]
    lines += ["", "### Blue-side hue offsets: card patches against plastic in the same photo (phone as taken)", "",
              "Positive means the photo shows the colour further toward purple than its accepted value; negative means further toward green.", "",
              "| Photo | Card Cyan | Card CIE TSC 06 | Card Blue | Blue and purple plastic swatches in that photo |", "| --- | ---: | ---: | ---: | --- |"]
    for record in records:
        plastics = [case for case in record["cases"] if "target" in case and case["target"]["chroma"] >= 0.04 and 205 <= case["target"]["hue"] < 325]
        if plastics:
            cells = [f"{record['card_patches'][index]['methods']['as_taken']['hue_offset']:+.0f}" for index in blue_side]
            swatches = "; ".join(f"{case['id']} {case['label']} {case['methods']['as_taken']['hue_offset']:+.0f}" for case in plastics)
            lines.append(f"| {record['id']} | " + " | ".join(cells) + f" | {swatches} |")
    lines += ["", "### Blue-side card patches: mean signed hue offset over all photos", "", "| Card patch | " + " | ".join(methods) + " |", "| --- |" + " ---: |" * len(methods)]
    for index in blue_side:
        cells = []
        for name in methods:
            offsets = [record["card_patches"][index]["methods"][name]["hue_offset"] for record in records if name in record["card_patches"][index]["methods"]]
            cells.append(f"{np.mean(offsets):+.0f} (range {min(offsets):+.0f} to {max(offsets):+.0f})")
        lines.append(f"| {CARD_NAMES[6 + index]} | " + " | ".join(cells) + " |")
    raw_methods = [name for name in SAVED_COMPARATORS if name != "production_control"]
    lines += ["", "### Saved RAW full-card fits, named by the same rule", "",
              "| Capture / case | Known colour or label | " + " | ".join(raw_methods) + " |", "| --- | --- |" + " --- |" * len(raw_methods)]
    for record in records:
        for case in record["raw_cases"]:
            key = "agreement" if "target" in case else "label_agreement"
            known = shown(case["target"]) if "target" in case else f"label accepts {'/'.join(case.get('label_names', []))}"
            cells = [shown(case["methods"][name], key) if name in case["methods"] else "not available" for name in raw_methods]
            lines.append(f"| {record['id']} / {case['id']} {case['label']} | {known} | " + " | ".join(cells) + " |")
    clipped = describe(np.clip(lab_to_xyz(CARD_LAB[[9]])[0] @ XYZ_TO_RGB.T, 0, 1))
    lines += ["", f"Published card Cyan clipped to the sRGB range a JPEG can hold: hue {clipped['hue']:.0f} against {oklch(lab_to_xyz(CARD_LAB[[9]])[0] @ XYZ_TO_RGB.T)[2]:.0f} unclipped."]
    return "\n".join(lines) + "\n"


def main():
    parser = argparse.ArgumentParser(description="Offline re-score of saved JPEG readings; does not modify the app or any saved result.")
    parser.add_argument("--results", type=Path, required=True, help="results.json from the November 7 reference-recovery benchmark")
    parser.add_argument("--output-directory", type=Path, required=True)
    arguments = parser.parse_args()
    raw = arguments.results.read_bytes()
    rescored = rescore(json.loads(raw))
    rescored["source_results_sha256"] = hashlib.sha256(raw).hexdigest()
    rescored["implementation_sha256"] = hashlib.sha256(Path(__file__).read_bytes()).hexdigest()
    arguments.output_directory.mkdir(parents=True, exist_ok=True)
    (arguments.output_directory / "rescore.json").write_text(json.dumps(rescored, indent=2) + "\n", encoding="utf-8")
    (arguments.output_directory / "rescore-tables.md").write_text(tables(rescored), encoding="utf-8")
    print(f"Re-scored {len(rescored['records'])} photos; source results SHA-256 {rescored['source_results_sha256']}")


if __name__ == "__main__":
    main()

import argparse
import json
from pathlib import Path

import numpy as np
from PIL import Image


def sensor_rgb(mosaic, colors, black_levels, white_levels, description, gains=None):
    if mosaic.shape != colors.shape or mosaic.ndim != 2:
        raise ValueError("RAW samples and CFA positions must have matching 2D shapes")
    if gains is not None and (gains.shape != mosaic.shape or not np.isfinite(gains).all() or np.any(gains < 0)):
        raise ValueError("Gain map must contain finite non-negative values matching the mosaic")
    height, width = mosaic.shape
    height -= height % 2
    width -= width % 2
    if min(height, width) < 2:
        raise ValueError("RAW image is too small")
    shape = (height // 2, width // 2, 3)
    values = np.zeros(shape, dtype=np.float32)
    counts = np.zeros(shape, dtype=np.uint8)
    floored = np.zeros(shape, dtype=np.float32)
    saturated = np.zeros(shape, dtype=np.float32)
    for row in range(2):
        for column in range(2):
            sites = colors[row:height:2, column:width:2]
            samples = mosaic[row:height:2, column:width:2].astype(np.float32)
            for code in np.unique(sites):
                name = description[int(code)]
                if name not in "RGB":
                    raise ValueError("Only RGB Bayer sensors are supported")
                channel = "RGB".index(name)
                black = black_levels[int(code)]
                white = white_levels[int(code)]
                if not np.isfinite(black) or not np.isfinite(white) or white <= black:
                    raise ValueError("Invalid sensor black/white levels")
                mask = sites == code
                normalized = (samples - black) / (white - black)
                if gains is not None:
                    normalized *= gains[row:height:2, column:width:2]
                values[:, :, channel][mask] += normalized[mask]
                floored[:, :, channel][mask] += (samples <= black)[mask]
                saturated[:, :, channel][mask] += (samples >= white)[mask]
                counts[:, :, channel][mask] += 1
    if np.any(counts[:, :, 0] != 1) or np.any(counts[:, :, 1] != 2) or np.any(counts[:, :, 2] != 1):
        raise ValueError("Expected one red, two green and one blue site per Bayer cell")
    return values / counts, floored / counts, saturated / counts


def main():
    parser = argparse.ArgumentParser(description="Inspect local DNG sensor data without decoding an embedded JPEG preview.")
    parser.add_argument("dng", type=Path)
    parser.add_argument("--output-directory", type=Path, required=True)
    parser.add_argument("--dng-shading", action="store_true", help="Experimental strict full-frame Bayer DNG black-level and OpcodeList2 GainMap processing")
    arguments = parser.parse_args()
    try:
        import rawpy
    except ImportError:
        parser.error("Install rawpy, numpy and Pillow into a local Python environment first")
    arguments.output_directory.mkdir(parents=True, exist_ok=True)
    with rawpy.imread(str(arguments.dng)) as raw:
        description = raw.color_desc.decode("ascii").rstrip("\0")
        black = list(raw.black_level_per_channel)
        white = list(raw.camera_white_level_per_channel or [raw.white_level] * len(black))
        gains = None
        shading_metadata = None
        if arguments.dng_shading:
            from dng_shading import shading_inputs
            black, gains, shading_metadata = shading_inputs(arguments.dng, raw.raw_image_visible.shape, raw.raw_colors_visible)
        rgb, floor, saturation = sensor_rgb(raw.raw_image_visible, raw.raw_colors_visible, black, white, description, gains)
        metadata = {
            "source": arguments.dng.name,
            "method": "dng-black-gainmap-bayer-cell-rgb-v1" if arguments.dng_shading else "black-normalized-bayer-cell-rgb-v1",
            "dng_shading": shading_metadata,
            "description": description,
            "black_levels": black,
            "white_levels": white,
            "width": rgb.shape[1],
            "height": rgb.shape[0],
            "libraw_orientation": raw.sizes.flip,
            "floor_fraction_rgb": floor.mean(axis=(0, 1)).tolist(),
            "saturation_fraction_rgb": saturation.mean(axis=(0, 1)).tolist(),
            "notes": [
                "Sensor-native RGB, NOT sRGB or a calibrated color measurement.",
                "Black-normalized linear values are preserved, including below zero and above one.",
                "Each pixel averages one 2x2 Bayer cell, not a full-resolution demosaic.",
                "No white balance, camera matrix, tone curve or geometric warp applied.",
                "DNG fractional black and stage-2 gain maps applied." if arguments.dng_shading else "No lens-shading/opcode compensation applied.",
                "Sensor orientation retained. Select card corners independently; do not reuse JPEG coordinates.",
                "Whole-frame floor/saturation summaries do not diagnose individual card patches.",
            ],
        }
    prefix = arguments.output_directory / arguments.dng.stem
    np.savez_compressed(str(prefix) + ".sensor.npz", rgb=rgb, floor=floor, saturation=saturation)
    display = np.clip(rgb, 0, 1)
    display = np.where(display <= 0.0031308, 12.92 * display, 1.055 * display ** (1 / 2.4) - 0.055)
    Image.fromarray(np.round(display * 255).astype(np.uint8)).save(str(prefix) + ".sensor-preview.png")
    Path(str(prefix) + ".sensor.json").write_text(json.dumps(metadata, indent=2), encoding="utf-8")
    print(json.dumps(metadata, indent=2))


if __name__ == "__main__":
    main()

# Paired RAW capture: 0.5.0-dev

## What is implemented

The selected CameraX camera is queried for supported output formats. When
RAW + JPEG is available, one shutter request writes a DNG and a JPEG with
the same temporary basename. CameraX handles DNG sensor metadata. The app
waits for both save callbacks, regardless of callback order, before opening
the JPEG review. Missing files, errors, navigation away and a 60-second
timeout cancel the pending pair.

JPEG-only cameras retain their existing workflow. A paired-session binding
failure attempts JPEG binding and explicitly identifies the fallback. A
capture-time failure does not silently pretend RAW worked: the user can
retry or select **Use JPEG only instead**. Aperture and phone model are not
hard-coded.

DNG files remain in app-private cache alongside their JPEGs. Both are
deleted on discard, retake, session cleanup and next startup. Nothing is
uploaded or added to the gallery. Large RAW files are temporary. Existing
imports remain JPEG/sRGB measurements, not imported RAW processing.

## Important boundary

**The app still calculates from JPEG, not the DNG.** Capture and review say
so explicitly. This build establishes a trustworthy paired-data collection
path; it does not claim a RAW calibration improvement.

Before replacing the measurement input, compare independently marked card
regions from a station capture. JPEG and RAW can have different orientation,
crop and distortion; do not reuse normalized JPEG points on RAW by assumption.
Evaluate every readable patch, including yellow/cyan, using held-out errors
and worst cases, not only a fit score or the surviving consistency subset.
Check neutral/dark preservation and per-channel floor/saturation in each
patch. No automatic model promotion is implemented.

The first user station capture has now been checked: [paired card results](raw-card-check-2026-11-06.md). The simple RAW mapping improved cyan but not yellow or the overall error; measurements therefore remain JPEG-based. RAW yellow/cyan samples were not at their sensor floor or saturation.

## Local sensor inspection

Use Python 3.12 in an external virtual environment and install
`tools/requirements-raw.txt`. After explicitly extracting a DNG with ADB
`exec-out run-as com.spoollabeler cat cache/NAME.dng` using a binary-safe
host pipe, run:

```powershell
python tools/inspect-raw-capture.py C:\private-fixtures\capture.dng --output-directory C:\private-fixtures\inspection
python -m unittest discover -s tools -p test_raw_capture.py
```

The tool uses LibRaw/rawpy sensor samples, not the embedded preview. It
subtracts channel black levels, normalizes by the reported white levels,
and combines each Bayer 2x2 cell into one RGB value, averaging both greens.
It supports RGB Bayer arrangements with one red, two green, and one blue
site; unsupported arrangements and invalid levels fail explicitly.

Outputs:

- `.sensor.npz`: floating-point sensor-native RGB plus per-channel floor
  and saturation fractions for each Bayer cell; values outside 0..1 are
  preserved.
- `.sensor-preview.png`: clipped, transfer-encoded visualization of those
  sensor channels. It is **not** a calibrated sRGB view or the measurement
  source.
- `.sensor.json`: provenance, dimensions, black/white levels, original
  orientation and whole-frame floor/saturation summaries.

This is deliberately not full-resolution demosaicing or a camera-color
transform. No white balance, lens-shading correction or DNG opcode processing
is applied by our Bayer inspection step. Whole-frame summaries cannot
establish whether any particular card patch has lost information.
Keep private outputs outside the checkout and APK.

An opt-in offline `--dng-shading` experiment now applies supported DNG
fractional black levels and stage-2 GainMaps before Bayer-cell averaging.
It rejects unsupported layouts/processing rather than silently guessing.
It is not a full renderer or the Android measurement path. See
[RAW shading and swatch checks](raw-shading-and-swatches-2026-11-06.md)
for the improved card result, independent purple-swatch counterexample,
limitations and the next acceptance gate.

## Pixel smoke test, November 6, 2026

- Installed versionCode 11 / 0.5.0-dev on the Pixel 10 Pro.
- Selected rear camera successfully bound RAW + JPEG.
- One technical shutter request saved a 25,107,212-byte DNG and
  2,322,215-byte JPEG. This was not a station/card accuracy test.
- Local rawpy decoding confirmed a Bayer sensor mosaic, reported black
  level 255 and white level 4095, with a 2040x1536 Bayer-cell RGB array.
- Explicit JPEG-only capture also saved successfully, without a DNG.
- Discard removed all capture files in both modes; camera returned to
  RAW + JPEG mode for the next user photograph.
- 88 Android JVM tests passed with private fixtures enabled; three Python
  sensor-processing tests passed. Build and lint passed.

References: Android CameraX `ImageCapture.takePicture` paired output API
and `ImageCaptureCapabilities.getSupportedOutputFormats`; rawpy `RawPy`
sensor array and black/white-level documentation.

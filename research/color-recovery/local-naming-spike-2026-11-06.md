# Local naming spike and independent purple checks

November 6, 2026. This continues the [paired swatch investigation](paired-raw-swatches-2026-11-06.md).
No Android production code changes, installation, photo uploads, or printing.

## Decision

The supplied LAN server supports the Anthropic-compatible Messages route.
Its model inventory reported exactly one loaded LLM:
`google/gemma-4-26b-a4b`. Use that already-loaded model for this spike;
no other model was loaded or silently substituted. This is not a claim
about compatibility of every model listed by the server.

Numeric-only, constrained naming can now be tested locally. The three
verified swatches produce explicit blue/purple uncertainty, not confident
wrong labels. This is useful behavior but not successful purple naming.
The calibration problem remains; neither the previously proposed root
candidate nor shaded RAW is ready to replace production correction.

## Local API and privacy boundary

- Origin: `http://192.168.68.40:1234`; POST `/v1/messages` works.
- Payload: CIELAB estimates, derived clipped sRGB display hex, method labels,
  reference-convention caveat, and quality context. Derived hex avoids
  requiring the model to do Lab-to-sRGB arithmetic itself.
- No photographs, card images, spool photos, product IDs, catalog names,
  expected answers, or catalog target colors enter the naming request.
- The blind case labels are only printed/stored locally, not sent as clues.
- HTTP is unencrypted LAN transport, not a secure public deployment. No
  API key was required by this server during the test. Optional credentials
  are read from `SPOOL_LABELER_LOCAL_LLM_KEY`, not source files or outputs.
- Reject redirects so numeric data/optional credentials do not silently
  move to another origin. Bound each request to 90 seconds and 64 KiB of
  response data. At most two attempts; no provider/model fallback.

## Model-output contract

`tools/probe-local-naming.py` implements a development adapter with an
explicit ordinary-word vocabulary, including basic colors, simple
light/dark modifiers, olive green, and sky blue. Marketing/creative names
are not accepted. The model must return exactly:

```json
{"status":"named","name":"red","alternatives":[],"uses":["association one","association two"]}
```

or an uncertain result with a null name, two or three distinct approved
alternatives, and no uses. Structure, vocabulary, completion status,
lengths, duplicates and unexpected fields are checked. Malformed,
truncated, tool-use, or Markdown-wrapped results do not become labels.
A single bounded format retry is permitted; failure produces no name.
The validator does not prove semantic correctness or useful associations.
Model output cannot change measurement, settings, or printing.

## Live development results

The first minimal Lab-only smoke request returned a Markdown-wrapped
object with the wrong key and named a synthetic red control orange.
This is why transport success alone is not acceptance evidence. The
subsequent constrained test included consistent Lab and display hex,
explicit schema validation, and candidate/quality context:

| Local case | Identity revealed only after naming | Validated result |
| --- | --- | --- |
| sample_1 | PLA Matte 11700, Lilac Purple | Uncertain: light blue / purple |
| sample_2 | PLA Basic 10700, Purple | Uncertain: blue / dark blue / purple |
| sample_3 | ABS 40701, Lavender | Uncertain: purple / blue / light blue |
| control_red | Synthetic sRGB red | Red |
| control_gray | Synthetic sRGB #808080 vicinity | Gray |

All five constrained responses passed structural validation on the first
attempt. These are five development calls, not a model accuracy estimate.
The synthetic gray was encoded sRGB 0.5 in each channel, rounded to
#808080 for display. Each swatch request contained uncorrected JPEG,
all-18 linear JPEG, the existing root JPEG candidate, and shaded RAW
estimates; it did not contain any swatch identity or expected family.
Different candidate lightnesses are not independent truth measurements.

## Independent correction check

`tools/compare-paired-swatches.py` makes the prior ad-hoc paired check
reproducible, verifies the catalog snapshot/identities, checks matching
capture metadata and independent JPEG/RAW geometry, and never fits to
swatch targets. The RAW face regions are now retained in the fixture.
All 18 card references participate, with no production patch exclusions.
The root expansion/ridge .03 is the candidate already described in
[correction experiments](correction-experiments-2026-11-06.md), not a new
parameter chosen against these purple samples.

Card leave-one-out mean: linear JPEG 12.70, root JPEG 9.92, shaded RAW
12.13 Delta E 76. Catalog-discrepancy values for independent swatches:

| Mapping | Lilac Purple 11700 | Purple 10700 | Lavender 40701 |
| --- | ---: | ---: | ---: |
| Uncorrected processed JPEG | 22.90 | 7.19 | 4.23 |
| Linear JPEG | 19.99 | 43.19 | 37.24 |
| Existing root JPEG candidate | 16.00 | 41.31 | 34.92 |
| Shaded RAW matrix | 15.73 | 45.75 | 39.96 |

These are Delta E 76 distances to nominal catalog display colors, NOT
certified errors against physical plastic. They do not establish that
uncorrected JPEG is generally correct. They do show that a better card
mean is insufficient evidence to promote a correction: the two stronger
purple cases remain far from their independent nominal references.
No naming thresholds or correction parameters were tuned to force a pass.

## Reproduction and tests

Private outputs stay under
`%LOCALAPPDATA%/SpoolLabeler/raw-fixtures/swatches-pair/benchmark/`:
`paired-benchmark.json` and `local-naming-results.json`.

```powershell
$pair = "$env:LOCALAPPDATA/SpoolLabeler/raw-fixtures/swatches-pair"
$catalog = "$env:LOCALAPPDATA/SpoolLabeler/swatch-fixtures/bambu-official-catalog.json"
python tools/compare-paired-swatches.py --paired-manifest "$pair/paired-card-manifest.json" --raw-metadata "$pair/shading/spool-capture-4669908308609324612.sensor.json" --swatch-manifest tools/fixtures/bambu-paired-swatches.json --catalog $catalog --output-directory "$pair/benchmark"
python tools/probe-local-naming.py --endpoint http://192.168.68.40:1234 --model google/gemma-4-26b-a4b --benchmark "$pair/benchmark/paired-benchmark.json" --output "$pair/benchmark/local-naming-results.json"
python -m unittest discover -s tools -p "test_*.py"
```

All 30 Python tests pass. New tests cover baseline parity, root identity
prior/black/exposure behavior, independence from catalog targets, distinct
RAW coordinates/no sRGB transfer on sensor values, invalid data/provenance,
strict naming validation, numeric-only payloads, bounded retries and
redirect refusal. Android tests were not rerun: no app code changed.

## Next integration gate

Phone integration should expose a configurable local endpoint/model and
an explicit uncertain state, with no automatic print or silent fallback.
It must preserve measurement-quality context and require explicit user
acceptance of a basic name. Android cleartext access must be scoped to the
chosen LAN endpoint rather than enabled globally. The offline RAW decoder
still must not be copied into the Android production path.

Do not mistake a plausible local-LLM answer for a calibration repair.
Successful coarse naming across the broader verified pink/gray/cyan/yellow
cases and uncertainty on ambiguous cases remain required before wiring
measured-label printing. No additional swatch-identification photos are
needed for these three cases.


# Gray-only re-score of the saved photos: November 9, 2026

Done at the user's request. It re-reads the numbers already saved by the [November 7 benchmark](reference-recovery-benchmark-2026-11-07.md) and asks one question: if the card's gray patches are used only to set brightness and tint, and the phone's own colour is otherwise left alone, does the colour keep the right **name**?

No new photos, no pixels re-sampled, no app change. The rest of the color-recovery research stays paused.

## Outcome

- **Known plastic swatches (nine readings):** gray-only correction gives the right name on 9 of 9. The untouched photo gives 8 of 9. The full 18-patch card fit gives 4 of 9 and names all four purple readings blue.
- **The 13 spools:** gray-only agrees with the words on the label for 11. Both purple spools stay purple. The two misses are the spool labelled Brown, which reads orange under every method, and the one labelled Lemon, which reads yellow-orange under every method. The full card fit agrees for 9 and names both purple spools blue.
- **Why the full card fit breaks purple:** in the same photos, the card's three blue-side patches read 27 to 40 degrees of hue toward purple compared with their published values, while blue and purple plastic reads within 11 degrees of its accepted value. A fit that pulls the card's blue patches back into place drags plastic purple onto blue.
- **New capture problem:** in all 13 spool photos the card's gray row is washed out by glare. The Black patch reads about as bright as the Gray 50 patch.
- **Not a solved result.** It rests on the same small development set, lightness is not repeatable, and the name rule is new and unvalidated. See the limits below.

## What was run

Input: the frozen `results.json` of the November 7 benchmark (SHA-256 `c5a60f64bce52d47ac62cce6c33b572f17bfb0194d1d32f659ba4a9cf54b6877`). JPEG readings from all 29 photos: 9 swatch readings with accepted catalog values, 13 spool windings with label words only, 5 older windings with neither, and the 12 colour patches of the card in every photo (348 patch checks).

Corrections, all applied to inverse-sRGB values of the saved channel-median readings (a per-channel correction gives the same answer whether applied before or after the median):

| Name | What it does |
| --- | --- |
| Phone as taken | Nothing. |
| Gray gain | One multiplier per channel, fitted to the six gray patches (least squares through zero). Sets brightness and tint only. |
| Gray curve | A per-channel curve through all six gray patches. Refused when the gray readings are not in white-to-black order. |
| Full card fit (linear) | The saved all-18-patch matrix result from November 7. The other saved fits (smooth, shading, root, production) are included in the counts. |
| Full card, patch left out | For card checks only: the 18-patch matrix refitted without the patch being predicted. |

The script first confirms that the saved card readings reproduce the saved full-card fit errors, so it is reading the same numbers the benchmark used.

### Naming rule

Each colour is converted to Oklab lightness (0 black to 1 white), chroma (colourfulness) and hue angle, then named:

| Hue angle | Name |
| --- | --- |
| Chroma below 0.04, any hue | black below lightness 0.30, white from 0.92, otherwise gray |
| 345 to 14 | pink from lightness 0.65, otherwise magenta |
| 14 to 34 | pink from lightness 0.65; otherwise brown if chroma is below 0.10, else red |
| 34 to 68 | brown below lightness 0.62; otherwise tan if chroma is below 0.10, else orange |
| 68 to 88 | brown below lightness 0.62; otherwise tan if chroma is below 0.10, else yellow-orange |
| 88 to 112 | olive below lightness 0.70; otherwise beige if chroma is below 0.10, else yellow |
| 112 to 135 | olive below lightness 0.70, otherwise lime |
| 135 to 165 | green |
| 165 to 205 | teal (sea green, turquoise) |
| 205 to 240 | sky blue from lightness 0.55, otherwise blue |
| 240 to 277.5 | blue |
| 277.5 to 325 | purple |
| 325 to 345 | purple below lightness 0.55, pink from 0.65, otherwise magenta |

A colour within 5 degrees of hue, 0.03 of lightness or 0.01 of chroma of a boundary is also marked "near" the neighbouring name. A measured colour then scores **same** (same name as the known colour), **borderline** (different name, but one of the two is marked near the other's name) or **different**.

The boundaries were set from the names in Bambu's colour catalog (single-colour entries) and standard web colours. In that catalog the colours with Blue in their name fall at hue 209 to 269, plus "Lavender Blue" at 282. Those with Purple in their name fall at 286 to 320, plus one magenta-leaning ABS Purple at 343. So blue and purple are well separated on this scale. In the CIELAB scale used in earlier reports, pure blue and the Bambu purples share nearly the same hue angle (about 306).

### What was fixed in advance

The corrections, name boundaries, tolerance bands and the label words each spool accepts were written before the script was first run on the saved readings, and none was changed afterwards. Three things qualify that:

- The nine swatch hues had already been seen in the saved November 6 audit before the rule was written. This is not a blind test.
- Gray gain is the same formula as that audit's "neutral-only diagonal" correction. Its swatch result here restates that audit by name instead of by Delta E. What is new for it is the spools and the card checks.
- Three descriptive tables were added after the first run: the blue-side hue offsets, the black-patch brightness column and the RAW naming table. They report numbers only.

## Results

### Known plastic swatches

Hue angle in brackets. Unmarked cells have the same name as the known colour.

| Swatch (photo) | Known | Phone as taken | Gray gain | Gray curve | Full card fit (linear) |
| --- | --- | --- | --- | --- | --- |
| 10203 Pink (swatches-1) | pink (14) | red (18), **different** | pink (20) | pink (24) | pink (15) |
| 11201 Sakura Pink (swatches-1) | pink (344) | pink (1) | pink (9) | pink (10) | pink (11) |
| 10700 Purple (swatches-2) | purple (289) | purple, near blue (278) | purple, near blue (279) | purple, near blue (279) | blue (245), **different** |
| 12102 Gray (swatches-3) | gray | gray | gray | purple, near blue and gray (278), borderline | gray |
| 10603 Cyan (swatches-4) | blue (246) | blue (253) | blue (252) | blue (256) | blue, near sky blue (225) |
| 40400 Yellow (swatches-4) | yellow (104) | yellow (97) | yellow (95) | yellow (95) | yellow-orange (85), borderline |
| 11700 Lilac Purple (swatches-5) | purple (302) | purple (295) | purple (297) | purple (295) | blue (261), **different** |
| 10700 Purple (swatches-5) | purple (289) | purple (287) | purple (288) | purple (284) | blue (249), **different** |
| 40701 Lavender (swatches-5) | purple (296) | purple (298) | purple (300) | purple (295) | blue (262), **different** |

| Method | Same name | Borderline | Different | Mean hue error, coloured swatches | Mean lightness error |
| --- | ---: | ---: | ---: | ---: | ---: |
| Phone as taken | 8 | 0 | 1 | 7.0 | -0.061 |
| Gray gain | 9 | 0 | 0 | 7.9 | +0.048 |
| Gray curve | 8 | 1 | 0 | 9.4 | +0.029 |
| Full card fit, linear | 4 | 1 | 4 | 28.1 | +0.044 |
| Full card fit, smooth | 7 | 0 | 2 | 20.0 | +0.060 |
| Full card fit, shading | 3 | 1 | 5 | 27.2 | +0.073 |
| Full card fit, root | 5 | 0 | 4 | 24.0 | +0.051 |
| Full card fit, production | 5 | 2 | 2 | 17.7 | +0.068 |

The untouched photo's one miss is Pink read as red because the photo is too dark; gray gain fixes it. Gray gain does not improve hue (7.9 against 7.0 degrees); it only repairs brightness, and it overshoots slightly. The first Purple reading stays purple but sits within two degrees of the blue boundary, untouched and under both gray methods. The Lavender Purple spool below does the same.

### The 13 spools against their label words

There are no verified colour values for the windings. The label words are the maker's, so agreement here is a plausibility check, not accuracy. Hue and lightness in brackets.

| Spool and label | Phone as taken | Gray gain | Full card fit (linear) |
| --- | --- | --- | --- |
| alpha-001 PLA Grey | gray | gray | gray |
| alpha-002 PLA Basic Brown | orange (47, 0.69), **different** | orange (50, 0.72), **different** | orange (53, 0.72), **different** |
| alpha-003 PLA+ Lavender Purple | purple, near blue (279) | purple, near blue (279) | blue (213), **different** |
| alpha-004 PETG Basic Red | red (23) | red (24) | red (26) |
| alpha-005 PLA Grey | gray | gray | gray |
| alpha-006 PLA Basic Purple | purple (295) | purple (305) | blue (256), **different** |
| alpha-007 PLA Basic Light Blue | blue, near sky blue (243) | sky blue, near blue (236) | sky blue, near blue (223) |
| alpha-008 PLA Basic Green | green (156) | green (153) | green (140) |
| alpha-009 PLA MT Lemon | yellow-orange (81), **different** | yellow-orange (76), **different** | yellow-orange (78), **different** |
| alpha-010 ePLA Matte Peach Pink | brown (23, 0.62), **different** | tan, near pink (35, 0.68) | tan (41, 0.66) |
| alpha-011 Peach Pink | orange (42, 0.76) | orange (44, 0.84) | orange (51, 0.83) |
| alpha-012 Tropical Turquoise | sky blue (233) | sky blue (222) | sky blue (216) |
| alpha-013 PLA Orange | orange (50) | orange (49) | orange (53) |

Accepted names: Grey accepts gray; Brown accepts brown; both purples accept purple; Red accepts red; Light Blue accepts blue or sky blue; Green accepts green; Lemon accepts yellow; both Peach Pinks accept pink, orange or tan; Tropical Turquoise accepts teal or sky blue; Orange accepts orange.

| Method | Same | Borderline | Different |
| --- | ---: | ---: | ---: |
| Phone as taken | 10 | 0 | 3 |
| Gray gain | 11 | 0 | 2 |
| Full card fit, linear | 9 | 0 | 4 |
| Full card fit, smooth | 8 | 2 | 3 |
| Full card fit, shading | 9 | 0 | 4 |
| Full card fit, root | 9 | 0 | 4 |
| Full card fit, production | 9 | 1 | 3 |

- **Brown reads orange everywhere.** At lightness 0.69 to 0.72 it is well above the 0.62 where this rule starts calling an orange hue brown, and in the photo it looks like a light terracotta. Whether the filament is a light brown or the photo is too bright cannot be settled from this data.
- **Lemon reads yellow-orange everywhere** (hue 76 to 81; this rule's yellow starts at 88). The catalog's "Sunflower Yellow" colours fall in the same band, so this is a neighbouring name rather than a different family.
- **Gray curve was refused for 12 of the 13 spool photos** because the gray patches were out of order. See the glare section.
- **Lightness is not repeatable.** alpha-005 is the planned repeat of alpha-001. Its lightness is 0.35 against 0.50 as taken, and 0.40 against 0.54 after gray gain. Gray gain does not close the gap.

### Card colour patches predicted without being used

Each of the card's 12 colour patches, in each of the 29 photos, named after correction and compared with the name of its published value. The gray methods never use these patches. The full-card matrix is refitted without the patch being checked.

| Method | Checks | Same name | Borderline | Different | Mean hue error | Mean lightness error (absolute) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Phone as taken | 348 | 207 | 81 | 60 | 11.4 | 0.071 |
| Gray gain | 348 | 256 | 59 | 33 | 11.1 | 0.039 |
| Gray curve | 204 | 112 | 49 | 43 | 16.5 | 0.039 |
| Full card, patch left out | 348 | 265 | 55 | 28 | 9.2 | 0.046 |

On the card's own colours the full-card fit is slightly ahead (28 different names against 33). On plastic it is far behind. The two results together say the card fit helps card ink and does not carry over to plastic.

Where the different names fall:

| Card patch (name of its published value) | Phone as taken | Gray gain | Full card, patch left out |
| --- | ---: | ---: | ---: |
| Cyan (sky blue) | 24 of 29, named blue | 15 of 29, named blue | 2 of 29 |
| Magenta (magenta) | 2 of 29 | 13 of 29, named pink | 13 of 29, named pink |
| Yellow (yellow) | 1 of 29 | 0 of 29 | 10 of 29, named yellow-orange |
| CIE TSC 02 (orange) | 18 of 29, mostly brown | 1 of 29 | 1 of 29 |
| CIE TSC 10 (tan) | 8 of 29 | 0 of 29 | 0 of 29 |
| Blue (blue) | 2 of 29 | 2 of 29 | 0 of 29 |
| Red, Green, CIE TSC 01, 06, 08, 09 | 0 to 2 each | 0 to 1 each | 0 to 1 each |

- Gray gain repairs the patches the untouched photo gets wrong through darkness, chiefly the orange patch read as brown in 17 photos.
- Gray gain's Magenta misses are all lightness: the patch comes out too light and crosses from magenta to pink.
- Gray gain's Cyan misses are the blue-side disagreement described next.

### The card and the plastic disagree about blue

Signed hue offset, phone as taken. Positive means the photo shows the colour further toward purple than its accepted value.

| Photo | Card Cyan | Card CIE TSC 06 | Card Blue | Plastic swatches in the same photo |
| --- | ---: | ---: | ---: | --- |
| swatches-2 | +38 | +39 | +28 | Purple 10700: -11 |
| swatches-4 | +37 | +36 | +30 | Cyan 10603: +7 |
| swatches-5 | +40 | +40 | +27 | Lilac Purple 11700: -7; Purple 10700: -2; Lavender 40701: +2 |

Over all 29 photos the card's Cyan averages +34 (range +21 to +40), Blue +34 and CIE TSC 06 +22. Gray gain barely moves these (+31, +31, +18).

So in one photo, under one light, the card says "everything blue is 30 to 40 degrees too purple" and the plastic says "blue and purple are about right". A correction fitted to the card obeys the card. That is the size and direction of the purple failure: the full card fit leaves the plastic purples 34 to 44 degrees on the blue side of their known hue, and the blue swatch 21 degrees on the green side of its own.

The cause of the disagreement is not isolated. Candidates:

- **JPEG range.** The card's published Cyan lies outside what an sRGB JPEG can hold. Clipping it into range alone moves its hue from 213 to 230, about half of the offset.
- **Phone rendering** that shifts greenish blues toward blue.
- **Card ink and filament plastic responding differently in the camera** under the same light.

It is not only a JPEG effect. The saved RAW full-card fits, named by the same rule, also turn the plastic purples blue:

| RAW case | Known or label | Linear | Smooth | Shading |
| --- | --- | --- | --- | --- |
| swatches-5 Lilac Purple | purple (302) | blue (272) | blue, near purple (276) | blue (272) |
| swatches-5 Purple 10700 | purple (289) | blue (261) | blue (264) | blue (262) |
| swatches-5 Lavender | purple (296) | blue, near purple (275) | purple, near blue (280) | blue, near purple (276) |
| alpha-003 Lavender Purple | label: purple | blue (256) | blue (254) | blue (262) |
| alpha-006 Purple | label: purple | purple, near blue (279) | purple (285) | purple (283) |

This refines the [second-opinion review](second-opinion-review-2026-11-08.md). The card does lack purple patches, but the fit was not merely guessing in an empty region: its blue-side patches were actively telling it to rotate blue hues, and plastic does not need that rotation.

### Glare on the gray row in every spool photo

Brightness of the Black patch divided by the Gray 50 patch (linear values, averaged over channels). The published values imply about 0.21.

| Photos | Black relative to Gray 50 | Gray patches in order |
| --- | ---: | --- |
| 13 spool photos (alpha-001 to 013) | 0.81 to 1.47 | no in 12; barely in alpha-001 |
| 5 swatch photos | 0.06 to 0.11 | yes |
| 10 older photos | 0.04 to 0.13 | yes |
| station-card | 0.08 | yes |

In the spool photos the Black patch is as bright as mid-gray, and often brighter. The saved review images show a sheen across the card's top row. This contaminates every card-based correction in those 13 photos, including gray gain, whose multipliers there (0.9 to 1.6) lean on the white and light gray patches. The earlier glare gate looked for unevenness within a patch and did not catch an even sheen.

A simple gate follows for any later capture: refuse a photo whose gray patches are not in white-to-black order with the Black patch far darker than Gray 50. All 13 spool photos would have been refused.

### Older winding photos

Five older winding photos have no label or target. Gray gain names them red, gray, black, purple and red; the full card fit names the purple one blue (hue 250). Details are in the private output.

## Limits

- **Development data.** These photos have been used repeatedly, and the swatch hues were known before the name rule was written. Nothing here is unseen validation.
- **Small and narrow.** Nine swatch readings, eight identities, five photos. No verified green, lime, olive, brown, red or orange plastic. Pink against red, and lime, yellow, green and olive, remain untested on plastic.
- **The name rule is one person's reading** of catalog and web colour names. It has not been checked against how people, or Shannon, name colours.
- **Lightness is the weak part.** Gray gain overshoots mid-tones, the Magenta patch crosses into pink in 13 of 29 photos, and the repeated grey spool differs by 0.14. Names that depend on lightness (brown against orange, olive against yellow, pink against red) are not supported by this evidence.
- **Gray curve is not usable as written.** It was refused in 12 photos and did worse than gray gain where it ran.
- **JPEG only.** Gray-only correction needs a colour matrix to mean anything on RAW sensor values. Rendering the saved DNGs with the phone's own factory matrix and then applying gray gain was not done.
- **Spool labels are not truth.** They are the maker's words.

## If this is resumed

1. Do not fit colour from the card's colour patches when the subject is plastic. Use the gray patches for brightness and tint only, and keep the phone's colour.
2. Add the gray-order gate above, and fix the glare on the card before trusting any lightness.
3. Check hue against plastic, not card ink: the numbered Bambu swatches, flat and facing the same way as the spool.
4. Judge by name and hue, in Oklab rather than CIELAB.
5. Next step needing no photos: render the saved DNGs with the factory matrix, apply gray gain, and name the result. That tests whether the finding holds outside the phone's JPEG rendering.
6. A later capture would be justified by one specific gap: no saved spool photo has a glare-free gray row, so brown against orange and lightness repeatability cannot be tested on the saved data.

## Reproduction

```powershell
& "$env:LOCALAPPDATA\SpoolLabeler\raw-tools-venv\Scripts\python.exe" research/color-recovery/tools/rescore_gray_only.py `
  --results "$env:LOCALAPPDATA\SpoolLabeler\analysis\reference-recovery-2026-11-07\results.json" `
  --output-directory "$env:LOCALAPPDATA\SpoolLabeler\analysis\gray-only-rescore-2026-11-09"
```

Private output: `rescore.json` (every reading, name, hue, lightness, verdict, and the hashes of the input and the script) and `rescore-tables.md` (the full tables, including hex values and the older windings).

Validation: `test_gray_rescore.py`, 8 tests, all pass. They check that catalog colours receive their own names, the blue and purple hue separation, the boundary flag, both gray corrections, and that per-channel correction commutes with the channel median. The 13 errors in the older test files are the known missing-layout problem described in the [archive README](README.md), not new failures. Unlike the older scripts, this one carries the 18 card values itself and runs from the current folder layout.

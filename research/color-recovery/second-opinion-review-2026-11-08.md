# Second-opinion review of the color-recovery work: November 8, 2026

A read-only review of the saved notes and numbers, done at the user's request after a new AI took over the project. No new photos, experiments or app changes. The decision to keep this research paused stands; this note records why the work failed and what to do differently if it is ever resumed.

## What the user was asking for

1. Photograph a spool next to the DKC-Pro calibration card.
2. Use the card, whose published values are trusted, to measure how the camera and light distort color.
3. Turn that into a correction and apply it to the filament.
4. Check the corrected colors against the numbered Bambu printed plastic swatches, whose values come from Bambu's color-code file (`filaments_color_codes.json`).

The goal was the right **name** (blue versus purple, sky blue versus sea green, lime versus olive), not an exact hex code. That method is sound and is the standard way to use a calibration card. The previous AI did eventually run it (November 7 benchmark), but also mixed in card self-checks, dropped card patches early on, and reported average Delta E instead of names, which made it hard to see what was happening.

## Main finding: the card has no purple patches

Placing the card's 18 published Lab values on the CIELAB hue wheel:

| Card patch | Hue | Chroma | Lightness |
| --- | ---: | ---: | ---: |
| Cyan | 226 | 59 | 57 |
| Blue | 263 | 25 | 18 |
| *(no patches)* | | | |
| CIE TSC 08 | 343 | 49 | 52 |
| Magenta | 357 | 60 | 49 |

The only blue is very dark and dull, and nothing sits between hue 263 and 343. The Bambu purples all fall in that gap: Purple 10700 at 305, Lilac 11700 at 307, Lavender 40701 at 308. Pure screen blue is also at 306, so blue and purple are very close together there and a small error flips the name. The correction had no information in that region and guessed; every guess moved purple toward blue.

## Judged by name (the user's actual goal)

From the fixed-target audit (HSV hue in degrees: about 240 is blue, 255 and up violet/purple, around 205 sky blue):

| Numbered swatch | Known | Photo as taken | After card correction |
| --- | ---: | ---: | ---: |
| 10700 Purple (photo A) | 254 | 237 (borderline blue) | 214 (blue) |
| 10700 Purple (photo B) | 254 | 250 | 223 (blue) |
| 40701 Lavender | 262 | 263 | 233 (blue) |
| 11700 Lilac Purple | 263 | 257 | 230 (blue) |
| Pink, Sakura Pink, Gray, Cyan, Yellow | | right family | right family |

The uncorrected photo got about 8 of 9 names right. The correction turned all four purple readings blue, which is exactly the distinction that mattered most. The swatch-assisted test supports the coverage explanation: adding other known Bambu purples from the same photo as extra reference points improved the purples (Lavender `#7843B4` against a known `#7248BD`). They filled the hole in the card. This rests on a handful of swatches, so it is the best explanation rather than a proven one.

## Other contributing problems

- **The photos themselves were inconsistent.** Even on RAW, the correction could not predict the card's own patches better than 13 to 17 Delta E on average, and yellow and cyan, which the card does cover, failed in every photo. With the card trusted, that points to the capture: uneven lighting, reflections, mixed light sources. A card with purple patches would not have fixed this.
- **The card's color convention was never confirmed.** The DKC-Pro guide lists its Lab values without an illuminant and says "See our website for colorimetry data"; this was never followed up. The work assumed D65. If DGK used D50, as print charts usually do, cyan shifts about 8 Delta E and yellow about 5 (the two worst patches); grays do not move. It is a real contributor, but too small to explain the failure alone.
- **Card patches were dropped in the early app correction.** Yellow and cyan were removed as "disagreeing" in four of five lighting photos, which treats the trusted card as suspect. The November 7 benchmark used all 18.
- **The shading-aware method let each patch's brightness float freely**, discarding the card's lightness values.

## Gray card versus color card, and lighting

- A gray card corrects the overall tint of the light (one shift for every color). That was the user's original idea and it is sound. The audit's gray-only correction scored about the same as the uncorrected photo (14.81 versus 13.96 mean Delta E), and far better than the full 18-patch correction (24.33). It was not recorded by name.
- A multi-color card corrects how individual colors respond to the light. Lights missing parts of the spectrum (cheap LEDs especially) shift some colors, purples in particular, differently from gray. A card only helps for colors it contains.
- The bigger lever is the light: one even, daylight-type, high-CRI light (around 5000 to 6500 K) without glare. Under that, a gray card or the phone's own white balance is probably enough to tell blue from purple.

## Flash (if this is ever revisited)

- **A single flash helps.** It is the same light every time, it overpowers room light up close, and phones are tuned for their own flash.
- **Watch the drawbacks.** The flash fires from beside the lens, which is the worst angle for glare on shiny filament and a glossy card; tilt the spool and card slightly away from the camera. Keep the card and spool at the same distance from the phone, because closer objects come out brighter. It is still an LED with spectral gaps, though consistent ones.
- **Multiple flash intensities add no color information.** Same spectrum, only brighter or dimmer; they help exposure only, and phones do not control flash strength precisely.
- **A flash/no-flash pair does add information.** Take one shot with flash and one without, without moving; subtracting them leaves only the flash's light, a known source in any room. Best done with RAW files, because the phone's automatic adjustments differ between the two shots.

## If resumed: first steps

1. Confirm the card's illuminant (ask DGK or check their colorimetry data).
2. Never drop card patches for disagreeing with the model.
3. Use a reference with purple coverage: a chart that has purple and purplish-blue patches, or the numbered Bambu purple swatches in every photo as extra reference points.
4. Control the light: flash at a slight angle (ideally with a no-flash partner shot), or one even high-CRI light.
5. Check that the card predicts its own patches well before testing anything on filament.
6. Judge results by name agreement on the numbered swatches, not by average Delta E.

Reading the printed label, as the app now does, remains simpler and reliable.

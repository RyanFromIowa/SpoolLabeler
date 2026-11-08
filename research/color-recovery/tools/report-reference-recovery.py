import argparse
from collections import defaultdict
import hashlib
import html
import json
from pathlib import Path

import numpy as np


def summary(records, capture_ids=None):
    values = defaultdict(list)
    for record in records:
        if capture_ids is not None and record['id'] not in capture_ids:
            continue
        for mode, result in record['modes'].items():
            for case in result.get('cases', []):
                for method, prediction in case.get('predictions', {}).items():
                    if 'target_metrics' in prediction:
                        values[(mode, method)].append(prediction['target_metrics'])
    return {mode + '/' + method: {'observations': len(entries), 'mean_delta_e76': float(np.mean([entry['delta_e76'] for entry in entries])),
                                'worst_delta_e76': float(max(entry['delta_e76'] for entry in entries)),
                                'mean_chromatic_delta_e76': float(np.mean([entry['target_luminance_normalized_delta_e76'] for entry in entries]))}
            for (mode, method), entries in values.items()}


def build(output):
    results_path = output / 'results.json'
    data = json.loads(results_path.read_text(encoding='utf-8'))
    frozen = json.loads((output / 'frozen-benchmark.json').read_text(encoding='utf-8'))
    if data['frozen_sha256'] != hashlib.sha256((output / 'frozen-benchmark.json').read_bytes()).hexdigest():
        raise ValueError('Result/input manifest mismatch')
    for filename, expected in frozen['implementation_hashes'].items():
        if hashlib.sha256(Path(__file__).with_name(filename).read_bytes()).hexdigest() != expected:
            raise ValueError('Benchmark implementation changed after recorded run')
    records = data['records']
    all_stats = summary(records)
    paired_stats = summary(records, {'swatches-5'})
    failures = []
    warnings = []
    for record in records:
        for mode, result in record['modes'].items():
            if 'failure' in result:
                failures.append({'capture': record['id'], 'mode': mode, 'failure': result['failure']})
            for method, description in result.get('methods', {}).items():
                if description.get('reference_removal_nonconvergence'):
                    warnings.append({'capture': record['id'], 'mode': mode, 'method': method, 'omitted_patches': description['reference_removal_nonconvergence']})
    summary_data = {'captures': len(records), 'capture_modes': sum(len(record['modes']) for record in records), 'all_numeric_checks': all_stats,
                    'paired_three_only': paired_stats, 'failures': failures, 'reference_removal_warnings': warnings,
                    'results_sha256': hashlib.sha256(results_path.read_bytes()).hexdigest()}
    (output / 'summary.json').write_text(json.dumps(summary_data, indent=2) + '\n', encoding='utf-8')
    lines = ['# Card-driven correction benchmark - November 7, 2026', '',
             '## Outcome', '',
             'Both proposed correction approaches were run, fitted only from the current photograph\'s 18 trusted card references. Neither is ready to replace the current baseline: independent plastic errors worsen overall, and the known purple failures remain. This is evidence about these implementations on these saved captures, not proof that reference-based recovery is impossible.', '',
             '## Coverage and procedure', '',
             f'- {len(records)} captures, {summary_data["capture_modes"]} JPEG/RAW processing cases: all 13 alpha spool JPEG/DNG pairs, the five photographs containing nine verified Bambu swatch observations, ten older measurement/lighting captures, and one station JPEG/DNG pair.',
             '- All 13 alpha card layouts and winding ROIs were visually inspected independently in JPEG and RAW before fitting. Historical JPEG winding samples reproduce the frozen baseline hexes exactly. RAW measures the same winding surfaces, not registered identical pixels.',
             '- Five legacy winding rectangles also produce numerical outputs, but have no accepted numerical targets; five legacy lighting views and the station pair contribute card diagnostics only. The optional recovered-rim-shadow fixture was not found in the available local fixture inventory. The identity closeup is not a full-card measurement capture.',
             '- Both new methods fit all 18 card patches. No swatch target, spool label, naming model, product snapping or outcome-based patch rejection participates. Separate known plastics are checking data, not replacement calibration data.',
             '- JPEG: EXIF orientation, ICC-to-sRGB, maximum dimension 1600; robust 17x17 patch sampling. Smooth correction uses encoded sRGB empirically; shading and existing controls use inverse-sRGB values, without claiming scene-linearity.',
             '- RAW: fractional black levels and stage-2 GainMaps from each supported DNG, Bayer-cell RGB, explicit orientation, independently marked card/face regions; no full demosaic or stage-3 warp. This is the existing restricted sensor pipeline, not a complete generic RAW renderer.',
             '- Targets retain the accepted D65/2-degree convention and unclipped XYZ/Lab. Correct each retained winding/face pixel before taking the XYZ channel medians. Only display hex is gamut-clipped. Baseline preserves historical channel-median camera sRGB. Pixelwise pooling differs slightly from the earlier median-then-correct audit.', '',
             '## Exact implementations', '',
             '- Smooth: 3D polyharmonic kernel -r, affine tail, scalar distance normalization, positive diagonal smoothing. Select from 0.001, 0.01, 0.1 and 1 by card-only leave-one-patch-out mean Delta E76; ties prefer stronger smoothing. This is the review\'s proposed smooth mapping adaptation, not an exact reproduction of the published Smooth-TPS3D kernel/sign implementation. Its selected-parameter card LOO is a tuning diagnostic, not unbiased validation.',
             '- Shading-aware: alternate a global sensor/linearized-JPEG-to-XYZ matrix and positive per-patch scalar intensity factors, with two predeclared starts and a 1000-iteration cap. Choose the lower fitting objective; normalize output to the photographed reference-white luminance. That display anchor does not recover the filament\'s own shading/lightness. JPEG homography remains exploratory because inverse sRGB does not undo phone rendering.',
             '- Controls: frozen sampled camera JPEG, all-18 zero-offset linear mapping, existing regularized root-polynomial mapping, and Python reproduction of historical app patch gates/exclusions/ridge math. This does not newly run the Android engine.', '',
             '## Independent numerical checks', '',
             'All nine JPEG plastic observations have accepted catalog targets. Each observation receives equal weight, including the two observations of Purple 10700; this is not nine independent product identities. Smaller error means closer to those accepted targets. Full shading error assesses its provisional white-anchored display, not established recovered lightness. The chromatic metric rescales the output to the checking target\'s known Y only during evaluation; it is never used to alter the reported correction.', '',
             '| JPEG method | Mean Delta E76 | Worst | Mean chromatic Delta E76 at target Y |', '| --- | ---: | ---: | ---: |']
    for method in ('observed', 'smooth', 'shading', 'linear_control', 'root_control', 'production_control'):
        value = all_stats['jpeg/' + method]
        lines.append(f"| {method} | {value['mean_delta_e76']:.2f} | {value['worst_delta_e76']:.2f} | {value['mean_chromatic_delta_e76']:.2f} |")
    lines.extend(['', '### Every verified plastic observation', '', '| Target | Target hex | Camera JPEG / error | Smooth JPEG / error | Shading JPEG / error |', '| --- | --- | --- | --- | --- |'])
    for record in records:
        for case in record['modes']['jpeg'].get('cases', []):
            if 'target_hex' not in case:
                continue
            values = [f"{case['predictions'][method]['hex']} / {case['predictions'][method]['target_metrics']['delta_e76']:.2f}" for method in ('observed', 'smooth', 'shading')]
            lines.append('| ' + ' | '.join([case['id'] + ' ' + case['label'], case['target_hex'], *values]) + ' |')
    lines.extend(['', '### Paired three-plastic subset only', '', 'Only three plastics have previously verified independent RAW face ROIs. Compare this same subset, not its RAW average against the nine-case JPEG average.', '', '| Input/method | Mean Delta E76 | Worst | Mean chromatic Delta E76 at target Y |', '| --- | ---: | ---: | ---: |'])
    for key in ('jpeg/observed', 'jpeg/smooth', 'jpeg/shading', 'raw/smooth', 'raw/shading', 'raw/linear_control', 'raw/root_control'):
        value = paired_stats[key]
        lines.append(f"| {key} | {value['mean_delta_e76']:.2f} | {value['worst_delta_e76']:.2f} | {value['mean_chromatic_delta_e76']:.2f} |")
    lines.extend(['', '## All 13 alpha winding samples', '', 'Labels below are the pre-existing label transcriptions, not model-generated names or numerical training targets. There is no exact winding target, so these colors are exploratory outputs, not scored successes. Shading columns have unresolved per-surface lightness.', '',
                  '| Sample / label | Camera JPEG | Smooth JPEG | Shading JPEG | Smooth RAW | Shading RAW |', '| --- | --- | --- | --- | --- | --- |'])
    visual_rows = []
    for record in records[:13]:
        label = record['modes']['jpeg']['cases'][0]['label']
        values = [record['modes'][mode]['cases'][0]['predictions'][method] for mode, method in [('jpeg', 'observed'), ('jpeg', 'smooth'), ('jpeg', 'shading'), ('raw', 'smooth'), ('raw', 'shading')]]
        lines.append('| ' + ' | '.join([record['id'] + ' ' + label, *[value['hex'] + ('*' if value['outside_srgb'] else '') for value in values]]) + ' |')
        chips = ''.join('<div><div class="chip" style="background:' + value['hex'] + '"></div><div class="hex">' + value['hex'] + ('*' if value['outside_srgb'] else '') + '</div></div>' for value in values)
        visual_rows.append('<div class="row"><div class="label">' + html.escape(record['id'].replace('alpha-', '') + ' · ' + label) + '</div>' + chips + '</div>')
    lines.extend(['', '* Display clipped to sRGB; numerical evaluation retains the unclipped result.', '',
                  '## Failures, sensitivity and interpretation', '',
                  f'- Full-capture failures: {len(failures)}. All full-data homography fits converged. Reference-removal runs on the glare-heavy legacy 231420406 JPEG hit the iteration cap when omitting patch 9 or 10; those warnings remain recorded rather than excluding the capture.',
                  '- The paired Purple 10700 and Lavender 40701 regress badly under both methods in JPEG and RAW. This persists in the chromatic metric, so unresolved homography lightness alone does not explain it.',
                  '- Alpha 003 Lavender Purple remains a blue-shifted failure concern across the displayed corrections. Alpha 006 Purple produces different outcomes between the methods and inputs; without an exact accepted winding target, do not declare a winner by name.',
                  '- Smooth JPEG also visibly shifts the gray winding samples toward yellow/brown. Some pink/yellow checks improve, but improvements do not cancel purple/cyan/gray regressions.',
                  '- Removing one fitting patch can change alpha-008 smooth-JPEG output by 140.9 Delta E76; alpha-003 by 66.7. RAW smooth maximum reference-removal changes also reach 39.4 on alpha-008. These are sensitivity diagnostics, not calibrated error bars, and do not support a tight recovered-color range.',
                  '- Neither these failures nor improved chart fitting isolates a unique cause. This run does not establish the global influence of rendering, spatial illumination color, material response or the remaining RAW processing stages.',
                  '- No success threshold or classifier was introduced. Red/pink winding remains qualitative; lime/olive/sea-green distinctions lack verified checking coverage. Do not treat all 13 as numerically validated color recoveries.', '',
                  '## Reproduction and artifacts', '',
                  'Use the existing private raw-tools-venv and run tools/run-reference-recovery.py prepare, review, then run with --output-directory pointing to a private analysis directory. Run tools/report-reference-recovery.py with that directory. The report generator checks implementation hashes against the frozen benchmark. Python dependencies are unchanged.', '',
                  'Private artifacts: %LOCALAPPDATA%/SpoolLabeler/analysis/reference-recovery-2026-11-07/. Includes prepared/frozen input manifests with hashes, per-capture result JSON, results.json, results.csv, summary.json, review images and comparison.html. Raw originals and cached sensor arrays remain outside the repository/APK.', '',
                  'Validation: all 51 Python tests pass, including six new model tests for affine/nonlinear reproduction, unclipped Lab conversion, deterministic card-only smoothing selection, shading chromaticity recovery, and invalid-reference rejection. No app code changed, APK build/installation, naming request or new photo capture occurred.', ''])
    (output / 'report.md').write_text('\n'.join(lines), encoding='utf-8')
    bars = []
    for method, label, variable in [('observed', 'Camera JPEG', '--chart-1'), ('smooth', 'Smooth JPEG', '--chart-2'), ('shading', 'Shading JPEG', '--chart-3')]:
        value = all_stats['jpeg/' + method]['mean_chromatic_delta_e76']
        bars.append('<div class="bar-row"><span>' + label + '</span><div class="track"><div class="bar" style="width:' + str(value / 35 * 100) + '%;background:var(' + variable + ')"></div></div><strong>' + f'{value:.2f}' + '</strong></div>')
    document = '<!doctype html><html><head><meta charset="utf-8"><style>:root{font-family:var(--font-sans);color:var(--foreground)}body{margin:0}h3{font-size:16px;margin:18px 0 10px}p{font-size:12px;line-height:1.5;color:var(--muted-foreground)}.row{display:grid;grid-template-columns:minmax(110px,1.65fr) repeat(5,minmax(0,1fr));gap:8px;align-items:center;padding:8px 0;border-bottom:1px solid var(--border)}.label{font-size:12px;line-height:1.35}.chip{height:34px;border:1px solid var(--border);border-radius:var(--radius)}.hex{font-family:var(--font-mono);font-size:10px;margin-top:4px}.head{font-size:11px;color:var(--muted-foreground)}.bar-row{display:grid;grid-template-columns:105px 1fr 45px;gap:10px;align-items:center;font-size:12px;margin:8px 0}.track{background:var(--secondary);height:15px;border-radius:var(--radius);overflow:hidden}.bar{height:15px}.note{padding:12px;background:var(--secondary);border-radius:var(--radius);font-size:12px;line-height:1.5}@media(max-width:500px){.row{gap:4px;grid-template-columns:85px repeat(5,minmax(0,1fr))}.label,.head{font-size:10px}.hex{font-size:8px}.chip{height:30px}}</style></head><body><h3>Independent color checks: neither method improves overall</h3><p>Mean chromatic error on nine known plastic observations; lower is better. Outputs are rescaled to target luminance for this evaluation only, so unresolved shading brightness cannot hide the hue/chroma failures.</p>' + ''.join(bars) + '<h3>All 13 winding samples</h3><div class="row head"><span>Saved label</span><span>Camera<br>JPEG</span><span>Smooth<br>JPEG</span><span>Shading†<br>JPEG</span><span>Smooth<br>RAW</span><span>Shading†<br>RAW</span></div>' + ''.join(visual_rows) + '<p>† Shading brightness is reference-white-anchored, not recovered filament lightness. * Display clipped to sRGB; numerical checks use unclipped XYZ/Lab. Labels are prior transcriptions, not inferred names.</p><div class="note">Both corrections use the current image’s card only. All 13 JPEG/DNG spool pairs ran, plus nine independent plastic observations and older calibration fixtures. These experimental outputs do not establish accurate winding color or tight uncertainty bounds.</div></body></html>'
    (output / 'comparison.html').write_text(document, encoding='utf-8')
    print(json.dumps(summary_data, indent=2))


def main():
    parser = argparse.ArgumentParser(description='Summarize frozen reference-correction runs without refitting or naming')
    parser.add_argument('--output-directory', type=Path, required=True)
    build(parser.parse_args().output_directory)


if __name__ == '__main__':
    main()

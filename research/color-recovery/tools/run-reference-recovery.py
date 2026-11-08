import argparse
import csv
import hashlib
import importlib.util
import json
import os
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

from color_recovery_models import RGB_TO_XYZ, ShadingCorrection, SmoothCorrection, lab_to_xyz, select_smoothing, xyz_to_lab


def load_module(name, filename):
    specification = importlib.util.spec_from_file_location(name, Path(__file__).with_name(filename))
    module = importlib.util.module_from_spec(specification)
    specification.loader.exec_module(module)
    return module


families = load_module('families', 'compare-color-families.py')
audit = families.audit
card = audit.card


def write_json(path, value):
    Path(path).write_text(json.dumps(value, indent=2, allow_nan=False) + '\n', encoding='utf-8')


def digest(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def raw_image(path, cache):
    cached = cache / (Path(path).stem + '.npz')
    if cached.exists():
        metadata = json.loads(cached.with_suffix('.json').read_text(encoding='utf-8'))
        if metadata['source_sha256'] != digest(path):
            raise ValueError('Cached RAW samples do not match original DNG')
    if not cached.exists():
        import rawpy
        from dng_shading import shading_inputs
        decoder = load_module('decoder', 'inspect-raw-capture.py')
        with rawpy.imread(str(path)) as raw:
            black, gains, metadata = shading_inputs(Path(path), raw.raw_image_visible.shape, raw.raw_colors_visible)
            white = list(raw.camera_white_level_per_channel or [raw.white_level] * len(black))
            rgb, floor, saturation = decoder.sensor_rgb(raw.raw_image_visible, raw.raw_colors_visible, black, white, raw.color_desc.decode('ascii').rstrip('\0'), gains)
            if raw.sizes.flip not in (0, 3, 5, 6):
                raise ValueError('Unsupported sensor orientation')
            rotations = {0: 0, 3: 2, 5: 1, 6: -1}[raw.sizes.flip]
        np.savez_compressed(cached, rgb=np.rot90(rgb, rotations).astype('float32'), floor=np.rot90(floor, rotations).astype('float32'), saturation=np.rot90(saturation, rotations).astype('float32'))
        write_json(cached.with_suffix('.json'), {'source_sha256': digest(path), 'rotations_ccw': rotations, 'processing': 'fractional black and stage-2 GainMaps; Bayer-cell average; no stage-3 warp', 'gainmap_metadata': metadata})
    with np.load(cached) as arrays:
        return {key: arrays[key].astype(float) for key in arrays.files}


def preview(image, label, path):
    display = np.clip(image, 0, 1)
    picture = Image.fromarray(np.floor(display * 255 + .5).astype('uint8'))
    picture.thumbnail((600, 800))
    drawing = ImageDraw.Draw(picture)
    for fraction in np.arange(.1, 1., .1):
        drawing.line((fraction * picture.width, 0, fraction * picture.width, picture.height), fill='#aaaaaa')
        drawing.line((0, fraction * picture.height, picture.width, fraction * picture.height), fill='#aaaaaa')
        drawing.text((fraction * picture.width + 2, 16), f'{fraction:.1f}', fill='white', stroke_width=1, stroke_fill='black')
        drawing.text((2, fraction * picture.height), f'{fraction:.1f}', fill='white', stroke_width=1, stroke_fill='black')
    drawing.text((4, 2), label, fill='white', stroke_width=1, stroke_fill='black')
    picture.save(path)
    return picture


def prepare(root, output):
    frozen = root / 'analysis/family-methods-2026-11-07/frozen-inputs.json'
    originals = json.loads(frozen.read_text(encoding='utf-8'))
    labels = json.loads(frozen.with_name('label-references.json').read_text(encoding='utf-8'))
    records = []
    cache = output / 'raw-cache'
    cache.mkdir(parents=True, exist_ok=True)
    reviews = output / 'reviews'
    reviews.mkdir(exist_ok=True)
    for sample in originals['samples']:
        number = sample['number']
        record = {'id': f'alpha-{number:03d}', 'jpeg': sample['path'], 'jpeg_sha256': sample['sha256'], 'jpeg_corners': None,
                  'cases': [{'id': f'winding-{number:03d}', 'roi': sample['roi'], 'baseline_hex': sample['hex'], 'label': next(item['label'] for item in labels if item['number'] == number)}]}
        image = audit.read_jpeg(Path(sample['path']))
        preview(image, record['id'] + ' JPEG', reviews / (record['id'] + '-jpeg.jpg'))
        raw_paths = list(Path(sample['path']).parent.glob('*.dng'))
        if len(raw_paths) != 1:
            raise ValueError('Expected one DNG per completed alpha sample')
        record.update(raw=str(raw_paths[0]), raw_sha256=digest(raw_paths[0]), raw_corners=None)
        try:
            arrays = raw_image(raw_paths[0], cache)
            sensor = np.clip(arrays['rgb'], 0, None)
            sensor = np.where(sensor <= .0031308, sensor * 12.92, 1.055 * sensor ** (1 / 2.4) - .055)
            preview(sensor, record['id'] + ' RAW preview, NOT calibrated', reviews / (record['id'] + '-raw.jpg'))
        except (ValueError, NotImplementedError) as error:
            record['raw_failure'] = str(error)
        records.append(record)
        print('Prepared', record['id'], flush=True)
    for filename in ('bambu-swatches.json', 'bambu-paired-swatches.json'):
        fixture = json.loads((Path(__file__).parent / 'fixtures' / filename).read_text(encoding='utf-8'))
        for entry in fixture['images']:
            path = root / ('swatch-fixtures' if filename == 'bambu-swatches.json' else 'raw-fixtures/swatches-pair') / entry['filename']
            record = {'id': 'swatches-' + str(len(records) - 12), 'jpeg': str(path), 'jpeg_sha256': digest(path), 'jpeg_corners': entry['card_corners'], 'cases': entry['swatches']}
            if filename == 'bambu-paired-swatches.json':
                manifest = json.loads((path.parent / 'paired-card-manifest.json').read_text())
                record.update(raw_sensor_npz=manifest['raw_sensor_npz'], raw_rotations=manifest['raw_rotate_quarter_turns_ccw'], raw_corners=manifest['raw_corners'])
            records.append(record)
    write_json(output / 'prepared-inputs.json', {'frozen_source_sha256': digest(frozen), 'records': records})
    for mode in ('jpeg', 'raw'):
        sheet = Image.new('RGB', (1800, 800 * 5), 'white')
        for index in range(13):
            path = reviews / f'alpha-{index + 1:03d}-{mode}.jpg'
            if path.exists():
                with Image.open(path) as picture:
                    sheet.paste(picture, ((index % 3) * 600, (index // 3) * 800))
        sheet.save(reviews / (mode + '-overview.jpg'), quality=92)


def legacy_records(root):
    records = []
    for directory, fixture in [('measurement-fixtures', 'measurement-fixtures.csv'), ('lighting-fixtures', 'lighting-fixtures.csv')]:
        path = Path(__file__).parents[1] / 'app/src/test/resources' / fixture
        with path.open(encoding='utf-8') as stream:
            for row in csv.DictReader(stream):
                image_path = root / directory / row['filename']
                record = {'id': 'legacy-' + row['filename'], 'jpeg': str(image_path), 'jpeg_corners': [[float(row[key + 'x']), float(row[key + 'y'])] for key in ('tl', 'tr', 'br', 'bl')], 'cases': []}
                if not image_path.exists():
                    record['argb'] = str(image_path) + '.argb'
                if 'sx' in row:
                    record['cases'] = [{'id': 'legacy-winding', 'roi': [float(row[key]) for key in ('sx', 'sy', 'ex', 'ey')], 'label': 'Legacy winding; no verified numeric target'}]
                records.append(record)
    manifest_path = root / 'raw-fixtures/station/shading/station-manifest.json'
    manifest = json.loads(manifest_path.read_text())
    records.append({'id': 'station-card', 'jpeg': manifest['jpeg'], 'jpeg_corners': manifest['jpeg_corners'], 'raw_sensor_npz': manifest['raw_sensor_npz'], 'raw_rotations': manifest['raw_rotate_quarter_turns_ccw'], 'raw_corners': manifest['raw_corners'], 'cases': []})
    return records


def review_regions(output):
    prepared = json.loads((output / 'prepared-inputs.json').read_text(encoding='utf-8'))
    regions = json.loads((Path(__file__).parent / 'fixtures/reference-recovery-regions.json').read_text(encoding='utf-8'))
    for mode in ('jpeg', 'raw'):
        sheet = Image.new('RGB', (1080, 5 * 250), 'white')
        winding_sheet = Image.new('RGB', (900, 5 * 145), 'white')
        for index, (record, region) in enumerate(zip(prepared['records'][:13], regions['samples'])):
            image = audit.read_jpeg(Path(record['jpeg'])) if mode == 'jpeg' else raw_image(record['raw'], output / 'raw-cache')['rgb']
            corners = np.asarray(region[mode + '_corners']) / regions['preview_size']
            transform = card.projection(corners)
            points = np.array([(horizontal / 359, vertical / 229) for vertical in range(230) for horizontal in range(360)])
            mapped = np.column_stack((points, np.ones(len(points)))) @ transform.T
            locations = np.floor(np.clip(mapped[:, :2] / mapped[:, 2:], 0, 1) * [image.shape[1] - 1, image.shape[0] - 1] + .5).astype(int)
            pixels = image[locations[:, 1], locations[:, 0]].reshape(230, 360, 3)
            if mode == 'raw':
                pixels = np.clip(pixels, 0, None) ** (1 / 2.2)
            picture = Image.fromarray(np.floor(np.clip(pixels, 0, 1) * 255 + .5).astype('uint8'))
            drawing = ImageDraw.Draw(picture)
            for patch in range(18):
                center = [.127 + patch % 6 * .157, [.35, .61, .84][patch // 6]]
                drawing.rectangle(((center[0] - .0375) * 360, (center[1] - .05) * 230, (center[0] + .0375) * 360, (center[1] + .05) * 230), outline='white', width=1)
                drawing.text((center[0] * 360, center[1] * 230), str(patch + 1), fill='white', stroke_width=1, stroke_fill='black')
            sheet.paste(picture, ((index % 3) * 360, (index // 3) * 250 + 20))
            ImageDraw.Draw(sheet).text(((index % 3) * 360 + 4, (index // 3) * 250 + 3), record['id'] + ' ' + mode, fill='black')
            bounds = record['cases'][0]['roi'] if mode == 'jpeg' else region['raw_roi']
            left, top, right, bottom = bounds
            crop = image[int(top * image.shape[0]):int(bottom * image.shape[0]), int(left * image.shape[1]):int(right * image.shape[1])]
            if mode == 'raw':
                crop = np.clip(crop, 0, None) ** (1 / 2.2)
            crop = Image.fromarray(np.floor(np.clip(crop, 0, 1) * 255 + .5).astype('uint8'))
            crop.thumbnail((280, 115))
            winding_sheet.paste(crop, ((index % 3) * 300, (index // 3) * 145 + 20))
            ImageDraw.Draw(winding_sheet).text(((index % 3) * 300, (index // 3) * 145 + 3), record['id'], fill='black')
        sheet.save(output / 'reviews' / (mode + '-numbered-card-review.jpg'), quality=95)
        winding_sheet.save(output / 'reviews' / (mode + '-winding-review.jpg'), quality=95)


def read_record(record):
    if 'argb' in record:
        values = np.fromfile(record['argb'], dtype='>u4')
        width, height = map(int, values[:2])
        pixels = values[2:].reshape(height, width)
        return np.stack(((pixels >> 16) & 255, (pixels >> 8) & 255, pixels & 255), axis=-1) / 255.
    return audit.read_jpeg(Path(record['jpeg']))


def result_color(xyz):
    xyz = np.asarray(xyz, dtype=float)
    if not np.isfinite(xyz).all():
        raise ValueError('Nonfinite corrected color')
    linear = xyz @ np.linalg.inv(RGB_TO_XYZ).T
    display = np.clip(linear, 0, 1)
    encoded = np.where(display <= .0031308, 12.92 * display, 1.055 * display ** (1 / 2.4) - .055)
    lab = xyz_to_lab(xyz[None])[0]
    return {'xyz': xyz.tolist(), 'lab': lab.tolist(), 'hex': families.encoded_hex(encoded), 'outside_srgb': bool(np.any(linear < 0) or np.any(linear > 1)),
            'hue_degrees': float(np.degrees(np.arctan2(lab[2], lab[1])) % 360), 'chroma': float(np.linalg.norm(lab[1:])), 'nonphysical_xyz': bool(np.any(xyz < 0))}


def target_metrics(prediction, target):
    predicted_xyz = np.asarray(prediction['xyz'])
    target_xyz = lab_to_xyz(np.asarray(target)[None])[0]
    predicted_lab = np.asarray(prediction['lab'])
    result = {'delta_e76': float(np.linalg.norm(predicted_lab - target)), 'delta_l': float(predicted_lab[0] - target[0])}
    if predicted_xyz[1] > 1e-12:
        normalized = xyz_to_lab((predicted_xyz * target_xyz[1] / predicted_xyz[1])[None])[0]
        result['target_luminance_normalized_delta_e76'] = float(np.linalg.norm(normalized - target))
    if predicted_xyz.sum() > 1e-12:
        result['xy_distance'] = float(np.linalg.norm(predicted_xyz[:2] / predicted_xyz.sum() - target_xyz[:2] / target_xyz.sum()))
    return result


def fit_methods(sources, targets, mode, readings):
    linear_sources = card.linearize(sources) if mode == 'jpeg' else sources
    fitted = {}
    failures = {}
    constructors = {'smooth': lambda: select_smoothing(sources, targets), 'shading': lambda: ShadingCorrection(linear_sources, targets)}
    for name, constructor in constructors.items():
        try:
            fitted[name] = constructor()
        except (ValueError, np.linalg.LinAlgError) as error:
            failures[name] = str(error)
    matrix = card.fit_matrix(linear_sources, targets)
    fitted['linear_control'] = lambda values: values @ matrix
    root_coefficients = audit.paired.fit_model(linear_sources, targets @ np.linalg.inv(RGB_TO_XYZ).T, 'root', .03)
    fitted['root_control'] = lambda values: (audit.paired.features(values, 'root') @ root_coefficients) @ RGB_TO_XYZ.T
    if mode == 'jpeg':
        usable = np.array([item['clipped_fraction'] <= .25 and item['spread'] <= .16 for item in readings])
        initial = np.flatnonzero(usable)
        if len(initial) >= 12 and np.sum(initial >= 6) >= 7:
            references = xyz_to_lab(targets)
            errors = card.held_out(linear_sources[initial], references[initial], .003)
            selected = audit.consistency_selection(initial, errors)
            production = card.fit_matrix(linear_sources[selected], (targets @ np.linalg.inv(RGB_TO_XYZ).T)[selected], .003)
            fitted['production_control'] = lambda values: (values @ production) @ RGB_TO_XYZ.T
        else:
            failures['production_control'] = 'Historical physical quality gates leave insufficient card coverage'
    return fitted, failures


def input_values(pixels, mode, method):
    return card.linearize(pixels) if mode == 'jpeg' and method != 'smooth' else pixels


def inspect_mode(record, mode, image, corners, output, arrays=None):
    names, references = card.read_references()
    targets = lab_to_xyz(references)
    if mode == 'jpeg':
        readings = audit.patch_data(image, corners)
    else:
        readings = card.patch_samples(image, corners, arrays['floor'], arrays['saturation'])
    sources = np.array([item['rgb'] for item in readings])
    methods, failures = fit_methods(sources, targets, mode, readings)
    result = {'card_readings': readings, 'failures': failures, 'methods': {}, 'cases': []}
    for name, method in methods.items():
        predicted = method(input_values(sources, mode, name))
        result['methods'][name] = {'diagnostics': getattr(method, 'diagnostics', {}), 'card_fit_delta_e76': np.linalg.norm(xyz_to_lab(predicted) - references, axis=1).tolist()}
        if name == 'shading':
            joint = predicted * np.asarray(method.diagnostics['intensity_factors'])[:, None]
            result['methods'][name]['card_joint_fit_delta_e76'] = np.linalg.norm(xyz_to_lab(joint) - references, axis=1).tolist()
    for case in record['cases']:
        bounds = case['roi'] if mode == 'jpeg' else case.get('raw_roi')
        if bounds is None:
            result['cases'].append({'id': case['id'], 'failure': 'No independently reviewed RAW ROI'})
            continue
        pixels = families.region_pixels(image, bounds)
        entry = {'id': case['id'], 'label': case.get('label', case.get('catalog_name', '')), 'roi': bounds, 'retained_pixels': len(pixels), 'predictions': {}}
        if 'hex' in case:
            entry.update(target_hex=case['hex'], target_lab=audit.target_lab(case['hex']).tolist())
        if mode == 'jpeg':
            entry['predictions']['observed'] = result_color(card.linearize(np.median(pixels, axis=0)) @ RGB_TO_XYZ.T)
            if 'baseline_hex' in case and entry['predictions']['observed']['hex'] != case['baseline_hex']:
                raise ValueError('Frozen baseline changed')
        for name, method in methods.items():
            corrected = method(input_values(pixels, mode, name))
            prediction = result_color(np.median(corrected, axis=0))
            prediction['pixel_lab_iqr'] = (np.quantile(xyz_to_lab(corrected), .75, axis=0) - np.quantile(xyz_to_lab(corrected), .25, axis=0)).tolist()
            if name == 'shading':
                prediction['lightness_unresolved'] = True
            if name == 'smooth':
                nearest = np.linalg.norm(np.median(pixels, axis=0) - sources, axis=1).min()
                prediction['nearest_fitting_reference_distance_over_source_scale'] = float(nearest / method.scale)
            entry['predictions'][name] = prediction
        if 'target_lab' in entry:
            for prediction in entry['predictions'].values():
                prediction['target_metrics'] = target_metrics(prediction, entry['target_lab'])
        if arrays is not None:
            height, width = image.shape[:2]
            left, top, right, bottom = bounds
            positions = np.array([(left + column / 40 * (right - left), top + row / 40 * (bottom - top)) for row in range(41) for column in range(41)])
            horizontal, vertical = np.floor(positions * [width - 1, height - 1] + .5).astype(int).T
            entry['sensor_floor'] = arrays['floor'][vertical, horizontal].mean(axis=0).tolist()
            entry['sensor_saturation'] = arrays['saturation'][vertical, horizontal].mean(axis=0).tolist()
        result['cases'].append(entry)
    for name in ('smooth', 'shading'):
        if name not in methods:
            continue
        omission_predictions = [[] for case in result['cases']]
        card_predictions = []
        incomplete = []
        for omitted in range(18):
            keep = np.arange(18) != omitted
            try:
                source_values = input_values(sources, mode, name)
                method = SmoothCorrection(source_values[keep], targets[keep], methods[name].diagnostics['smoothing']) if name == 'smooth' else ShadingCorrection(source_values[keep], targets[keep])
                card_predictions.append(method(source_values[omitted:omitted + 1])[0])
                if name == 'shading' and not method.diagnostics['converged']:
                    incomplete.append(omitted + 1)
                for index, case in enumerate(result['cases']):
                    if 'failure' not in case:
                        pixels = families.region_pixels(image, case['roi'])
                        omission_predictions[index].append(np.median(method(input_values(pixels, mode, name)), axis=0))
            except (ValueError, np.linalg.LinAlgError) as error:
                result['methods'][name].setdefault('reference_removal_failures', []).append({'patch': omitted + 1, 'error': str(error)})
        result['methods'][name]['reference_removal_nonconvergence'] = incomplete
        if len(card_predictions) == 18:
            predicted = np.asarray(card_predictions)
            if name == 'smooth':
                errors = np.linalg.norm(xyz_to_lab(predicted) - references, axis=1)
                note = 'Selected smoothing held fixed; tuning diagnostic, not unbiased validation'
            else:
                predicted = predicted * targets[:, 1:2] / np.maximum(predicted[:, 1:2], 1e-12)
                errors = np.linalg.norm(xyz_to_lab(predicted) - references, axis=1)
                note = 'Chromaticity check at known target luminance; not recovered lightness'
            result['methods'][name].update(card_loo_errors=errors.tolist(), card_loo_note=note)
        for case, predictions in zip(result['cases'], omission_predictions):
            if predictions:
                center = np.asarray(case['predictions'][name]['lab'])
                errors = np.linalg.norm(xyz_to_lab(np.asarray(predictions)) - center, axis=1)
                case['predictions'][name]['reference_removal_max_delta_e76'] = float(errors.max())
    try:
        card.review(image if mode == 'jpeg' else np.clip(image, 0, 1) ** (1 / 2.2), corners, record['id'] + ' ' + mode).save(output / 'reviews' / (record['id'] + '-' + mode + '-card.png'))
    except ValueError:
        result['review_warning'] = 'Full card border extends out of image; patch interiors sampled successfully'
    return result


def run(root, output):
    prepared_path = output / 'prepared-inputs.json'
    prepared = json.loads(prepared_path.read_text(encoding='utf-8'))
    regions_path = Path(__file__).parent / 'fixtures/reference-recovery-regions.json'
    regions = json.loads(regions_path.read_text(encoding='utf-8'))
    for record, region in zip(prepared['records'][:13], regions['samples']):
        if record['id'] != f"alpha-{region['number']:03d}":
            raise ValueError('Region/sample mismatch')
        for mode in ('jpeg', 'raw'):
            record[mode + '_corners'] = (np.asarray(region[mode + '_corners']) / regions['preview_size']).tolist()
        record['cases'][0]['raw_roi'] = region['raw_roi']
    records = prepared['records'] + legacy_records(root)
    for record in records:
        if 'argb' not in record:
            current_hash = digest(record['jpeg'])
            if record.get('jpeg_sha256', current_hash) != current_hash:
                raise ValueError('Original JPEG changed')
            record['jpeg_sha256'] = current_hash
        else:
            record['argb_sha256'] = digest(record['argb'])
        if 'raw_sensor_npz' in record:
            record['raw_sensor_npz_sha256'] = digest(record['raw_sensor_npz'])
    frozen = {'records': records, 'regions_sha256': digest(regions_path), 'prepared_sha256': digest(prepared_path), 'implementation_hashes': {name: digest(Path(__file__).with_name(name)) for name in ('run-reference-recovery.py', 'color_recovery_models.py')},
              'fitting': 'All 18 current-image card patches; no plastic targets or winding labels. No residual-based exclusion for either new method.',
              'smooth': '3D polyharmonic kernel -r, affine tail, normalized source distances, positive smoothing; adaptation, not exact Smooth-TPS3D reproduction',
              'shading': 'Positive per-patch scalar intensity and global XYZ transform, two ALS starts; reference-white display anchor only. JPEG inverse-sRGB use exploratory.',
              'limits': 'Development data, not unseen validation. Homography lightness unresolved. Reference removal is sensitivity, not calibrated uncertainty.'}
    write_json(output / 'frozen-benchmark.json', frozen)
    results = []
    for record in records:
        result = {'id': record['id'], 'modes': {}}
        for mode in ('jpeg', 'raw'):
            if mode == 'raw' and not any(key in record for key in ('raw', 'raw_sensor_npz')):
                continue
            print('Running', record['id'], mode, flush=True)
            try:
                arrays = None
                if mode == 'jpeg':
                    image = read_record(record)
                elif 'raw_sensor_npz' in record:
                    with np.load(record['raw_sensor_npz']) as archive:
                        arrays = {key: np.rot90(archive[key], record['raw_rotations']).astype(float) for key in ('rgb', 'floor', 'saturation')}
                    image = arrays['rgb']
                else:
                    if digest(record['raw']) != record['raw_sha256']:
                        raise ValueError('Original DNG changed')
                    arrays = raw_image(record['raw'], output / 'raw-cache')
                    image = arrays['rgb']
                result['modes'][mode] = inspect_mode(record, mode, image, record[mode + '_corners'], output, arrays)
            except (ValueError, np.linalg.LinAlgError) as error:
                result['modes'][mode] = {'failure': str(error)}
        results.append(result)
        write_json(output / (record['id'] + '-result.json'), result)
    write_json(output / 'results.json', {'frozen_sha256': digest(output / 'frozen-benchmark.json'), 'records': results})
    rows = []
    for record in results:
        for mode, data in record['modes'].items():
            for case in data.get('cases', []):
                for name, prediction in case.get('predictions', {}).items():
                    rows.append({'capture': record['id'], 'mode': mode, 'case': case['id'], 'label': case['label'], 'method': name, 'hex': prediction['hex'],
                                 'lightness': prediction['lab'][0], 'a': prediction['lab'][1], 'b': prediction['lab'][2], 'outside_srgb': prediction['outside_srgb'],
                                 'target_de76': prediction.get('target_metrics', {}).get('delta_e76'), 'target_chromatic_de76': prediction.get('target_metrics', {}).get('target_luminance_normalized_delta_e76'),
                                 'reference_removal_max_de76': prediction.get('reference_removal_max_delta_e76'), 'lightness_unresolved': name == 'shading'})
    with (output / 'results.csv').open('w', encoding='utf-8', newline='') as stream:
        writer = csv.DictWriter(stream, fieldnames=list(rows[0]))
        writer.writeheader()
        writer.writerows(rows)
    print('Completed', len(results), 'captures;', len(rows), 'case/method outputs', flush=True)


def main():
    parser = argparse.ArgumentParser(description='Offline card-driven correction benchmark; never trains on filament labels or catalog swatches')
    parser.add_argument('mode', choices=('prepare', 'review', 'run'))
    parser.add_argument('--root', type=Path, default=Path(os.environ['LOCALAPPDATA']) / 'SpoolLabeler')
    parser.add_argument('--output-directory', type=Path, required=True)
    arguments = parser.parse_args()
    arguments.output_directory.mkdir(parents=True, exist_ok=True)
    if arguments.mode == 'prepare':
        prepare(arguments.root, arguments.output_directory)
    elif arguments.mode == 'review':
        review_regions(arguments.output_directory)
    else:
        run(arguments.root, arguments.output_directory)


if __name__ == '__main__':
    main()

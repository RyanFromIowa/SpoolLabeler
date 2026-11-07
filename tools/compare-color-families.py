import argparse
from datetime import datetime, timezone
import hashlib
import importlib.util
import json
from pathlib import Path
import re
import time
import urllib.request

import numpy as np
from PIL import Image, ImageDraw

spec = importlib.util.spec_from_file_location('audit', Path(__file__).with_name('audit-color-targets.py'))
audit = importlib.util.module_from_spec(spec)
spec.loader.exec_module(audit)

FAMILIES = ['black', 'blue', 'brown', 'gray', 'green', 'orange', 'pink', 'purple', 'red', 'white', 'yellow']
NEW_ROIS = {
    6: [.72, .58, .86, .62], 7: [.72, .55, .86, .59],
    8: [.72, .56, .86, .60], 9: [.72, .55, .86, .59],
    10: [.70, .54, .82, .58], 11: [.72, .53, .86, .57],
    12: [.72, .57, .86, .61], 13: [.72, .52, .86, .56],
}


def digest(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def write_json(path, value):
    Path(path).write_text(json.dumps(value, indent=2) + '\n', encoding='utf-8')


def region_pixels(image, bounds):
    audit.swatches.sample_region(image, bounds)
    left, top, right, bottom = bounds
    height, width = image.shape[:2]
    points = np.array([(left + column / 40 * (right - left), top + row / 40 * (bottom - top))
                       for row in range(41) for column in range(41)])
    locations = np.unique(np.floor(points * [width - 1, height - 1] + .5).astype(int), axis=0)
    pixels = image[locations[:, 1], locations[:, 0]]
    brightness = pixels @ [.2126, .7152, .0722]
    low, high = np.quantile(brightness, [.1, .8])
    return pixels[(brightness >= low) & (brightness <= high)]


def encoded_hex(rgb):
    return '#' + ''.join(f'{value:02X}' for value in np.floor(np.asarray(rgb) * 255 + .5).astype(int))


def to_lab(pixels):
    return audit.card.linear_to_lab(audit.card.linearize(pixels))


def summarize(scores):
    scores = np.asarray(scores, dtype=float)
    if scores.shape != (11,) or not np.isfinite(scores).all() or np.any(scores < 0) or scores.sum() <= 0:
        raise ValueError('Expected finite nonnegative family evidence')
    scores = scores / scores.sum()
    order = np.argsort(-scores, kind='stable')
    return {'family': FAMILIES[order[0]], 'runner_up': FAMILIES[order[1]],
            'margin': float(scores[order[0]] - scores[order[1]]),
            'evidence': dict(zip(FAMILIES, scores.tolist()))}


def color_names(pixels, table):
    bins = np.clip(np.floor(pixels * 255 / 8 + 1e-10).astype(int), 0, 31)
    indices = bins[:, 0] + 32 * bins[:, 1] + 1024 * bins[:, 2]
    return summarize(table[indices].mean(axis=0))


def nearest_indices(queries, references):
    selected = []
    for offset in range(0, len(queries), 128):
        differences = queries[offset:offset + 128, None, :] - references[None, :, :]
        selected.extend(np.argmin(np.sum(differences ** 2, axis=2), axis=1))
    return np.asarray(selected)


def load_c3(path):
    data = json.loads(Path(path).read_text(encoding='utf-8'))
    colors = np.asarray(data['color']).reshape(-1, 3)
    counts = np.zeros((len(colors), len(data['terms'])))
    sparse = np.asarray(data['T']).reshape(-1, 2)
    counts.flat[sparse[:, 0]] = sparse[:, 1]
    basic_indices = [data['terms'].index('grey' if family == 'gray' else family) for family in FAMILIES]
    basic = counts[:, basic_indices]
    totals = basic.sum(axis=1)
    probabilities = np.divide(basic, totals[:, None], out=np.zeros_like(basic), where=totals[:, None] > 0)
    native = counts / counts.sum(axis=1, keepdims=True)
    return colors, probabilities, native, data['terms']


def survey_names(pixels, model):
    colors, probabilities, native, terms = model
    indices = nearest_indices(to_lab(pixels), colors)
    result = summarize(probabilities[indices].mean(axis=0))
    result['no_basic_support_fraction'] = float(np.mean(probabilities[indices].sum(axis=1) == 0))
    term_scores = native[indices].mean(axis=0)
    order = np.argsort(-term_scores, kind='stable')[:5]
    result['native_terms'] = [{'term': terms[index], 'share': float(term_scores[index])} for index in order]
    return result


def station_names(pixels, prototypes, families, neighbors=3):
    distances = np.sum((to_lab(pixels)[:, None, :] - prototypes[None, :, :]) ** 2, axis=2)
    indices = np.argsort(distances, axis=1, kind='stable')[:, :neighbors]
    weights = 1 / (np.take_along_axis(distances, indices, axis=1) + 1)
    weights /= weights.sum(axis=1, keepdims=True)
    evidence = np.zeros((len(pixels), 11))
    rows = np.repeat(np.arange(len(pixels)), indices.shape[1])
    labels = np.asarray([FAMILIES.index(family) for family in families])
    np.add.at(evidence, (rows, labels[indices].ravel()), weights.ravel())
    result = summarize(evidence.mean(axis=0))
    result['unsupported_families'] = sorted(set(FAMILIES) - set(families))
    return result


def training_references(local_root):
    tools = Path(__file__).parent
    swatch_root = local_root / 'swatch-fixtures'
    paired_root = local_root / 'raw-fixtures/swatches-pair'
    records = []
    for filename, directory in [('bambu-swatches.json', swatch_root), ('bambu-paired-swatches.json', paired_root)]:
        manifest = json.loads((tools / 'fixtures' / filename).read_text(encoding='utf-8'))
        audit.swatches.check_catalog(manifest, swatch_root / 'bambu-official-catalog.json')
        for entry in manifest['images']:
            image_path = directory / entry['filename']
            image = audit.read_jpeg(image_path)
            for swatch in entry['swatches']:
                family = swatch['expected_basic_names'][0].split()[-1]
                rgb, _ = audit.swatches.sample_region(image, swatch['roi'])
                records.append({'source': str(image_path), 'sha256': digest(image_path),
                                'reference': swatch['material'] + ' ' + swatch['id'],
                                'family': family, 'roi': swatch['roi'], 'rgb': rgb.tolist()})
    manifest = json.loads((tools / 'fixtures/bambu-paired-swatches.json').read_text())['images'][0]
    image_path = paired_root / manifest['filename']
    image = audit.read_jpeg(image_path)
    patches = audit.card.patch_samples(image, manifest['card_corners'], image <= 1 / 255, image >= 254 / 255)
    labels = {0: 'white', 3: 'gray', 5: 'black', 6: 'red', 7: 'yellow', 8: 'green',
              9: 'blue', 10: 'blue', 11: 'pink', 13: 'orange'}
    names, _ = audit.card.read_references()
    for index, family in labels.items():
        records.append({'source': str(image_path), 'sha256': digest(image_path),
                        'reference': 'DKC-Pro ' + names[index], 'family': family,
                        'card_corners': manifest['card_corners'], 'patch_index': index, 'rgb': patches[index]['rgb']})
    return records


def freeze(local_root, output):
    output.mkdir(parents=True, exist_ok=True)
    frozen_path = output / 'frozen-inputs.json'
    if frozen_path.exists():
        raise ValueError('Refusing to overwrite frozen inputs; use a new experiment directory')
    initial_root = local_root / 'alpha-fixtures/2026-11-07-initial'
    old = json.loads((initial_root / 'family-test/frozen-inputs.json').read_text())
    old_results = json.loads((initial_root / 'family-test/family-results.json').read_text())['results']
    batch_root = local_root / 'alpha-fixtures/2026-11-07-second'
    new = json.loads((batch_root / 'capture-integrity.json').read_text())['records']
    samples = [{'number': item['sample_number'], 'path': item['station_path'], 'roi': item['roi'],
                'prior_hex': item['hex'], 'reused_response': str(initial_root / 'family-test' / f"response-{item['sample_number']}.json")}
               for item in old['samples']]
    samples.extend({'number': item['number'], 'path': item['photos']['station']['path'], 'roi': NEW_ROIS[item['number']]} for item in new)
    arrays = {}
    review = Image.new('RGB', (1000, 350 * 7), '#eeeeee')
    draw = ImageDraw.Draw(review)
    for index, sample in enumerate(samples):
        image = audit.read_jpeg(sample['path'])
        pixels = region_pixels(image, sample['roi'])
        rgb, stats = audit.swatches.sample_region(image, sample['roi'])
        np.testing.assert_allclose(rgb, np.median(pixels, axis=0), atol=0, rtol=0)
        sample.update(sha256=digest(sample['path']), hex=encoded_hex(rgb), sampling=stats)
        if 'prior_hex' in sample and sample['hex'] != sample['prior_hex']:
            raise ValueError('Baseline resampling mismatch')
        if 'reused_response' in sample:
            sample['reused_response_sha256'] = digest(sample['reused_response'])
        arrays[f"sample_{sample['number']}"] = pixels
        thumbnail = Image.fromarray(np.floor(image * 255 + .5).astype('uint8'))
        thumbnail.thumbnail((250, 320))
        overlay = ImageDraw.Draw(thumbnail)
        left, top, right, bottom = sample['roi']
        overlay.rectangle((left * thumbnail.width, top * thumbnail.height, right * thumbnail.width, bottom * thumbnail.height), outline='white', width=2)
        offset_x, offset_y = (index % 2) * 500, (index // 2) * 350
        review.paste(thumbnail, (offset_x, offset_y + 20))
        crop = Image.fromarray(np.floor(image * 255 + .5).astype('uint8')).crop((int(left * image.shape[1]), int(top * image.shape[0]), int(right * image.shape[1]), int(bottom * image.shape[0])))
        crop.thumbnail((225, 200))
        review.paste(crop, (offset_x + 260, offset_y + 100))
        draw.text((offset_x + 6, offset_y + 5), f"Sample {sample['number']:03d}: winding ROI", fill='black')
    review.save(output / 'frozen-roi-review.jpg', quality=95)
    np.savez_compressed(output / 'pixels.npz', **arrays)
    assets = output / 'assets'
    files = [assets / 'ColorNaming/w2c.txt', assets / 'ColorNaming/im2c.m', assets / 'ColorNaming/readme.txt',
             assets / 'ColorNaming.tar', assets / 'c3_data.json', assets / 'c3.js', assets / 'c3-LICENSE',
             assets / 'c3-tree.json', output / 'pixels.npz']
    files.extend(Path(__file__).parent / name for name in [Path(__file__).name, 'audit-color-targets.py',
                 'check-swatch-colors.py', 'compare-paired-swatches.py', 'compare-raw-card.py'])
    files.extend(Path(__file__).parent / 'fixtures' / name for name in ['bambu-swatches.json', 'bambu-paired-swatches.json'])
    files.append(local_root / 'swatch-fixtures/bambu-official-catalog.json')
    frozen = {'frozen_at': datetime.now(timezone.utc).isoformat(), 'samples': samples,
              'baseline_config': {key: old[key] for key in ['endpoint', 'model', 'temperature', 'max_tokens', 'system']},
              'sampling': 'Original EXIF/ICC to sRGB, max1600 LANCZOS; existing 41x41 grid and brightness 10..80 trim for every method.',
              'pooling': 'Alternative classifiers average per-pixel family evidence. Baseline uses unchanged channel medians.',
              'survey_projection': 'C3 exact 11 basic terms only, grey->gray; normalize per cell conditional on basic terms. Preserve native top terms separately. Nearest published CIELAB D65 cell.',
              'station_config': {'neighbors': 3, 'distance': 'CIELAB D65 Euclidean squared', 'weight': '1/(distance_squared+1)',
                                 'note': 'Older reference captures only; no evaluation-spool labels. No verified brown training exemplar, so brown is unsupported.'},
              'training': training_references(local_root),
              'sources': {'color_names': 'https://thoth.inrialpes.fr/people/vandeweijer/code/ColorNaming.tar',
                          'c3_commit': json.loads((assets / 'c3-tree.json').read_text())['sha'], 'c3': 'https://github.com/uwdata/c3'},
              'file_hashes': {str(path.resolve()): digest(path) for path in files},
              'evaluation': 'Unscored descriptive comparison. No winner or acceptance threshold chosen. Known development captures, not an unseen validation.',
              'lighting': {'first_batch': old['lighting'], 'second_batch': 'Not independently confirmed; do not inherit first-batch lighting.'}}
    references = [{'number': item['sample_number'], 'label': item['label'], 'label_family': item['expected_family']} for item in old_results]
    references.extend({'number': number, 'label': label, 'label_family': family} for number, label, family in [
        (6, 'PLA Basic Purple', 'purple'), (7, 'PLA Basic Light Blue', 'blue'), (8, 'PLA Basic Green', 'green'),
        (9, 'PLA MT Lemon', None), (10, 'ePLA Matte Peach Pink', 'pink'), (11, 'Peach Pink', 'pink'),
        (12, 'Tropical Turquoise', None), (13, 'PLA Orange', 'orange')])
    references[1]['note'] = 'Intentional brown/orange challenge; user reports color-sighted observers find it close to orange. Preserve original strict miss.'
    write_json(output / 'label-references.json', references)
    write_json(frozen_path, frozen)
    print('Frozen', digest(frozen_path), flush=True)


def parse_response(record, expected_hex, config):
    request = record['request']
    if request != {key: config[key] for key in ['model', 'temperature', 'max_tokens', 'system']} | {'messages': [{'role': 'user', 'content': expected_hex}]}:
        raise ValueError('Baseline request differs from frozen protocol')
    if record['http_status'] != 200:
        raise ValueError('Baseline HTTP failure')
    response = json.loads(record['response_text'])
    if response['model'] != config['model'] or response.get('stop_reason') != 'end_turn':
        raise ValueError('Baseline model changed or response incomplete')
    text = ''.join(block.get('text', '') for block in response['content'] if block['type'] == 'text').strip()
    text = re.sub(r'^```(?:json)?\s*|\s*```$', '', text)
    answer = json.loads(text)
    if set(answer) != {'family', 'description'} or answer['family'] not in FAMILIES or not isinstance(answer['description'], str):
        raise ValueError('Invalid baseline answer')
    return answer


def baseline(sample, config, output):
    response_path = output / f"baseline-response-{sample['number']:03d}.json"
    if sample.get('reused_response'):
        source = Path(sample['reused_response'])
        if digest(source) != sample['reused_response_sha256']:
            raise ValueError('Prior baseline response changed')
        record = json.loads(source.read_text())
    elif response_path.exists():
        record = json.loads(response_path.read_text())
    else:
        request = {key: config[key] for key in ['model', 'temperature', 'max_tokens', 'system']}
        request['messages'] = [{'role': 'user', 'content': sample['hex']}]
        http_request = urllib.request.Request(config['endpoint'].rstrip('/') + '/v1/messages',
                                             data=json.dumps(request).encode(), headers={'Content-Type': 'application/json', 'anthropic-version': '2023-06-01'})
        started = time.monotonic()
        with urllib.request.urlopen(http_request, timeout=180) as response:
            record = {'request': request, 'http_status': response.status, 'response_text': response.read().decode(),
                      'elapsed_ms': round((time.monotonic() - started) * 1000)}
        write_json(response_path, record)
    answer = parse_response(record, sample['hex'], config)
    answer['reused'] = bool(sample.get('reused_response'))
    return answer


def run(output):
    frozen_path = output / 'frozen-inputs.json'
    frozen = json.loads(frozen_path.read_text())
    for filename, expected in frozen['file_hashes'].items():
        if digest(filename) != expected:
            raise ValueError('Frozen dependency changed: ' + filename)
    for sample in frozen['samples']:
        if digest(sample['path']) != sample['sha256']:
            raise ValueError('Source photograph changed')
    for reference in frozen['training']:
        if digest(reference['source']) != reference['sha256']:
            raise ValueError('Training photograph changed')
    table = np.loadtxt(output / 'assets/ColorNaming/w2c.txt')
    if table.shape != (32768, 14):
        raise ValueError('Unexpected published Color Names table')
    survey = load_c3(output / 'assets/c3_data.json')
    prototypes = to_lab(np.asarray([record['rgb'] for record in frozen['training']]))
    families = [record['family'] for record in frozen['training']]
    results = []
    with np.load(output / 'pixels.npz', allow_pickle=False) as arrays:
        for sample in frozen['samples']:
            pixels = arrays[f"sample_{sample['number']}"]
            if encoded_hex(np.median(pixels, axis=0)) != sample['hex']:
                raise ValueError('Frozen pixels differ from baseline hex')
            result = {'number': sample['number'], 'hex': sample['hex'],
                      'photo_color_names': color_names(pixels, table[:, 3:]),
                      'human_survey': survey_names(pixels, survey),
                      'station_knn': station_names(pixels, prototypes, families),
                      'baseline': baseline(sample, frozen['baseline_config'], output)}
            results.append(result)
            write_json(output / f"result-{sample['number']:03d}.json", result)
            print(sample['number'], {method: result[method]['family'] for method in ['baseline', 'photo_color_names', 'human_survey', 'station_knn']}, flush=True)
    write_json(output / 'results.json', {'frozen_sha256': digest(frozen_path), 'completed_at': datetime.now(timezone.utc).isoformat(),
                                      'score_policy': 'No winner selected or numerical acceptance criterion imposed.', 'results': results})


def main():
    parser = argparse.ArgumentParser(description='Frozen offline four-method color-family experiment; no app changes.')
    parser.add_argument('action', choices=['freeze', 'run'])
    parser.add_argument('--output', type=Path, required=True)
    parser.add_argument('--local-root', type=Path)
    arguments = parser.parse_args()
    if arguments.action == 'freeze':
        if arguments.local_root is None:
            parser.error('--local-root is required for freeze')
        freeze(arguments.local_root, arguments.output)
    else:
        run(arguments.output)


if __name__ == '__main__':
    main()

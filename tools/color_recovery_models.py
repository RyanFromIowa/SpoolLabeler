import numpy as np


RGB_TO_XYZ = np.array([[.4124564, .3575761, .1804375], [.2126729, .7151522, .0721750], [.0193339, .1191920, .9503041]])
WHITE = np.array([.95047, 1., 1.08883])
SMOOTHING_GRID = (.001, .01, .1, 1.)


def xyz_to_lab(xyz):
    relative = np.asarray(xyz, dtype=float) / WHITE
    curves = np.where(relative > (6 / 29) ** 3, np.cbrt(relative), relative / (3 * (6 / 29) ** 2) + 4 / 29)
    return np.column_stack((116 * curves[:, 1] - 16, 500 * (curves[:, 0] - curves[:, 1]), 200 * (curves[:, 1] - curves[:, 2])))


def lab_to_xyz(lab):
    lab = np.asarray(lab, dtype=float)
    curve_y = (lab[:, 0] + 16) / 116
    curves = np.column_stack((curve_y + lab[:, 1] / 500, curve_y, curve_y - lab[:, 2] / 200))
    return np.where(curves > 6 / 29, curves ** 3, 3 * (6 / 29) ** 2 * (curves - 4 / 29)) * WHITE


def checked_pairs(sources, targets, minimum=5):
    sources, targets = np.asarray(sources, dtype=float), np.asarray(targets, dtype=float)
    if sources.ndim != 2 or sources.shape[1] != 3 or targets.shape != sources.shape or len(sources) < minimum:
        raise ValueError('Expected sufficiently many paired three-channel references')
    if not np.isfinite(sources).all() or not np.isfinite(targets).all():
        raise ValueError('Nonfinite reference measurements')
    if np.linalg.matrix_rank(np.column_stack((np.ones(len(sources)), sources))) < 4:
        raise ValueError('Reference colors lack three-dimensional affine coverage')
    return sources, targets


class SmoothCorrection:
    def __init__(self, sources, targets, smoothing):
        sources, targets = checked_pairs(sources, targets)
        if not np.isfinite(smoothing) or smoothing < 0:
            raise ValueError('Smoothing must be finite and nonnegative')
        self.center = sources.mean(axis=0)
        distances = np.linalg.norm(sources[:, None] - sources[None, :], axis=2)
        self.scale = float(np.median(distances[np.triu_indices(len(sources), 1)]))
        if self.scale <= 1e-10:
            raise ValueError('Reference colors collapsed')
        self.sources = (sources - self.center) / self.scale
        kernel = -np.linalg.norm(self.sources[:, None] - self.sources[None, :], axis=2)
        affine = np.column_stack((np.ones(len(sources)), self.sources))
        system = np.block([[kernel + smoothing * np.eye(len(sources)), affine], [affine.T, np.zeros((4, 4))]])
        self.coefficients = np.linalg.solve(system, np.vstack((targets, np.zeros((4, 3)))))
        self.diagnostics = {'smoothing': float(smoothing), 'condition': float(np.linalg.cond(system)), 'source_scale': self.scale}

    def __call__(self, pixels):
        points = (np.asarray(pixels, dtype=float) - self.center) / self.scale
        kernel = -np.linalg.norm(points[:, None] - self.sources[None, :], axis=2)
        return np.column_stack((kernel, np.ones(len(points)), points)) @ self.coefficients


def select_smoothing(sources, targets):
    sources, targets = checked_pairs(sources, targets, 6)
    target_lab = xyz_to_lab(targets)
    candidates = []
    for smoothing in SMOOTHING_GRID:
        predictions = []
        for omitted in range(len(sources)):
            keep = np.arange(len(sources)) != omitted
            predictions.append(SmoothCorrection(sources[keep], targets[keep], smoothing)(sources[omitted:omitted + 1])[0])
        errors = np.linalg.norm(xyz_to_lab(np.asarray(predictions)) - target_lab, axis=1)
        candidates.append({'smoothing': smoothing, 'mean': float(errors.mean()), 'worst': float(errors.max()), 'errors': errors.tolist()})
    selected = min(candidates, key=lambda item: (item['mean'], -item['smoothing']))
    fitted = SmoothCorrection(sources, targets, selected['smoothing'])
    fitted.diagnostics.update(selection='Card-only leave-one-patch-out mean DE76; selection diagnostic, not independent validation', candidates=candidates)
    return fitted


class ShadingCorrection:
    def __init__(self, sources, targets, white_index=0, max_iterations=1000, tolerance=1e-10):
        sources, targets = checked_pairs(sources, targets)
        starts = [np.ones(len(sources)), np.linalg.norm(targets, axis=1) / np.maximum(np.linalg.norm(sources, axis=1), 1e-12)]
        solutions = []
        for factors in starts:
            previous = np.inf
            converged = False
            for iteration in range(max_iterations):
                matrix, _, rank, _ = np.linalg.lstsq(sources * factors[:, None], targets, rcond=None)
                if rank < 3:
                    raise ValueError('Shading-correction inputs lost rank')
                mapped = sources @ matrix
                factors = np.maximum(np.sum(mapped * targets, axis=1) / np.maximum(np.sum(mapped ** 2, axis=1), 1e-20), 1e-8)
                normalization = float(np.median(factors))
                factors = factors / normalization
                matrix = matrix * normalization
                objective = float(np.sum((factors[:, None] * (sources @ matrix) - targets) ** 2))
                if np.isfinite(previous) and abs(previous - objective) <= tolerance * max(previous, 1e-12):
                    converged = True
                    break
                previous = objective
            solutions.append((objective, matrix, factors, iteration + 1, converged))
        objective, matrix, factors, iterations, converged = min(solutions, key=lambda item: item[0])
        white_y = (sources[white_index] @ matrix)[1]
        if white_y <= 1e-12:
            raise ValueError('Cannot anchor shading correction to reference white')
        anchor = targets[white_index, 1] / white_y
        self.matrix = matrix * anchor
        self.diagnostics = {'objective': objective, 'iterations': iterations, 'converged': converged, 'matrix': self.matrix.tolist(),
                            'intensity_factors': (factors / anchor).tolist(), 'starts': len(starts),
                            'lightness': 'Reference-white-anchored display only; per-surface lightness remains unresolved'}

    def __call__(self, pixels):
        return np.asarray(pixels, dtype=float) @ self.matrix

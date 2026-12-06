"""Turns a cloud of centre-line points into the network's input image.

The Kotlin app does the same with the segments of finger strokes (Recognizer.kt); keep them in step.
"""

import numpy as np

from glyphs import BOX, SIZE

_CENTERS = (np.stack(np.meshgrid(np.arange(SIZE), np.arange(SIZE)), -1).reshape(-1, 2) + 0.5).astype(np.float32)


def rasterize(points: np.ndarray, thickness: float, offset=(0.0, 0.0)) -> np.ndarray:
    """points: (n, 2) x, y. Fits them in a BOX x BOX square centred in the image and draws
    them as a line `thickness` pixels wide. Returns float32 (SIZE, SIZE) in [0, 1]."""
    lo = points.min(0)
    hi = points.max(0)
    extent = max(float((hi - lo).max()), 1e-6)
    scale = BOX / extent
    centre = (lo + hi) / 2
    p = (points - centre) * scale + SIZE / 2 + np.asarray(offset, np.float32)
    # Distance from every pixel centre to the nearest point.
    d = np.full(SIZE * SIZE, np.inf, np.float32)
    for chunk in np.array_split(p.astype(np.float32), max(1, len(p) // 256)):
        dist = np.sqrt(((_CENTERS[:, None, :] - chunk[None, :, :]) ** 2).sum(-1)).min(1)
        d = np.minimum(d, dist)
    img = np.clip(thickness / 2 + 0.5 - d, 0, 1)
    return img.reshape(SIZE, SIZE)


def densify(polyline: np.ndarray, step: float) -> np.ndarray:
    """Points every `step` units along a polyline (n, 2)."""
    out = [polyline[:1]]
    for a, b in zip(polyline[:-1], polyline[1:], strict=False):
        n = max(1, int(np.ceil(np.linalg.norm(b - a) / step)))
        t = (np.arange(1, n + 1) / n)[:, None]
        out.append(a + (b - a) * t)
    return np.concatenate(out)

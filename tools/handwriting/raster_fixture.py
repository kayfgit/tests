"""Writes the shared fixture that keeps raster.py and the app's Recognizer.rasterize in step.

usage: python raster_fixture.py   (rewrites app/src/test/resources/raster-vectors.json)

Both sides draw the same strokes; tests on each side compare against this file.
"""

import json
from pathlib import Path

import numpy as np

from raster import densify, rasterize

FIXTURE = Path(__file__).resolve().parents[2] / "app/src/test/resources/raster-vectors.json"
INK = 2.2  # Recognizer.INK

# Polylines (x, y, x, y, ...) in arbitrary screen units, as a finger would leave them.
CASES: list[list[list[float]]] = [
    [[0, 0, 500, 0]],
    [[0, 0, 0, 80]],
    [[10, 10, 60, 10, 35, 90]],  # a 7
    [[0, 100, 30, 0, 60, 100], [12, 60, 48, 60]],  # an A
    [[float(v) for t in np.linspace(0, 2 * np.pi, 25) for v in (120 + 40 * np.sin(t), 50 - 60 * np.cos(t))]],  # an O
]


def draw(strokes: list[list[float]]) -> np.ndarray:
    polylines = [np.asarray(s, np.float64).reshape(-1, 2) for s in strokes]
    everything = np.concatenate(polylines)
    extent = float((everything.max(0) - everything.min(0)).max())
    step = 0.02 * extent / 20  # a fiftieth of a pixel once scaled into the 20 px box
    points = np.concatenate([densify(p, step) for p in polylines])
    return rasterize(points, INK)


def build() -> list[dict]:
    out = []
    for case in CASES:
        strokes = [[float(v) for v in s] for s in case]
        out.append({"strokes": strokes, "image": [round(float(v), 4) for v in draw(strokes).ravel()]})
    return out


if __name__ == "__main__":
    FIXTURE.write_text(json.dumps(build()) + "\n")
    print(f"wrote {FIXTURE}")

import json
import struct
from pathlib import Path

import numpy as np

import raster_fixture
from glyphs import BOX, CLASSES, SIZE, label_of
from raster import densify, rasterize

APP = Path(__file__).resolve().parents[3] / "app"


def test_classes_match_the_model_shipped_in_the_app():
    data = (APP / "src/main/assets/handwriting.bin").read_bytes()
    assert data[:4] == b"BBHW"
    version, count, length = struct.unpack_from("<iii", data, 4)
    assert version == 1
    assert data[16 : 16 + length].decode() == "".join(CLASSES)
    assert count == len(CLASSES)


def test_look_alike_capitals_share_the_small_letter_class():
    assert label_of("O") == label_of("o")
    assert label_of("S") == label_of("s")
    assert label_of("A") != label_of("a")
    assert CLASSES[label_of("7")] == "7"


def test_a_line_is_fitted_into_the_box_and_centred():
    img = rasterize(densify(np.array([[0.0, 0.0], [500.0, 0.0]]), 1.0), 2.2)
    row = img[SIZE // 2]
    inked = np.flatnonzero(row > 0.5)
    # The line spans the 20 px box; its round ends reach one pixel further.
    assert inked.min() == (SIZE - BOX) // 2 - 1
    assert inked.max() == (SIZE + BOX) // 2
    assert img[SIZE // 2 - 3].max() == 0
    assert img.min() >= 0 and img.max() <= 1


def test_densify_keeps_the_ends_and_spaces_points_evenly():
    points = densify(np.array([[0.0, 0.0], [10.0, 0.0], [10.0, 5.0]]), 1.0)
    assert np.allclose(points[0], [0, 0]) and np.allclose(points[-1], [10, 5])
    gaps = np.linalg.norm(np.diff(points, axis=0), axis=1)
    assert gaps.max() <= 1.0 + 1e-9


def test_the_shared_raster_fixture_is_up_to_date():
    """If this fails, raster.py changed: run raster_fixture.py and update Recognizer.rasterize to match."""
    saved = json.loads(raster_fixture.FIXTURE.read_text())
    fresh = raster_fixture.build()
    assert [c["strokes"] for c in saved] == [c["strokes"] for c in fresh]
    for a, b in zip(saved, fresh, strict=True):
        assert np.abs(np.array(a["image"]) - np.array(b["image"])).max() < 1e-3

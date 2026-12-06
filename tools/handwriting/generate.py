"""Builds a training set of finger-drawn-looking characters.

No public handwritten-letter dataset is reachable offline here, so letters come from ~50 free
handwriting-style fonts: each glyph is randomly slanted, stretched and wobbled, thinned to its
centre line and redrawn with an even line width, like a finger stroke. Digits also come from
MNIST, which is real handwriting.

usage: python generate.py FONT_DIR MNIST_DIR OUT.npz [samples_per_font_char]
"""

import gzip
import io
import sys
from multiprocessing import Pool
from pathlib import Path

import numpy as np
from fontTools.ttLib import TTFont
from PIL import Image, ImageDraw, ImageFont
from skimage.measure import label
from skimage.morphology import skeletonize

from glyphs import ALL_CHARS, DIGITS, label_of
from raster import rasterize

RENDER = 96  # glyph render size before thinning
VALIDATION_FONTS = 5  # fonts held out to measure how well unseen handwriting styles are read


def load_font(path: Path):
    font = TTFont(str(path))
    cmap = font.getBestCmap() or {}
    buf = io.BytesIO()
    font.flavor = None
    font.save(buf)
    return buf.getvalue(), {chr(c) for c in cmap}


def without_specks(mask: np.ndarray) -> np.ndarray:
    """Drops texture specks from rough fonts; keeps real parts like the dot on an i."""
    parts = label(mask)
    sizes = np.bincount(parts.ravel())
    sizes[0] = 0
    if sizes.max() == 0:
        return mask
    keep = sizes >= 0.04 * sizes.max()
    keep[0] = False
    return keep[parts]


def skeleton_points(mask: np.ndarray) -> np.ndarray | None:
    skel = skeletonize(without_specks(mask))
    ys, xs = np.nonzero(skel)
    if len(xs) < 3:
        return None
    return np.stack([xs, ys], 1).astype(np.float32)


def wobble(points: np.ndarray, rng: np.random.Generator) -> np.ndarray:
    """Smooth random displacement, like an unsteady finger."""
    extent = float((points.max(0) - points.min(0)).max()) or 1.0
    out = points.copy()
    for axis in range(2):
        for _ in range(2):
            freq = rng.uniform(0.5, 2.0) * 2 * np.pi / extent
            phase = rng.uniform(0, 2 * np.pi)
            amp = rng.uniform(0, 0.035) * extent
            direction = rng.integers(0, 2)
            out[:, axis] += amp * np.sin(points[:, direction] * freq + phase)
    return out


def affine(points: np.ndarray, rng: np.random.Generator) -> np.ndarray:
    angle = np.radians(rng.normal(0, 6))
    shear = rng.normal(0, 0.15)
    sx = rng.uniform(0.8, 1.2)
    c, s = np.cos(angle), np.sin(angle)
    m = np.array([[c, -s], [s, c]]) @ np.array([[sx, shear], [0, 1]])
    centre = points.mean(0)
    return (points - centre) @ m.T + centre


def sample(points: np.ndarray, rng: np.random.Generator) -> np.ndarray:
    p = wobble(affine(points, rng), rng)
    return rasterize(p, thickness=rng.uniform(1.6, 2.8), offset=rng.uniform(-1, 1, 2))


def font_job(args):
    font_bytes, chars, per_char, seed = args
    rng = np.random.default_rng(seed)
    font = ImageFont.truetype(io.BytesIO(font_bytes), RENDER)
    images, labels = [], []
    for ch in chars:
        img = Image.new("L", (RENDER * 2, RENDER * 2), 0)
        ImageDraw.Draw(img).text((RENDER // 2, RENDER // 4), ch, font=font, fill=255)
        points = skeleton_points(np.asarray(img) > 127)
        if points is None:
            continue
        for _ in range(per_char):
            images.append(sample(points, rng))
            labels.append(label_of(ch))
    return np.asarray(images, np.float32), np.asarray(labels, np.int16)


def read_idx(path: Path) -> np.ndarray:
    with gzip.open(path) as f:
        data = f.read()
    dims = data[3]
    shape = [int.from_bytes(data[4 + 4 * i : 8 + 4 * i], "big") for i in range(dims)]
    return np.frombuffer(data, np.uint8, offset=4 + 4 * dims).reshape(shape)


def mnist_job(args):
    digits, labels, seed = args
    rng = np.random.default_rng(seed)
    images, out_labels = [], []
    for img, digit in zip(digits, labels, strict=True):
        big = np.asarray(Image.fromarray(img).resize((112, 112), Image.Resampling.BICUBIC)) > 100
        points = skeleton_points(big)
        if points is None:
            continue
        images.append(sample(points, rng))
        out_labels.append(label_of(DIGITS[digit]))
    return np.asarray(images, np.float32), np.asarray(out_labels, np.int16)


def main():
    font_dir, mnist_dir, out = Path(sys.argv[1]), Path(sys.argv[2]), sys.argv[3]
    per_char = int(sys.argv[4]) if len(sys.argv) > 4 else 60
    fonts = sorted(font_dir.glob("*.woff2"))
    loaded = [(path.stem, *load_font(path)) for path in fonts]
    jobs = []
    for i, (_, data, available) in enumerate(loaded):
        chars = [c for c in ALL_CHARS if c in available]
        jobs.append((data, chars, per_char, i))
    with Pool() as pool:
        results = pool.map(font_job, jobs)
        mnist_images = read_idx(mnist_dir / "train-images-idx3-ubyte.gz")
        mnist_labels = read_idx(mnist_dir / "train-labels-idx1-ubyte.gz")
        test_images = read_idx(mnist_dir / "t10k-images-idx3-ubyte.gz")
        test_labels = read_idx(mnist_dir / "t10k-labels-idx1-ubyte.gz")
        take = 10000  # ~1000 real handwritten samples per digit, about as many as each letter gets
        chunks = np.array_split(np.arange(take), 32)
        mnist = pool.map(mnist_job, [(mnist_images[c], mnist_labels[c], 1000 + i) for i, c in enumerate(chunks)])
        mnist_test = pool.map(
            mnist_job,
            [(test_images[c], test_labels[c], 2000 + i) for i, c in enumerate(np.array_split(np.arange(5000), 16))],
        )
    val_fonts = set(range(len(results) - VALIDATION_FONTS, len(results)))
    train_x = [r[0] for i, r in enumerate(results) if i not in val_fonts] + [m[0] for m in mnist]
    train_y = [r[1] for i, r in enumerate(results) if i not in val_fonts] + [m[1] for m in mnist]
    val_x = [r[0] for i, r in enumerate(results) if i in val_fonts]
    val_y = [r[1] for i, r in enumerate(results) if i in val_fonts]
    np.savez_compressed(
        out,
        train_x=np.concatenate(train_x),
        train_y=np.concatenate(train_y),
        val_x=np.concatenate(val_x),
        val_y=np.concatenate(val_y),
        mnist_x=np.concatenate([m[0] for m in mnist_test]),
        mnist_y=np.concatenate([m[1] for m in mnist_test]),
        val_fonts=np.array([loaded[i][0] for i in sorted(val_fonts)]),
    )
    print("fonts", len(fonts), "train", sum(len(y) for y in train_y), "val", sum(len(y) for y in val_y))


if __name__ == "__main__":
    main()

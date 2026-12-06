# Handwriting model

**TL;DR**
- This folder builds the small "brain" the app uses to turn handwriting into text, entirely on the phone.
- It learned from about 50 free handwriting fonts, reshaped to look finger-drawn, plus real handwritten digits.
- It reads printed letters and digits well; joined-up (cursive) writing won't work.
- You only need this folder to retrain the model; the app already ships with it.

## Details

The app ships `app/src/main/assets/handwriting.bin` (240 KB, 54 classes, about 120k weights stored as
float16). `HandwritingNet.kt` runs it with plain loops; `Recognizer.kt` splits strokes into lines and
characters, classifies each, and tidies the result (letter case from height, digits within numbers,
punctuation from size and position).

| File | What it does |
| --- | --- |
| `glyphs.py` | The classes. Letters that look the same in both cases once scaled (c, o, s, ...) share a class. |
| `raster.py` | Draws centre-line points into the 28x28 input image. Must match `Recognizer.rasterize`. |
| `generate.py` | Builds the training set from fonts and MNIST. |
| `train.py` | Trains the CNN and exports the model and test vectors for `HandwritingNetTest`. |
| `raster_fixture.py` | Writes `app/src/test/resources/raster-vectors.json`, which tests on both sides compare against. |

### Data

No handwritten-letter dataset is reachable offline, so letters come from OFL handwriting fonts
(the `@fontsource` npm packages, woff2). Each glyph is rendered large, randomly slanted, stretched and
wobbled, thinned to its centre line and redrawn with an even line width, like a finger stroke. Five
fonts are held out to measure how well unseen handwriting styles are read. Digits also come from MNIST.

### Accuracy (the shipped model)

| Measure | Result |
| --- | --- |
| Unseen handwriting fonts, exact class | 87.0% |
| Unseen fonts, treating look-alikes the app resolves from context (O/0, I/l/1, upper/lower) as equal | 95.9% |
| Real handwritten digits (MNIST test), any of the 54 classes | 79.5% |
| Real handwritten digits, read as digits (what the app does inside a number) | 96.7% |

### Rebuilding

```sh
python -m venv .venv && . .venv/bin/activate
pip install -r requirements.txt
# fonts/: woff2 files of handwriting fonts; mnist/: the four MNIST .gz files
python generate.py fonts mnist data.npz
python train.py data.npz ../../app/src/main/assets/handwriting.bin ../../app/src/test/resources/handwriting-vectors.bin
```

Results vary slightly from run to run. After changing `raster.py`, run `python raster_fixture.py`
and update `Recognizer.rasterize` to match.

### Checks (run by CI)

```sh
pip install -r requirements-dev.txt
ruff format --check . && ruff check . && mypy . && pytest -q
```

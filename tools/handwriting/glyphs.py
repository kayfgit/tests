"""Classes the recognizer knows, shared by data generation, training and export.

Letters whose upper and lower case look the same once scaled to a box (c/C, o/O, ...) are one
class; the app picks the case from the letter's height compared with its neighbours.
"""

DIGITS = "0123456789"
UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
LOWER = "abcdefghijklmnopqrstuvwxyz"
PUNCTUATION = "?!"
SAME_SHAPE = set("ckopsuvwxz")  # lower-case letters drawn like their capitals

# One label per class: the lower-case letter stands for both cases of a SAME_SHAPE pair.
CLASSES = list(DIGITS) + [c for c in UPPER if c.lower() not in SAME_SHAPE] + list(LOWER) + list(PUNCTUATION)


def label_of(char: str) -> int:
    """Class index for a character (capitals of SAME_SHAPE letters map to the lower-case class)."""
    if char in UPPER and char.lower() in SAME_SHAPE:
        char = char.lower()
    return CLASSES.index(char)


ALL_CHARS = DIGITS + UPPER + LOWER + PUNCTUATION

SIZE = 28  # input image side, pixels
BOX = 20  # characters are scaled to fit this box, keeping their aspect ratio

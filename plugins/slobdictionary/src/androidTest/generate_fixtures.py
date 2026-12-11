"""Regenerate the test assets with itkach/slob's reference writer (tested at a05d1b6).

Run with slob.py and PyICU on PYTHONPATH. Each archive gets a distinct SLOB UUID.
"""
from pathlib import Path

import slob


def generate(dest, compression):
    with slob.create(str(dest), compression=compression, min_bin_size=128) as writer:
        writer.tag("label", "Mini dictionary")
        writer.add(b"<p>A small <b>coffeehouse</b>.</p>", "Café", "coffeehouse",
                   content_type="text/html; charset=utf-8")
        writer.add(b"A meal service.", "cafeteria", content_type="text/plain")
        writer.add(b"fake image", "cafe-image", content_type="image/png")
        writer.add(("Long definition. " + "Text " * 140).encode(), "lengthy",
                   content_type="text/plain")


if __name__ == "__main__":
    for codec in ("", "bz2", "zlib", "lzma2"):
        output = Path(__file__).with_name("assets") / f"{codec or 'plain'}.slob"
        # The reference writer requires a new file.
        output.unlink(missing_ok=True)
        generate(output, codec)

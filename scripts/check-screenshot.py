#!/usr/bin/env python3
"""Fail when an acceptance screenshot is not a real picture of the app.

The PNG magic bytes and the portrait shape are necessary but not enough: a
simulator that came up on a black screen, or a capture that failed halfway,
still writes a valid portrait PNG. A blank screen is one flat colour; the
duck's own screen is not. So the check decodes the pixels and looks at
them.

Pure stdlib: the runners have python3, and this has to run on macOS and
Linux alike without a package install. Only 8-bit RGB and RGBA PNGs are
decoded — that is what a simulator and a screencap write.

Usage: check-screenshot.py [--min-colours N] [--max-colour-share F] FILE...
"""
import argparse
import struct
import sys
import zlib
from pathlib import Path

# A real screen of this product shows the duck, a stage and a HUD: dozens of
# distinct colours at least. A blank capture has one.
DEFAULT_MIN_COLOURS = 8

# One colour may cover most of a dark screen, but not all of it: a capture
# that is one flat colour everywhere is a blank frame, not the product.
DEFAULT_MAX_COLOUR_SHARE = 0.995

# A real screen of this product is far bigger than this. The floor catches a
# truncated capture before the decoder does.
DEFAULT_MIN_BYTES = 4096


def fail(path: Path, reason: str) -> None:
    print(f"::error::{path.name}: {reason}")
    raise SystemExit(1)


def read_header(path: Path):
    """(width, height, bit depth, colour type) from the PNG header."""
    data = path.read_bytes()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        fail(path, "is not a PNG")
    if data[12:16] != b"IHDR":
        fail(path, "has no IHDR chunk")
    width, height, depth, colour = struct.unpack(">IIBB", data[16:26])
    return data, width, height, depth, colour


def chunks(data: bytes):
    """(type, payload) for every chunk after the header."""
    offset = 8
    while offset + 8 <= len(data):
        length, kind = struct.unpack(">I4s", data[offset : offset + 8])
        payload = data[offset + 8 : offset + 8 + length]
        yield kind, payload
        offset += 8 + length + 4


def pixels(data: bytes, width: int, height: int, depth: int, colour: int):
    """The decoded rows of an 8-bit RGB/RGBA PNG, as flat bytes."""
    if depth != 8:
        raise ValueError(f"bit depth {depth}")
    channels = {2: 3, 6: 4}.get(colour)
    if channels is None:
        raise ValueError(f"colour type {colour}")
    raw = b"".join(payload for kind, payload in chunks(data) if kind == b"IDAT")
    stream = zlib.decompress(raw)
    stride = width * channels
    out = bytearray()
    previous = bytearray(stride)
    offset = 0
    for _ in range(height):
        filter_type = stream[offset]
        offset += 1
        line = bytearray(stream[offset : offset + stride])
        offset += stride
        if filter_type == 1:
            for index in range(channels, stride):
                line[index] = (line[index] + line[index - channels]) & 0xFF
        elif filter_type == 2:
            for index in range(stride):
                line[index] = (line[index] + previous[index]) & 0xFF
        elif filter_type == 3:
            for index in range(stride):
                left = line[index - channels] if index >= channels else 0
                line[index] = (line[index] + ((left + previous[index]) >> 1)) & 0xFF
        elif filter_type == 4:
            for index in range(stride):
                left = line[index - channels] if index >= channels else 0
                up = previous[index]
                upper_left = previous[index - channels] if index >= channels else 0
                estimate = left + up - upper_left
                da, db, dc = (
                    abs(estimate - left),
                    abs(estimate - up),
                    abs(estimate - upper_left),
                )
                if da <= db and da <= dc:
                    predictor = left
                elif db <= dc:
                    predictor = up
                else:
                    predictor = upper_left
                line[index] = (line[index] + predictor) & 0xFF
        elif filter_type != 0:
            raise ValueError(f"filter {filter_type}")
        out.extend(line)
        previous = line
    return bytes(out), channels


def check(path: Path, min_colours: int, max_share: float, min_bytes: int) -> None:
    data, width, height, depth, colour = read_header(path)
    if height <= width:
        fail(path, f"is not portrait: {width}x{height}")
    if len(data) < min_bytes:
        fail(path, f"is too small to be a screen: {len(data)} bytes")
    try:
        raw, channels = pixels(data, width, height, depth, colour)
    except ValueError as error:
        fail(path, f"cannot be decoded: {error}")
    counts: dict[int, int] = {}
    for index in range(0, len(raw), channels):
        key = raw[index : index + 3]
        counts[key] = counts.get(key, 0) + 1
    total = sum(counts.values())
    if not total:
        fail(path, "has no pixels")
    share = max(counts.values()) / total
    if len(counts) < min_colours:
        fail(
            path,
            f"has only {len(counts)} colour(s): it is a blank frame, not the app",
        )
    if share > max_share:
        fail(
            path,
            f"is {share:.3%} one colour: it is a blank frame, not the app",
        )
    print(f"{path.name}: {width}x{height}, {len(counts)} colours, largest {share:.1%}")


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--min-colours", type=int, default=DEFAULT_MIN_COLOURS)
    parser.add_argument("--max-colour-share", type=float, default=DEFAULT_MAX_COLOUR_SHARE)
    parser.add_argument("--min-bytes", type=int, default=DEFAULT_MIN_BYTES)
    parser.add_argument("files", nargs="+")
    args = parser.parse_args(argv[1:])
    for name in args.files:
        check(Path(name), args.min_colours, args.max_colour_share, args.min_bytes)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))

import struct
import sys
import zlib

SIZE = 1200
CLEAR = bytes((255, 0, 0, 0))
BLUE = bytes((0, 0, 255, 153))
YELLOW = bytes((255, 255, 0, 255))


def pixel(x, y):
    if 500 <= x < 700:
        return YELLOW
    if 200 <= x < 1000 and 200 <= y < 1000:
        return BLUE
    return CLEAR


def chunk(kind, body):
    return struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))


rows = b"".join(b"\x00" + b"".join(pixel(x, y) for x in range(SIZE)) for y in range(SIZE))
png = (
    b"\x89PNG\r\n\x1a\n"
    + chunk(b"IHDR", struct.pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0))
    + chunk(b"IDAT", zlib.compress(rows, 9))
    + chunk(b"IEND", b"")
)
open(sys.argv[1], "wb").write(png)

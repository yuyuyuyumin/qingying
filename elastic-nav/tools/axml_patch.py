# -*- coding: utf-8 -*-
"""Replace one string inside an Android binary XML (AXML) string pool.

Only the string-pool chunk is rebuilt; every later chunk is copied verbatim
(AXML references strings by index, never by absolute offset), so only the
string-pool size and the file header size need fixing.

Usage: python axml_patch.py <in.xml> <out.xml> <old> <new>
"""
import struct
import sys

CHUNK_STRING_POOL = 0x0001
UTF8_FLAG = 0x100
NO_INDEX = 0xFFFFFFFF


def decode_string(data, flags, off, limit):
    """Return (text, end_offset_relative_to_pool_strings)."""
    if flags & UTF8_FLAG:
        u16len, p = read_uleb128(data, off)
        u8len, p = read_uleb128(data, p)
        raw = data[p:p + u8len]
        return raw.decode("utf-8"), p + u8len + 1  # skip NUL
    # UTF-16
    n = struct.unpack_from("<H", data, off)[0]
    p = off + 2
    if n & 0x8000:
        n = ((n & 0x7FFF) << 16) | struct.unpack_from("<H", data, p)[0]
        p += 2
    raw = data[p:p + n * 2]
    return raw.decode("utf-16-le"), p + n * 2 + 2  # skip NUL


def read_uleb128(data, off):
    result, shift = 0, 0
    while True:
        b = data[off]
        off += 1
        result |= (b & 0x7F) << shift
        if not (b & 0x80):
            return result, off
        shift += 7


def encode_utf8(s):
    raw = s.encode("utf-8")
    out = bytearray()
    n16 = len(s.encode("utf-16-le")) // 2
    for v in (n16, len(raw)):
        if v < 0x80:
            out.append(v)
        else:
            buf = []
            while v:
                buf.append(v & 0x7F)
                v >>= 7
            for i in range(len(buf) - 1, -1, -1):
                b = buf[i]
                if i:
                    b |= 0x80
                out.append(b)
    out += raw
    out.append(0)
    return bytes(out)


def encode_utf16(s):
    raw = s.encode("utf-16-le")
    n = len(raw) // 2
    out = bytearray()
    if n >= 0x8000:
        out += struct.pack("<H", (n >> 16) | 0x8000)
        out += struct.pack("<H", n & 0xFFFF)
    else:
        out += struct.pack("<H", n)
    out += raw
    out += b"\x00\x00"
    return bytes(out)


def patch(data, old, new):
    magic, header_size, file_size = struct.unpack_from("<HHI", data, 0)
    if magic != 0x0003:
        raise SystemExit("not a binary XML file (magic=0x%04x)" % magic)
    pos = header_size
    while pos < len(data):
        ctype, chdr, csize = struct.unpack_from("<HHI", data, pos)
        if ctype == CHUNK_STRING_POOL:
            break
        pos += csize
    else:
        raise SystemExit("string pool chunk not found")

    sp = data[pos:pos + csize]
    (_, sp_header, sp_size, str_count, style_count, flags,
     strings_start, styles_start) = struct.unpack_from("<HHIIIIII", sp, 0)
    utf8 = bool(flags & UTF8_FLAG)

    offsets = struct.unpack_from("<%dI" % str_count, sp, sp_header)
    style_offsets = []
    base = sp_header + 4 * str_count
    if style_count:
        style_offsets = list(struct.unpack_from("<%dI" % style_count, sp, base))
    strings_blob = sp[strings_start:styles_start] if styles_start else sp[strings_start:]
    styles_blob = sp[styles_start:sp_size] if styles_start else b""

    entries = []
    hits = 0
    for i in range(str_count):
        text, end = decode_string(strings_blob, flags, offsets[i], len(strings_blob))
        if text == old:
            text = new
            hits += 1
        entries.append(text)
    if hits == 0:
        raise SystemExit("string %r not found in string pool" % old)

    # Rebuild strings area (keep original order, append any extra).
    new_offsets = []
    new_blob = bytearray()
    for text in entries:
        new_offsets.append(len(new_blob))
        new_blob += encode_utf8(text) if utf8 else encode_utf16(text)
    while len(new_blob) % 4:
        new_blob.append(0)

    new_strings_start = sp_header + 4 * str_count + 4 * style_count
    new_styles_start = 0
    if style_count:
        new_styles_start = new_strings_start + len(new_blob)
        new_style_offsets = style_offsets
        new_styles_blob = styles_blob
    else:
        new_style_offsets = []
        new_styles_blob = b""

    body = bytearray()
    body += struct.pack("<HHIIIIII", CHUNK_STRING_POOL, sp_header, 0, str_count,
                        style_count, flags, new_strings_start, new_styles_start)
    for o in new_offsets:
        body += struct.pack("<I", o)
    for o in new_style_offsets:
        body += struct.pack("<I", o)
    body += new_blob
    body += new_styles_blob
    struct.pack_into("<I", body, 4, len(body))
    while len(body) % 4:
        body.append(0)
    struct.pack_into("<I", body, 4, len(body))

    out = bytearray(data[:pos]) + body + data[pos + csize:]
    struct.pack_into("<I", out, 4, len(out))
    return bytes(out), hits


def main():
    if len(sys.argv) != 5:
        raise SystemExit(__doc__)
    src, dst, old, new = sys.argv[1:5]
    data = open(src, "rb").read()
    out, hits = patch(data, old, new)
    open(dst, "wb").write(out)
    print("patched %d occurrence(s): %s -> %s; size %d -> %d" % (hits, old, new, len(data), len(out)))


if __name__ == "__main__":
    main()

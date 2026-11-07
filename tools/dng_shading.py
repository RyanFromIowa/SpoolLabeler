import struct

import numpy as np
from PIL import TiffImagePlugin


def read_directory(path):
    with path.open("rb") as stream:
        header = stream.read(8)
        if header[:4] not in (b"II*\0", b"MM\0*"):
            raise ValueError("Expected a classic TIFF DNG")
        directory = TiffImagePlugin.ImageFileDirectory_v2(header)
        stream.seek(int.from_bytes(header[4:8], "little" if header[:2] == b"II" else "big"))
        directory.load(stream)
        if directory.next or 330 in directory:
            raise ValueError("Experimental decoder supports one full-frame RAW IFD only")
        return dict(directory)


def gain_maps(payload):
    if len(payload) < 4:
        raise ValueError("Truncated opcode count")
    count = struct.unpack_from(">I", payload)[0]
    offset = 4
    maps = []
    for _ in range(count):
        if offset + 16 > len(payload):
            raise ValueError("Truncated opcode header")
        identifier, version, flags, size = struct.unpack_from(">4I", payload, offset)
        offset += 16
        if identifier != 9 or version > 0x01030000 or flags & ~1 or size < 76 or offset + size > len(payload):
            raise ValueError("Unsupported or malformed stage-2 opcode; nothing is silently skipped")
        fields = struct.unpack_from(">10I4dI", payload, offset)
        top, left, bottom, right, plane, planes, row_pitch, col_pitch, rows, columns = fields[:10]
        spacing_y, spacing_x, origin_y, origin_x, map_planes = fields[10:]
        if not (top < bottom and left < right and plane == 0 and planes == 1 and row_pitch > 0 and col_pitch > 0 and rows > 0 and columns > 0 and map_planes == 1):
            raise ValueError("Expected a non-empty single-plane mosaic GainMap")
        if not np.isfinite(fields[10:14]).all() or spacing_y <= 0 or spacing_x <= 0:
            raise ValueError("Invalid GainMap spacing/origin")
        if size != 76 + rows * columns * 4:
            raise ValueError("GainMap dimensions do not match its payload")
        values = np.frombuffer(payload, dtype=">f4", count=rows * columns, offset=offset + 76).reshape(rows, columns).astype(np.float32)
        if not np.isfinite(values).all() or np.any(values < 0):
            raise ValueError("Invalid GainMap gains")
        maps.append({"area": (top, left, bottom, right), "pitch": (row_pitch, col_pitch), "spacing": (spacing_y, spacing_x), "origin": (origin_y, origin_x), "values": values})
        offset += size
    if offset != len(payload):
        raise ValueError("Trailing opcode data")
    return maps


def interpolate_gains(shape, maps):
    height, width = shape
    output = np.ones(shape, dtype=np.float32)
    for gain_map in maps:
        top, left, bottom, right = gain_map["area"]
        if bottom > height or right > width:
            raise ValueError("GainMap area is outside the full RAW image")
        row_pitch, col_pitch = gain_map["pitch"]
        rows = np.arange(top, bottom, row_pitch)
        columns = np.arange(left, right, col_pitch)
        values = gain_map["values"]
        vertical = np.clip(((rows + 0.5) / height - gain_map["origin"][0]) / gain_map["spacing"][0], 0, values.shape[0] - 1)
        horizontal = np.clip(((columns + 0.5) / width - gain_map["origin"][1]) / gain_map["spacing"][1], 0, values.shape[1] - 1)
        lower_y, lower_x = vertical.astype(int), horizontal.astype(int)
        upper_y = np.minimum(lower_y + 1, values.shape[0] - 1)
        upper_x = np.minimum(lower_x + 1, values.shape[1] - 1)
        weight_y, weight_x = (vertical - lower_y)[:, None], (horizontal - lower_x)[None, :]
        upper = values[np.ix_(lower_y, lower_x)] * (1 - weight_x) + values[np.ix_(lower_y, upper_x)] * weight_x
        lower = values[np.ix_(upper_y, lower_x)] * (1 - weight_x) + values[np.ix_(upper_y, upper_x)] * weight_x
        output[np.ix_(rows, columns)] *= upper * (1 - weight_y) + lower * weight_y
    return output


def shading_inputs(path, shape, colors):
    tags = read_directory(path)
    height, width = shape
    if (tags.get(256), tags.get(257)) != (width, height) or tuple(tags.get(50829, ())) != (0, 0, height, width):
        raise ValueError("Only an uncropped, full active-area mosaic is supported")
    if tags.get(262) != 32803 or tuple(tags.get(50713, ())) != (2, 2):
        raise ValueError("Expected Bayer CFA with a 2x2 black-level tile")
    if any(tag in tags for tag in (50712, 50715, 50716, 51008)):
        raise ValueError("Linearization, black deltas and stage-1 opcodes are not supported")
    levels = np.asarray(tags[50714], dtype=float).reshape(2, 2)
    black = [None] * (int(colors.max()) + 1)
    for row in range(2):
        for column in range(2):
            code = int(colors[row, column])
            if not np.all(colors[row::2, column::2] == code):
                raise ValueError("Non-repeating Bayer layout")
            if black[code] is not None and black[code] != levels[row, column]:
                raise ValueError("Distinct black levels require distinct CFA channel codes")
            black[code] = float(levels[row, column])
    if any(value is None or not np.isfinite(value) for value in black):
        raise ValueError("Incomplete or invalid black levels")
    maps = gain_maps(bytes(tags.get(51009, b"\0\0\0\0")))
    gains = interpolate_gains(shape, maps)
    metadata = {"gain_map_count": len(maps), "gain_min": float(gains.min()), "gain_max": float(gains.max()), "stage_3_opcodes_present_not_applied": 51022 in tags, "scope": "Fractional black levels and stage-2 GainMaps only; not a full DNG renderer"}
    return black, gains, metadata

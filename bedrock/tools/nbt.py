"""Writes little endian NBT and .mcstructure files, and reads the structure files of the Java version."""
import gzip, struct


class Byte(int): pass
class Short(int): pass
class Float(float): pass


def text(value):
    data = value.encode()
    return struct.pack("<H", len(data)) + data


class Ints(list):
    """A list of integers that is written in one go."""


def tag(value):
    if isinstance(value, (bool, Byte)): return 1, struct.pack("<b", value)
    if isinstance(value, Short): return 2, struct.pack("<h", value)
    if isinstance(value, int): return 3, struct.pack("<i", value)
    if isinstance(value, float): return 5, struct.pack("<f", value)
    if isinstance(value, str): return 8, text(value)
    if isinstance(value, Ints): return 9, struct.pack(f"<bi{len(value)}i", 3, len(value), *value)
    if isinstance(value, dict):
        return 10, b"".join(bytes([kind]) + text(key) + data for key, (kind, data) in ((k, tag(v)) for k, v in value.items())) + b"\0"
    parts = [tag(v) for v in value]
    return 9, bytes([parts[0][0] if parts else 0]) + struct.pack("<i", len(parts)) + b"".join(data for _, data in parts)


BLOCK_VERSION = 1 << 24 | 26 << 16 | 70 << 8


def structure(size, blocks, water=(), entities=None):
    """blocks: (x, y, z) -> (name, states). entities: (x, y, z) -> data of a block entity."""
    sx, sy, sz = size
    palette, order = {}, []
    layers = [Ints([-1] * (sx * sy * sz)), Ints([-1] * (sx * sy * sz))]

    def index(block):
        key = (block[0], tuple(sorted(block[1].items())))
        if key not in palette:
            palette[key] = len(order)
            order.append({"name": block[0], "states": dict(sorted(block[1].items())), "version": BLOCK_VERSION})
        return palette[key]

    at = lambda x, y, z: (x * sy + y) * sz + z
    for pos, block in blocks.items(): layers[0][at(*pos)] = index(block)
    for pos in water: layers[1][at(*pos)] = index(("minecraft:water", {"liquid_depth": 0}))
    data = {str(at(*pos)): {"block_entity_data": {**entity, "x": pos[0], "y": pos[1], "z": pos[2]}} for pos, entity in (entities or {}).items()}
    return b"\x0a\0\0" + tag({
        "format_version": 1, "size": list(size), "structure_world_origin": [0, 0, 0],
        "structure": {"block_indices": layers, "entities": [], "palette": {"default": {"block_palette": order, "block_position_data": data}}},
    })[1]


def read_java(path):
    """A structure file of the Java version."""
    data, pos = gzip.decompress(path.read_bytes()), 0

    def number(form):
        nonlocal pos
        value, = struct.unpack_from(">" + form, data, pos)
        pos += struct.calcsize(form)
        return value

    def string():
        nonlocal pos
        length = number("H")
        pos += length
        return data[pos - length:pos].decode("utf-8", "replace")

    def value(kind):
        if kind < 7: return number("_bhiqfd"[kind])
        if kind == 8: return string()
        if kind == 9:
            inner = number("b")
            return [value(inner) for _ in range(number("i"))]
        if kind == 10:
            result = {}
            while inner := number("b"):
                name = string()
                result[name] = value(inner)
            return result
        return [number({7: "b", 11: "i", 12: "q"}[kind]) for _ in range(number("i"))]

    kind = number("b")
    string()
    return value(kind)

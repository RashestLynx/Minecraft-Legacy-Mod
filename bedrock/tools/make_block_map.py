"""Makes block_map.json: how the vanilla blocks in the exported structures are called in Bedrock Edition.

usage: make_block_map.py <pieces.json> <blocks.nbt> <blocks.json>
blocks.nbt is from github.com/GeyserMC/mappings (MIT), blocks.json is the "blocks" report of the same Minecraft version.
"""
import gzip, json, re, struct, sys
from pathlib import Path


def read_nbt(data):
    """Keeps the types of numbers: [type, value]."""
    pos = 0

    def take(fmt):
        nonlocal pos
        value = struct.unpack_from(fmt, data, pos)[0]
        pos += struct.calcsize(fmt)
        return value

    def string():
        nonlocal pos
        length = take(">H")
        pos += length
        return data[pos - length:pos].decode()

    def tag(kind):
        if kind == 8: return string()
        if kind == 9:
            inner = take(">b")
            return [tag(inner) for _ in range(take(">i"))]
        if kind == 10:
            result = {}
            while (inner := take(">b")) != 0:
                name = string()
                result[name] = tag(inner)
            return result
        return [{1: "byte", 2: "short", 3: "int"}[kind], take({1: ">b", 2: ">h", 3: ">i"}[kind])]

    kind = take(">b")
    string()
    return tag(kind)


def parse(text):
    match = re.fullmatch(r"([a-z0-9_:]+)(?:\[(.*)\])?", text)
    return match[1], dict(p.split("=") for p in match[2].split(",")) if match[2] else {}


def main(pieces, mappings, report):
    data = Path(mappings).read_bytes()
    bedrock = read_nbt(gzip.decompress(data) if data[:2] == b"\x1f\x8b" else data)["bedrock_mappings"]
    ids = {}
    for name, block in json.loads(Path(report).read_text()).items():
        for state in block["states"]:
            ids[name, frozenset(state.get("properties", {}).items())] = state["id"]
    used = {state for piece in json.loads(Path(pieces).read_text()).values() for state in piece["palette"]}
    # convert.py puts these below plants.
    used |= {"minecraft:grass_block[snowy=false]", "minecraft:farmland[moisture=7]"}
    result = {}
    for text in sorted(used):
        name, properties = parse(text)
        if name.startswith("legacystructures:"): continue
        entry = bedrock[ids[name, frozenset(properties.items())]]
        result[text] = [entry.get("bedrock_identifier", name.split(":")[1]), entry.get("state", {})]
    out = Path(__file__).with_name("block_map.json")
    out.write_text("{\n" + ",\n".join(f"{json.dumps(k)}: {json.dumps(v, separators=(',', ':'))}" for k, v in result.items()) + "\n}\n")
    print(len(result), "blocks")


main(*sys.argv[1:])

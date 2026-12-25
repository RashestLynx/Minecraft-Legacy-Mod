"""Turns Java block models into Bedrock geometry, with the rotation of the block state already applied."""
import json, zipfile
from pathlib import Path

DIRECTIONS = {"down": (0, -1, 0), "up": (0, 1, 0), "north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0)}
NAMES = {v: k for k, v in DIRECTIONS.items()}


class Assets:
    def __init__(self, folders, jar):
        self.folders, self.jar = [Path(f) for f in folders], zipfile.ZipFile(jar)

    def read(self, kind, name, suffix):
        namespace, _, path = name.rpartition(":")
        file = f"{namespace or 'minecraft'}/{kind}/{path}{suffix}"
        for folder in self.folders:
            if (folder / file).exists(): return (folder / file).read_bytes()
        return self.jar.read("assets/" + file)

    def model(self, name):
        data = json.loads(self.read("models", name, ".json"))
        if "parent" in data and not data["parent"].startswith("builtin"):
            parent = self.model(data["parent"])
            textures = {**parent.get("textures", {}), **data.get("textures", {})}
            data = {**parent, **data, "textures": textures}
        return data

    def variants(self, block):
        return json.loads(self.read("blockstates", block, ".json"))


def corners(face, a, b):
    """The corners of a face as seen from outside: top left, top right, bottom right, bottom left."""
    (x1, y1, z1), (x2, y2, z2) = a, b
    return {
        "north": [(x2, y2, z1), (x1, y2, z1), (x1, y1, z1), (x2, y1, z1)], "south": [(x1, y2, z2), (x2, y2, z2), (x2, y1, z2), (x1, y1, z2)],
        "west": [(x1, y2, z1), (x1, y2, z2), (x1, y1, z2), (x1, y1, z1)], "east": [(x2, y2, z2), (x2, y2, z1), (x2, y1, z1), (x2, y1, z2)],
        "up": [(x1, y2, z1), (x2, y2, z1), (x2, y2, z2), (x1, y2, z2)], "down": [(x1, y1, z2), (x2, y1, z2), (x2, y1, z1), (x1, y1, z1)],
    }[face]


def default_uv(face, a, b):
    (x1, y1, z1), (x2, y2, z2) = a, b
    return {"north": [16 - x2, 16 - y2, 16 - x1, 16 - y1], "south": [x1, 16 - y2, x2, 16 - y1], "west": [z1, 16 - y2, z2, 16 - y1],
            "east": [16 - z2, 16 - y2, 16 - z1, 16 - y1], "up": [x1, z1, x2, z2], "down": [x1, 16 - z2, x2, 16 - z1]}[face]


def turn(vector, x, y):
    """The rotation of a block state: first around x, then around y, in steps of 90 degrees."""
    vx, vy, vz = vector
    for _ in range(x // 90 % 4): vy, vz = vz, -vy
    for _ in range(y // 90 % 4): vx, vz = -vz, vx
    return vx, vy, vz


def bake(model, x=0, y=0, uvlock=False):
    """The elements of a model, turned. Coordinates are still those of Java."""
    point = lambda p: tuple(round(v + 8, 4) for v in turn([c - 8 for c in p], x, y))
    result = []
    for element in model.get("elements", []):
        a, b = element["from"], element["to"]
        p, q = point(a), point(b)
        low, high = tuple(map(min, p, q)), tuple(map(max, p, q))
        faces = {}
        for name, face in element["faces"].items():
            texture = face["texture"]
            while texture.startswith("#"): texture = model["textures"][texture[1:]]
            if isinstance(texture, dict): texture = texture["sprite"]
            new = NAMES[turn(DIRECTIONS[name], x, y)]
            if uvlock:
                faces[new] = (texture, default_uv(new, low, high), 0)
                continue
            u1, v1, u2, v2 = face.get("uv") or default_uv(name, a, b)
            base = [(u1, v1), (u2, v1), (u2, v2), (u1, v2)]
            steps = face.get("rotation", 0) // 90
            old = [base[(i - steps) % 4] for i in range(4)]
            uvs = {}
            for i, corner in enumerate(corners(name, a, b)): uvs.setdefault(point(corner), old[i])
            now = [uvs[c] for c in corners(new, low, high)]
            for steps in range(4):
                (u1, v1), (u2, v2) = now[steps % 4], now[(steps + 2) % 4]
                if now[(steps + 1) % 4] == (u2, v1) and now[(steps + 3) % 4] == (u1, v2):
                    faces[new] = (texture, [u1, v1, u2, v2], steps * 90)
                    break
            else:
                raise ValueError(f"Can not turn {name}: {now}")
        rotation = None
        if element.get("rotation", {}).get("angle"):
            r = element["rotation"]
            axis = turn({"x": (1, 0, 0), "y": (0, 1, 0), "z": (0, 0, 1)}[r["axis"]], x, y)
            index = next(i for i in range(3) if axis[i])
            rotation = (point(r["origin"]), index, r["angle"] * axis[index])
        result.append((low, high, faces, rotation))
    return result


def cube(element, materials):
    """Bedrock looks at blocks from the other side: x is mirrored and measured from the middle."""
    low, high, faces, rotation = element
    result = {"origin": [8 - high[0], low[1], low[2] - 8], "size": [high[i] - low[i] for i in range(3)]}
    if rotation:
        (px, py, pz), axis, angle = rotation
        turned = [0, 0, 0]
        turned[axis] = angle if axis == 2 else -angle
        result["pivot"], result["rotation"] = [8 - px, py, pz - 8], turned
    result["uv"] = {}
    for name, (texture, (u1, v1, u2, v2), turned) in faces.items():
        uv, size = [u1, v1], [u2 - u1, v2 - v1]
        if name in ("up", "down"): uv, size = [u2, v2], [u1 - u2, v1 - v2]
        face = {"uv": uv, "uv_size": size, "material_instance": materials[texture]}
        if turned: face["uv_rotation"] = turned
        result["uv"][name] = face
    return result


def is_full_cube(elements):
    """Whether the game's own full block looks the same, which is faster because hidden sides are left out."""
    if len(elements) != 1: return False
    low, high, faces, rotation = elements[0]
    return low == (0, 0, 0) and high == (16, 16, 16) and not rotation and len(faces) == 6 and all(uv == [0, 0, 16, 16] and not r for _, uv, r in faces.values())

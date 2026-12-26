"""Makes the Bedrock versions of the mod's own blocks from their Java models."""
import io, itertools, json
from pathlib import Path

from models import bake, cube, is_full_cube

NS = "legacystructures:"
CARDINAL = "minecraft:cardinal_direction"
SIDES = ("north", "south", "west", "east")
FALSE_TRUE = (False, True)
DESTINATIONS = {"overworld": 0x9B30FF, "library": 0xC08040, "nothing": 0xB0B0B0, "ant": 0xFF4040, "last_page": 0xE8D8A0,
                "perfection": 0x8FD0FF, "bridges": 0xE8F0A0, "terminal": 0x20E020, "isolation": 0x805030, "llama": 0x80C0F0, "missing": 0xFFD040, "content": 0x40B040, "hub": 0x6060FF}


def flag(state, on, off):
    return (state, {False: off, True: on})


def facing(offset=0, prop="facing"):
    return (CARDINAL, {side: {prop: side} for side in SIDES}), {"minecraft:placement_direction": {"enabled_states": [CARDINAL], "y_rotation_offset": offset}}


HALF = ("minecraft:vertical_half", {"bottom": {"half": "bottom"}, "top": {"half": "top"}})
HALF_TRAIT = {"minecraft:placement_position": {"enabled_states": ["minecraft:vertical_half"]}}
CONNECT_TRAIT = {"minecraft:connection": {"enabled_states": ["minecraft:cardinal_connections"]}}


def kinds():
    """How the Java properties of every kind of block are expressed: the states, traits and components."""
    look, look_trait = facing()
    away, away_trait = facing(180)
    connect = [flag(f"minecraft:connection_{side}", {side: "true"}, {side: "false"}) for side in SIDES]
    wall = [flag(f"minecraft:connection_{side}", {side: "low"}, {side: "none"}) for side in SIDES]
    open_ = flag(NS + "open", {"open": "true"}, {"open": "false"})
    return {
        "plain": ([], {}, {}),
        "stairs": ([look, ("minecraft:corner", {c: {"shape": "straight" if c == "none" else c} for c in ("none", "inner_left", "inner_right", "outer_left", "outer_right")}), HALF],
                   {"minecraft:placement_direction": {"enabled_states": ["minecraft:corner_and_cardinal_direction"], "blocks_to_corner_with": ["minecraft:oak_stairs"]}, **HALF_TRAIT}, {}),
        "slab": ([("minecraft:vertical_half", {"bottom": {"type": "bottom"}, "top": {"type": "top"}}), flag(NS + "double", {"type": "double"}, {})], HALF_TRAIT, {NS + "slab": {}}),
        "wall": ([*wall, flag(NS + "tall", {}, {}), flag(NS + "post", {"up": "true"}, {"up": "false"})], CONNECT_TRAIT, {}),
        "fence": (connect, CONNECT_TRAIT, {}),
        "fence_gate": ([look, open_, flag(NS + "in_wall", {"in_wall": "true"}, {"in_wall": "false"})], look_trait, {NS + "openable": {"sound": "fence_gate"}}),
        "door": ([look, ("minecraft:multi_block_part", {0: {"half": "lower"}, 1: {"half": "upper"}}), open_, flag(NS + "hinge_right", {"hinge": "right"}, {"hinge": "left"})],
                 {**look_trait, "minecraft:multi_block": {"enabled_states": ["minecraft:multi_block_part"], "parts": 2, "direction": "up"}}, {NS + "openable": {"sound": "wooden_door"}, "minecraft:movable": {"movement_type": "popped"}}),
        "trapdoor": ([away, HALF, open_], {**away_trait, **HALF_TRAIT}, {NS + "openable": {"sound": "wooden_trapdoor"}}),
        "button": ([("minecraft:block_face", {"up": {"face": "floor", "facing": "north"}, "down": {"face": "ceiling", "facing": "north"}, **{s: {"face": "wall", "facing": s} for s in SIDES}}),
                    flag(NS + "powered", {"powered": "true"}, {"powered": "false"})], {"minecraft:placement_position": {"enabled_states": ["minecraft:block_face"]}}, {NS + "button": {}}),
        "pressure_plate": ([flag(NS + "powered", {"powered": "true"}, {"powered": "false"})], {}, {NS + "pressure_plate": {}, "minecraft:tick": {"interval_range": [5, 5], "looping": True}}),
        "pillar": ([("minecraft:block_face", {"up": {"axis": "y"}, "down": {"axis": "y"}, "north": {"axis": "z"}, "south": {"axis": "z"}, "west": {"axis": "x"}, "east": {"axis": "x"}})],
                   {"minecraft:placement_position": {"enabled_states": ["minecraft:block_face"]}}, {}),
        "facing": ([away], away_trait, {}),
        "ant": ([look], look_trait, {NS + "ant": {}, "minecraft:tick": {"interval_range": [1, 1], "looping": True}}),
        "frying_table": ([away, flag(NS + "lit", {"lit": "true"}, {"lit": "false"})], away_trait, {}),
        "farmland": ([flag(NS + "moist", {"moisture": "7"}, {"moisture": "0"})], {}, {}),
        "snowy": ([flag(NS + "snowy", {"snowy": "true"}, {"snowy": "false"})], {}, {}),
        "falling": ([flag(NS + "falling", {"falling": "true"}, {"falling": "false"})], {}, {}),
        "roots": ([flag(NS + side, {side: "true"}, {side: "false"}) for side in (*SIDES, "up", "down")], {}, {}),
        "portal": ([(NS + "axis", {"x": {"axis": "x"}, "z": {"axis": "z"}}), (NS + "destination", {d: {"destination": d} for d in DESTINATIONS})], {}, {NS + "funky_portal": {}}),
    }


KINDS = kinds()
SPECIAL = {"ant": "ant", "book_box": "facing", "neither_portal": "portal", "copper_spleaves": "falling", "peelgrass_block": "snowy", "poison_farmland": "farmland",
           "strong_roots": "roots", "frying_table": "frying_table", "potato_stem": "pillar", "potato_pedicule": "pillar"}
# Gray textures that get the color of the biome, like the leaves of other trees.
BIOME_TINT = {"potato_leaves": "default_foliage"}
CUTOUT = ("spleaves", "leaves", "roots", "pedicule", "door", "pedestal", "frying_table")
SOUNDS = {"potato_": "wood", "terredepomme": "gravel", "gravtater": "gravel", "peelgrass": "grass", "poison_path": "grass", "poison_farmland": "gravel", "lime_": "moss_block",
          "leaves": "grass", "copper_": "grass", "book_box": "wood", "neither": "glass", "roots": "wood", "fruit": "nether_wart"}
TIMES = {"leaves": 0.2, "spleaves": 0.2, "terredepomme": 0.5, "gravtater": 0.6, "peelgrass": 0.6, "poison_": 0.6, "lime_": 0.1, "fruit": 1.0, "potato_": 2.0, "book_box": 1.5}


def kind(name):
    if name in SPECIAL: return SPECIAL[name]
    for suffix in ("stairs", "slab", "wall", "fence_gate", "fence", "trapdoor", "door", "button", "pressure_plate"):
        if name.endswith("_" + suffix): return suffix
    return "plain"


def pick(table, name, default):
    return next((value for key, value in table.items() if key in name), default)


def to_bedrock(name, properties):
    """The states for a Java block state."""
    result = {}
    for state, values in KINDS[kind(name)][0]:
        if state == NS + "tall":
            result[state] = "tall" in properties.values()
            continue
        properties_low = {k: "low" if v == "tall" else v for k, v in properties.items()}
        if state == NS + "moist": properties_low = {"moisture": "7" if properties.get("moisture") == "7" else "0"}
        matches = [value for value, wanted in values.items() if wanted and all(properties_low.get(k) == v for k, v in wanted.items())]
        result[state] = matches[0] if matches else False
        if kind(name) == "slab" and state == "minecraft:vertical_half" and not matches: result[state] = "bottom"
    return result


class Generator:
    def __init__(self, assets, language, behavior, resources, standins):
        self.standins = standins
        self.assets, self.language, self.behavior, self.resources = assets, language, Path(behavior), Path(resources)
        self.textures, self.sounds, self.animated, self.names = {}, {}, [], []

    def texture(self, name, tint=None):
        """Copies a texture and returns what it is called in the atlas."""
        from PIL import Image
        path = name.split(":")[-1].removeprefix("block/")
        key = f"legacystructures_{path}" + (f"_{tint}" if tint else "")
        if key in self.textures: return key
        if name.startswith(NS) and path in self.standins:
            texture = f"textures/blocks/{self.standins[path]}"
            self.textures[key] = {"textures": {"path": texture, "tint_color": f"#{DESTINATIONS[tint]:06x}"} if tint else texture}
            if path == "neither_portal": self.animated.append({"flipbook_texture": texture, "atlas_tile": key, "ticks_per_frame": 1})
            return key
        image = Image.open(io.BytesIO(self.assets.read("textures", name, ".png"))).convert("RGBA")
        if tint:
            color = DESTINATIONS[tint]
            channels = image.split()
            image = Image.merge("RGBA", [c.point(lambda v, f=(color >> shift & 255) / 255: int(v * f)) for c, shift in zip(channels, (16, 8, 0))] + [channels[3]])
        folder = self.resources / "textures/blocks/legacystructures"
        folder.mkdir(parents=True, exist_ok=True)
        image.save(folder / f"{key.removeprefix('legacystructures_')}.png")
        self.textures[key] = {"textures": f"textures/blocks/legacystructures/{key.removeprefix('legacystructures_')}"}
        if image.height > image.width:
            try:
                time = json.loads(self.assets.read("textures", name, ".png.mcmeta"))["animation"].get("frametime", 1)
            except KeyError:
                time = 1
            self.animated.append({"flipbook_texture": self.textures[key]["textures"], "atlas_tile": key, "ticks_per_frame": time})
        return key

    def look(self, name, properties):
        """[(elements, condition)] for the Java properties. Parts that depend on states get a condition instead."""
        data = self.assets.variants(NS + name)
        apply = lambda a: bake(self.assets.model((a := a[0] if isinstance(a, list) else a)["model"]), a.get("x", 0), a.get("y", 0), a.get("uvlock", False))
        if "variants" in data:
            for key, value in data["variants"].items():
                if all(properties.get(p.split("=")[0]) == p.split("=")[1] for p in key.split(",") if p): return apply(value)
            raise KeyError(f"{name} {properties}")
        result = []
        for part in data["multipart"]:
            when = part.get("when", {})
            if all(str(properties.get(k)) in str(v).split("|") for k, v in when.items()): result += apply(part["apply"])
        return result

    def block(self, name):
        states, traits, components = KINDS[kind(name)]
        method = "blend" if name == "neither_portal" else "alpha_test" if any(c in name for c in CUTOUT) else "opaque"
        geometries, permutations, looks = {}, [], {}

        def visual(properties, tint):
            # A wall without a post or sides can not exist in Java Edition.
            elements = self.look(name, properties) or self.look(name, {**properties, "up": "true"})
            textures = sorted({face[0] for element in elements for face in element[2].values()})
            if is_full_cube(elements):
                instances = {side: self.texture(face[0], tint) for side, face in elements[0][2].items()}
                shown = {"minecraft:geometry": "minecraft:geometry.full_block"}
                same = len(set(instances.values())) == 1
                materials = {"*": instances["up"]} if same else {"*": instances["north"], **instances}
            else:
                materials = {f"t{i}": texture for i, texture in enumerate(textures)}
                cubes = [cube(e, {v: k for k, v in materials.items()}) for e in elements]
                key = json.dumps(cubes)
                identifier = geometries.setdefault(key, (f"geometry.legacystructures.{name}_{len(geometries)}", cubes))[0]
                shown = {"minecraft:geometry": identifier}
                materials = {k: self.texture(v, tint) for k, v in materials.items()}
                materials["*"] = next(iter(materials.values()))
            shown["minecraft:material_instances"] = {k: {"texture": v, "render_method": method, **({} if method == "opaque" else {"ambient_occlusion": 0.0, "face_dimming": method != "blend"}), **({"tint_method": BIOME_TINT[name]} if name in BIOME_TINT else {})}
                                                     for k, v in materials.items()}
            boxes = [{"origin": [8 - e[1][0], e[0][1], e[0][2] - 8], "size": [e[1][i] - e[0][i] for i in range(3)]} for e in elements if not e[3] and all(e[1][i] > e[0][i] for i in range(3))]
            return shown, boxes

        for values in itertools.product(*(v.items() for _, v in states)):
            properties = {}
            for _, wanted in values: properties.update(wanted)
            if kind(name) == "wall" and values[4][0]: properties = {k: "tall" if v == "low" else v for k, v in properties.items()}
            tint = properties.pop("destination", None)
            shown, boxes = visual(properties, tint)
            self.collision(name, properties, shown, boxes)
            condition = " && ".join(f"q.block_state('{state}') == {json.dumps(value) if not isinstance(value, str) else repr(value)}" for (state, _), (value, _) in zip(states, values))
            if kind(name) in ("button", "pressure_plate"):
                shown["minecraft:redstone_producer"] = {"power": 15 if properties["powered"] == "true" else 0, "strongly_powered_face": "down", "connected_faces": ["down", "up", "north", "south", "east", "west"]}
            permutations.append({"condition": condition, "components": shown})
        description = {"identifier": NS + name, "menu_category": {"category": "none" if name == "neither_portal" else "construction"}}
        own = {state: list(values) for state, values in states if state.startswith(NS)}
        if NS + "post" in own: own[NS + "post"] = [True, False]
        if own: description["states"] = own
        if traits: description["traits"] = traits
        time = pick(TIMES, name, 1.5)
        base = {"minecraft:display_name": f"tile.{NS}{name}.name", "minecraft:destructible_by_mining": False if name == "neither_portal" else {"seconds_to_destroy": time},
                "minecraft:destructible_by_explosion": False if name == "neither_portal" else {"explosion_resistance": 6 if time == 1.5 else 1}, **components}
        if method != "opaque" or kind(name) not in ("plain", "facing", "ant", "snowy", "pillar"): base["minecraft:light_dampening"] = 0
        if name == "neither_portal": base["minecraft:light_emission"] = 11
        if kind(name) == "fence": base["minecraft:tags"] = ["legacystructures:fence"]
        base.update(permutations[0]["components"])
        block = {"description": description, "components": base}
        if len(permutations) > 1: block["permutations"] = permutations
        self.write(self.behavior / f"blocks/{name}.json", {"format_version": "1.26.20", "minecraft:block": block})
        if geometries:
            self.write(self.resources / f"models/blocks/legacystructures/{name}.geo.json", {"format_version": "1.21.0", "minecraft:geometry": [
                {"description": {"identifier": identifier, "texture_width": 16, "texture_height": 16, "visible_bounds_width": 3, "visible_bounds_height": 3, "visible_bounds_offset": [0, 0.5, 0]},
                 "bones": [{"name": "block", "cubes": cubes}]} for identifier, cubes in geometries.values()]})
        self.sounds[NS + name] = {"sound": pick(SOUNDS, name, "stone")}
        self.names.append(name)
        return len(permutations)

    def collision(self, name, properties, shown, boxes):
        what = kind(name)
        everything = lambda bs: {"origin": [min(b["origin"][i] for b in bs) for i in range(3)], "size": [max(b["origin"][i] + b["size"][i] for b in bs) - min(b["origin"][i] for b in bs) for i in range(3)]}
        if name == "neither_portal":
            shown["minecraft:collision_box"] = False
            shown["minecraft:selection_box"] = {"origin": [-8, 0, -2], "size": [16, 16, 4]} if properties["axis"] == "x" else {"origin": [-2, 0, -8], "size": [4, 16, 16]}
        elif what in ("fence", "wall"):
            width = 2 if what == "fence" else 4
            parts = [{"origin": [-width, 0, -width], "size": [width * 2, 16, width * 2]}] if what == "fence" or properties["up"] == "true" else []
            arm = 2 if what == "fence" else 3
            ends = {"north": ([-arm, 0, -8], [arm * 2, 16, 8]), "south": ([-arm, 0, 0], [arm * 2, 16, 8]), "west": ([0, 0, -arm], [8, 16, arm * 2]), "east": ([-8, 0, -arm], [8, 16, arm * 2])}
            parts += [{"origin": o, "size": s} for side, (o, s) in ends.items() if properties[side] not in ("false", "none")]
            parts = parts or [{"origin": [-width, 0, -width], "size": [width * 2, 16, width * 2]}]
            shown["minecraft:selection_box"] = everything(parts)
            shown["minecraft:collision_box"] = [{"origin": p["origin"], "size": [p["size"][0], 24, p["size"][2]]} for p in parts]
        elif what == "fence_gate":
            shown["minecraft:selection_box"] = everything(boxes)
            box = everything(boxes)
            shown["minecraft:collision_box"] = False if properties["open"] == "true" else {"origin": [box["origin"][0], 0, box["origin"][2]], "size": [box["size"][0], 24, box["size"][2]]}
        elif what in ("button", "pressure_plate"):
            shown["minecraft:collision_box"] = False
            shown["minecraft:selection_box"] = everything(boxes)
        elif what == "roots" or name == "potato_pedicule":
            box = everything(boxes) if boxes else {"origin": [-4, 0, -4], "size": [8, 16, 8]}
            shown["minecraft:collision_box"] = shown["minecraft:selection_box"] = box
        elif what == "stairs":
            shown["minecraft:collision_box"] = boxes
        elif what in ("slab", "trapdoor", "door", "farmland") or name == "poison_path":
            shown["minecraft:collision_box"] = shown["minecraft:selection_box"] = everything(boxes)

    @staticmethod
    def write(path, data):
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(data, separators=(",", ":")))

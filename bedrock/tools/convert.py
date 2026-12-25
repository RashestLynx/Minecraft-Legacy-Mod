"""Turns what the exporter wrote, and the blocks of the mod, into the generated half of the add-on.

usage: convert.py <export folder> <legacystructures_originals folder, or "none"> <client.jar> <items.json>
With "none" the result has nothing from Mojang's own files in it: the structures in FROM_FILES are left out, and the blocks
of the Easter egg dimensions and of the lunar base use textures that every Bedrock Edition has.
items.json is from github.com/GeyserMC/mappings (MIT). Needs Pillow.
"""
import collections, json, re, shutil, sys
from pathlib import Path

import nbt
from custom_blocks import Generator, NS, kind, to_bedrock
from models import Assets
from nbt import Byte, Short

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "generated"
BP, RP = OUT / "behavior_pack", OUT / "resource_pack"
BLOCK_MAP = json.loads(Path(__file__).with_name("block_map.json").read_text())
VANILLA_LOOT = Path(__file__).with_name("vanilla_loot.txt").read_text().split()
GROUND = 64
ENTITIES = {"villager": "villager_v2", "zombie_villager": "zombie_villager_v2"}
COLORS = "white orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black".split()
POTIONS = {"water": 0, "mundane": 1, "thick": 3, "awkward": 4, "healing": 21, "strong_healing": 22, "weakness": 34, "long_weakness": 35}
PATTERNS = {"triangle_top": "tt", "triangle_bottom": "bt"}
AIR = ("minecraft:air", {})


def parse(text):
    match = re.fullmatch(r"([a-z0-9_:]+)(?:\[(.*)\])?", text)
    return match[1], dict(p.split("=") for p in match[2].split(",")) if match[2] else {}


def convert_state(text):
    """-> ((name, states), is waterlogged, java name, java properties)"""
    name, properties = parse(text)
    if name.startswith(NS):
        block = (name, {k: Byte(v) if isinstance(v, bool) else v for k, v in to_bedrock(name[len(NS):], properties).items()})
    else:
        bedrock, states = BLOCK_MAP[text]
        block = ("minecraft:" + bedrock, {k: v if isinstance(v, str) else {"byte": Byte, "int": int}[v[0]](v[1]) for k, v in states.items()})
    return block, properties.get("waterlogged") == "true", name.split(":")[1], properties


class Items:
    def __init__(self, path):
        self.map = {}
        data = json.loads(Path(path).read_text())
        for java, entry in (data.items() if isinstance(data, dict) else ((e["java_identifier"], e) for e in data)): self.map[java] = entry

    def get(self, java):
        entry = self.map[java]
        return entry["bedrock_identifier"], entry.get("bedrock_data", 0)


ITEMS = None


def item(stack):
    name, data = ITEMS.get(stack["id"])
    result = {"Name": name, "Count": Byte(stack.get("count", 1)), "Damage": Short(data), "WasPickedUp": Byte(0)}
    parts = stack.get("components", {})
    if "minecraft:potion_contents" in parts:
        result["Damage"] = Short(POTIONS[parts["minecraft:potion_contents"]["potion"].split(":")[1]])
    if "minecraft:written_book_content" in parts:
        book = parts["minecraft:written_book_content"]
        raw = lambda v: v["raw"] if isinstance(v, dict) else v
        result["tag"] = {"author": book["author"], "title": raw(book["title"]), "generation": 0, "xuid": "", "pages": [{"photoname": "", "text": raw(p)} for p in book["pages"]]}
    return result


def block_entity(java, properties, data):
    """The Bedrock block entity for a Java one. Most blocks make their own."""
    data = data or {}
    if java.endswith("_bed"): return {"id": "Bed", "color": Byte(COLORS.index(java[:-4]))}
    if java.startswith("potted_"):
        plant = {"cactus": ("cactus", {"age": 0}), "dandelion": ("dandelion", {})}[java[7:]]
        return {"id": "FlowerPot", "PlantBlock": {"name": "minecraft:" + plant[0], "states": plant[1], "version": nbt.BLOCK_VERSION}}
    if java.endswith("_banner"):
        return {"id": "Banner", "Base": 15 - COLORS.index(java.replace("_wall_banner", "").replace("_banner", "")), "Type": 0,
                "Patterns": [{"Color": 15 - COLORS.index(p["color"]), "Pattern": PATTERNS[p["pattern"].split(":")[1]]} for p in data.get("patterns", [])]}
    if java == "dragon_wall_head": return {"id": "Skull", "SkullType": Byte(5), "Rotation": 0.0, "MouthMoving": Byte(0), "MouthTickCount": 0}
    if java.endswith("sign"):
        lines = data["front_text"]["messages"]
        side = lambda text: {"Text": text, "SignTextColor": -16777216, "IgnoreLighting": Byte(0), "HideGlowOutline": Byte(1), "PersistFormatting": Byte(1), "TextOwner": ""}
        return {"id": "Sign", "FrontText": side("\n".join(lines).rstrip("\n")), "BackText": side(""), "IsWaxed": Byte(0)}
    if java == "spawner": return {"id": "MobSpawner", "EntityIdentifier": data["SpawnData"]["entity"]["id"]}
    if java == "dropper": return {"id": "Dropper", "CustomName": "ACME Self-Building Lunar Base", "Items": []}
    if java in ("chest", "barrel", "hopper", "brewing_stand"):
        result = {"id": {"chest": "Chest", "barrel": "Barrel", "hopper": "Hopper", "brewing_stand": "BrewingStand"}[java]}
        slot = (lambda s: Byte(0 if s == 3 else 4 if s == 4 else s + 1)) if java == "brewing_stand" else Byte
        if java == "chest": result |= {"Findable": Byte(0), "isMovable": Byte(1)}
        result["Items"] = [{**item(i), "Slot": slot(i["Slot"])} for i in data.get("Items", [])]
        if "LootTable" in data:
            result["LootTable"] = "loot_tables/" + data["LootTable"].split(":")[1] + ".json"
            result["LootTableSeed"] = 0
            # Bedrock Edition has no chests in the houses of fishers.
            if result["LootTable"].endswith("village_fisher.json"): result["LootTable"] = "loot_tables/chests/legacystructures/village_fisher.json"
            elif result["LootTable"] not in VANILLA_LOOT: raise ValueError(f"Bedrock Edition does not have {result['LootTable']}")
        return result
    return None


FROM_FILES = ("igloo_", "end_city_", "small_portal_statue", "village_potato", "colosseum", "portatol_", "mine_", "quartz_fossil")
STANDINS = Path(__file__).with_name("standins")
STANDIN_BLOCKS = {"ant": "concrete_red", "book_box": "bookshelf", "copper_spleaves": "copper_grate", "neither_portal": "portal"}
PLANTABLE = {"poison_farmland": (("wheat", "potatoes", "carrots", "beetroots"), "minecraft:farmland[moisture=7]"),
             "peelgrass_block": (("short_grass", "tall_grass", "poppy", "dandelion", "oxeye_daisy"), "minecraft:grass_block[snowy=false]")}


class Pieces:
    def __init__(self, exported):
        self.exported, self.index, self.data = exported, {}, []
        self.files, self.blocks, self.block_index, self.bytes = {}, [], {}, 0

    def block(self, state):
        block = convert_state(state)[0]
        key = json.dumps(block)
        if key not in self.block_index:
            self.block_index[key] = len(self.blocks)
            self.blocks.append([block[0], {k: bool(v) if isinstance(v, Byte) else v for k, v in block[1].items()}])
        return self.block_index[key]

    def columns(self, flat, palette):
        """Joins blocks next to each other: [x, z, to x, to z, y, block]"""
        rows = collections.defaultdict(set)
        for i in range(0, len(flat), 4):
            x, y, z, state = flat[i:i + 4]
            rows[y, self.block(palette[state])].add((x, z))
        result = []
        for (y, block), cells in sorted(rows.items()):
            while cells:
                x, z = min(cells)
                x2, z2 = x, z
                while (x, z2 + 1) in cells: z2 += 1
                while all((x2 + 1, i) in cells for i in range(z, z2 + 1)): x2 += 1
                cells -= {(i, j) for i in range(x, x2 + 1) for j in range(z, z2 + 1)}
                result += [x, z, x2, z2, y, block]
        return result

    def add(self, key, whole=False, loose=False):
        """whole: cut along chunk borders. loose: every column follows the ground."""
        if key in self.index: return self.index[key]
        source = self.exported[key]
        palette = source["palette"]
        states = [convert_state(s) for s in palette]
        blocks, flat = {}, source["blocks"]
        for i in range(0, len(flat), 4): blocks[tuple(flat[i:i + 3])] = flat[i + 3]
        for (x, y, z), state in blocks.items():
            # In Bedrock Edition no plant can stand on the blocks of an add-on.
            above = blocks.get((x, y + 1, z))
            for block, (plants, instead) in PLANTABLE.items():
                if above is None or not palette[state].startswith(NS + block) or palette[above].split("[")[0].split(":")[1] not in plants: continue
                if instead not in palette:
                    palette = [*palette, instead]
                    states.append(convert_state(instead))
                blocks[x, y, z] = palette.index(instead)
        extra = {tuple(map(int, k.split(","))): v for k, v in source.get("blockEntities", {}).items()}
        frames, entities = {}, []
        for entity in source.get("entities", []):
            name, (x, y, z) = entity["type"].split(":")[1], entity["pos"]
            if name.endswith("item_frame"):
                pos = tuple(int(v // 1) for v in (x, y, z))
                glow = "glow" in name
                frames[pos] = (("minecraft:glow_frame" if glow else "minecraft:frame", {"facing_direction": entity["nbt"]["Facing"], "item_frame_map_bit": Byte(0), "item_frame_photo_bit": Byte(0)}),
                               {"id": "GlowItemFrame" if glow else "ItemFrame", "Item": item(entity["nbt"]["Item"]), "ItemRotation": 0.0, "ItemDropChance": 1.0})
                continue
            info = {}
            if "CustomName" in entity["nbt"]: info["name"] = entity["nbt"]["CustomName"]
            if entity["nbt"].get("Age", 0) < 0: info["event"] = "minecraft:entity_born"
            if entity["nbt"].get("Tame"): info["event"] = "minecraft:on_tame"
            if name == "slime": info["event"] = "minecraft:spawn_large"
            if "LootTable" in entity["nbt"]: info["loot"] = entity["nbt"]["LootTable"].split(":")[1]
            entities.append(["minecraft:" + ENTITIES.get(name, name), round(x, 2), round(y, 2), round(z, 2), info])
        piece = {}
        if loose:
            assert not extra, key
            piece["c"] = self.columns([v for pos, state in blocks.items() for v in (pos[0], pos[1], pos[2], state)], palette)
        else:
            tiles = collections.defaultdict(dict)
            for pos, state in blocks.items(): tiles[(pos[0] >> 4, pos[1] >> 5, pos[2] >> 4) if whole else 0][pos] = state
            piece["t"], piece["f"] = [], []
            for tile in tiles.values(): self.tile(tile, states, palette, extra, frames, piece)
            assert not frames, (key, frames)
        if source.get("supports"): piece["s"] = self.columns(source["supports"], palette)
        if entities: piece["e"] = entities
        self.index[key] = len(self.data)
        self.data.append({k: v for k, v in piece.items() if v})
        return self.index[key]

    def chunks(self, key):
        """Cuts a whole structure into one piece per chunk: [(chunk x, chunk z, number of the piece)]"""
        source = self.exported[key]
        parts = collections.defaultdict(lambda: {"palette": source["palette"], "blocks": [], "supports": [], "blockEntities": {}, "entities": []})
        for kind_ in ("blocks", "supports"):
            flat = source.get(kind_, [])
            for i in range(0, len(flat), 4):
                x, y, z, state = flat[i:i + 4]
                parts[x >> 4, z >> 4][kind_] += [x & 15, y, z & 15, state]
        for pos, data in source.get("blockEntities", {}).items():
            x, y, z = map(int, pos.split(","))
            parts[x >> 4, z >> 4]["blockEntities"][f"{x & 15},{y},{z & 15}"] = data
        for entity in source.get("entities", []):
            x, y, z = entity["pos"]
            cx, cz = int(x // 16), int(z // 16)
            parts[cx, cz]["entities"].append({**entity, "pos": [x - cx * 16, y, z - cz * 16]})
        result = []
        for (cx, cz), part in sorted(parts.items()):
            name = f"{key}/{cx},{cz}"
            self.exported[name] = part
            result.append((cx, cz, self.add(name, True)))
        return result

    def tile(self, tile, states, palette, extra, frames, piece):
        for pos in list(frames):
            if pos in tile or len(frames): tile[pos] = None
        low = [min(p[i] for p in tile) for i in range(3)]
        high = [max(p[i] for p in tile) for i in range(3)]
        size = [high[i] - low[i] + 1 for i in range(3)]
        used = set(tile.values())
        if len(used) == 1 and None not in used and len(tile) == size[0] * size[1] * size[2] and size[0] * size[1] * size[2] > 8:
            state = used.pop()
            if not states[state][1] and block_entity(*states[state][2:], None if states[state][2] not in ("chest", "spawner") else {}) is None:
                piece["f"] += [*low, *high, self.block(palette[state])]
                return
        blocks, water, entities = {}, [], {}
        for pos, state in tile.items():
            at = tuple(pos[i] - low[i] for i in range(3))
            if state is None:
                blocks[at], entities[at] = frames.pop(pos)
                continue
            blocks[at], wet, java, properties = states[state]
            if wet: water.append(at)
            entity = block_entity(java, properties, extra.get(pos))
            if java == "chest" and properties["type"] != "single":
                side = {"north": (1, 0), "south": (-1, 0), "west": (0, -1), "east": (0, 1)}[properties["facing"]]
                sign = 1 if properties["type"] == "left" else -1
                entity |= {"pairx": at[0] + side[0] * sign, "pairz": at[2] + side[1] * sign, "pairlead": Byte(sign == 1)}
            if entity: entities[at] = entity
        data = nbt.structure(size, blocks, water, entities)
        if data not in self.files:
            self.files[data] = len(self.files)
            self.bytes += len(data)
        piece["t"] += [self.files[data], *low, *size]


def layouts(exported, pieces):
    result = {}
    for name, variants in exported.items():
        whole = len(variants[0]["pieces"]) == 1 and variants[0]["pieces"][0]["key"].startswith(name + "/")
        plans = result[name] = []
        for variant in variants:
            plan, parts = [], variant["pieces"]
            for i, part in enumerate(parts):
                x, y, z = part["pos"]
                box = part["box"]
                size = [box[3] - box[0] + 1, box[5] - box[2] + 1]
                if part.get("road"):
                    # x, z and size of a road
                    plan.append([-1, box[0], 0, box[2], *size])
                    continue
                loose = part.get("rigid") is False
                if loose and pieces.exported[part["key"]].get("blockEntities"): loose = False
                if whole:
                    plan += [[number, cx * 16, 0, cz * 16, 16, 16] for cx, cz, number in pieces.chunks(part["key"])]
                    continue
                entry = [pieces.add(part["key"], False, loose), x, y, z, *size]
                if name == "village_potato":
                    if loose: entry[2] = y - GROUND
                    elif "from" in part and part["rigid"] and part["parentRigid"]:
                        fx, fz = part["from"]
                        around = [j for j in range(i) if parts[j]["rigid"] and parts[j]["box"][0] <= fx <= parts[j]["box"][3] and parts[j]["box"][2] <= fz <= parts[j]["box"][5]]
                        parent = min(around, key=lambda j: max(parts[j]["box"][1] - y, y - parts[j]["box"][4], 0))
                        entry[2] = y - parts[parent]["pos"][1]
                        entry.append(parent)
                    else:
                        entry[2] = y - GROUND
                        entry += part.get("from", [x + size[0] // 2, z + size[1] // 2])
                plan.append(entry)
            first = parts[0]["box"]
            anchor = [8, 8]
            if name.startswith("igloo"):
                # In front of the entrance, which depends on the rotation.
                turned = parts[-1]["key"].split("/")[-1].replace("_closed", "")
                anchor = {"none": [3, 0], "180": [3, 10], "clockwise_90": [8, 5], "counterclockwise_90": [-2, 5]}[turned]
            elif name.startswith("old_"): anchor = [2, 2]
            elif not whole or name.startswith("portatol"): anchor = [(first[0] + first[3]) // 2, (first[2] + first[5]) // 2]
            plans.append({"a": anchor, "b": first, "p": plan})
    return result


def loot(folders):
    """Java loot tables of the mod -> Bedrock loot tables."""
    def number(value):
        if isinstance(value, dict): return {"min": int(value["min"]), "max": int(value["max"])}
        return int(value)

    def functions(modifiers):
        result = []
        for m in modifiers if isinstance(modifiers, list) else [modifiers]:
            what = m["type"].split(":")[1]
            if what == "set_count": result.append({"function": "set_count", "count": number(m["count"])})
            elif what == "enchant_randomly": result.append({"function": "enchant_randomly", "treasure": True})
            elif what == "enchant_with_levels": result.append({"function": "enchant_with_levels", "levels": number(m["levels"]), "treasure": True})
            else: print("  left out of the loot:", json.dumps(m)[:160])
        return result

    for folder in folders:
        for file in sorted(Path(folder).glob("*.json")):
            pools = []
            for pool in json.loads(file.read_text())["pools"]:
                entries = []
                for entry in pool["entries"]:
                    if entry["type"] == "minecraft:empty":
                        entries.append({"type": "empty", "weight": entry.get("weight", 1)})
                        continue
                    if entry["type"] != "minecraft:item":
                        print("  left out of the loot:", json.dumps(entry)[:160])
                        continue
                    if entry["name"].startswith(NS): name, data = entry["name"], 0
                    else: name, data = ITEMS.get(entry["name"])
                    converted = {"type": "item", "name": name, "weight": entry.get("weight", 1)}
                    parts = functions(entry.get("modifier", []))
                    if data: parts.insert(0, {"function": "set_data", "data": data})
                    if parts: converted["functions"] = parts
                    entries.append(converted)
                pools.append({"rolls": number(pool["rolls"]), "entries": entries})
            Generator.write(BP / f"loot_tables/chests/legacystructures/{file.stem}.json", {"pools": pools})


def main(export, originals, jar, items):
    global ITEMS, OUT, BP, RP
    ITEMS = Items(items)
    free = originals == "none"
    if free:
        OUT = ROOT / "generated_free"
        BP, RP = OUT / "behavior_pack", OUT / "resource_pack"
    if OUT.exists(): shutil.rmtree(OUT)
    own = ROOT.parent / "src/main/resources"
    language = json.loads((own / "assets/legacystructures/lang/en_us.json").read_text())
    generator = Generator(Assets([(STANDINS if free else Path(originals)) / "assets", own / "assets"], jar), language, BP, RP, STANDIN_BLOCKS if free else {})
    names = list(STANDIN_BLOCKS) if free else [k.split(".")[2] for k in language if re.fullmatch(r"block\.legacystructures\.[a-z_]+", k)]
    total = 0
    for name in names:
        # Bedrock Edition still has glowing obsidian, and the reactor core has its own file.
        if name not in ("glowing_obsidian", "nether_reactor_core"): total += generator.block(name)
    print(len(generator.names), "blocks,", total, "permutations")
    Generator.write(OUT / "terrain_texture.json", generator.textures)
    Generator.write(OUT / "blocks.json", generator.sounds)
    Generator.write(RP / "textures/flipbook_textures.json", generator.animated)
    (RP / "texts").mkdir(parents=True)
    (RP / "texts/en_US.lang").write_text("".join(f"tile.{NS}{n}.name={language['block.legacystructures.' + n]}\n" for n in generator.names)
                                        + "".join(f"legacystructures.{k}={language['block.legacystructures.' + k]}\n" for k in ("dropper.lunar", "chest.moon", "chest.lab")))
    (RP / "texts/languages.json").write_text('["en_US"]')
    loot([STANDINS / "loot_table" if free else Path(originals) / "data/legacystructures/loot_table/chests", own / "data/legacystructures/loot_table/chests"])

    pieces = Pieces(json.loads((Path(export) / "pieces.json").read_text()))
    exported = json.loads((Path(export) / "layouts.json").read_text())
    plans = layouts({name: plan for name, plan in exported.items() if not free or not name.startswith(FROM_FILES)}, pieces)
    library, pod = pieces.add("library"), pieces.add("lunar_pod")
    folder = BP / "structures/legacystructures/p"
    folder.mkdir(parents=True)
    for data, number in pieces.files.items(): (folder / f"{number}.mcstructure").write_bytes(data)
    compact = lambda v: json.dumps(v, separators=(",", ":"))
    script = "// Made by tools/convert.py, the format is described in structures.js.\n" + "".join(
        f"export const {name} = {compact(value)};\n" for name, value in (("BLOCKS", pieces.blocks), ("PIECES", pieces.data), ("LAYOUTS", plans), ("LIBRARY", library), ("LUNAR_POD", pod),
        ("LAST_PAGE", (own / "legacystructures/last_page.txt").read_text().splitlines())))
    (BP / "scripts").mkdir(parents=True, exist_ok=True)
    (BP / "scripts/data.js").write_text(script)
    print(len(pieces.files), "structure files,", pieces.bytes >> 20, "MB,", len(script) >> 10, "KB of plans")


if __name__ == "__main__": main(*sys.argv[1:])

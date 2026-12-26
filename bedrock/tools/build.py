"""Puts the add-on together: the files in behavior_pack and resource_pack, what convert.py generated, and a few small structures.

usage: build.py <generated | generated_free> <output folder>
"""
import json, re, sys, zipfile
from pathlib import Path

import nbt
from nbt import Byte, Short

ROOT = Path(__file__).resolve().parent.parent
BP, RP, GENERATED = ROOT / "behavior_pack", ROOT / "resource_pack", ROOT / sys.argv[1]
VERSION = ".".join(map(str, json.loads((BP / "manifest.json").read_text())["header"]["version"]))
STRUCTURES = GENERATED / "behavior_pack/structures/legacystructures"
ORIGINAL_LOOT = "loot_tables/chests/legacystructures"

# What the chests of the starting house had on 28 January 2010, in the original order. Water and lava were blocks that never ran dry.
BLOCKS = """stone grass_block cobblestone oak_planks oak_sapling bedrock sand gravel gold_ore iron_ore coal_ore oak_log oak_leaves sponge glass
dandelion poppy brown_mushroom red_mushroom gold_block iron_block smooth_stone_slab brick_block tnt bookshelf mossy_cobblestone obsidian torch
water_bucket lava_bucket chest""".split()
TOOLS = """iron_shovel iron_pickaxe iron_axe flint_and_steel apple bow arrow coal diamond iron_ingot gold_ingot iron_sword wooden_sword wooden_shovel
wooden_pickaxe wooden_axe stone_sword stone_shovel stone_pickaxe stone_axe diamond_sword diamond_shovel diamond_pickaxe diamond_axe""".split()
SINGLE = re.compile(".*_(shovel|pickaxe|axe|sword)|flint_and_steel|bow")
# Cloth had other colors, so it is the wool that comes closest, with the name of the original.
CLOTH = [("red", "Red"), ("orange", "Orange"), ("yellow", "Yellow"), ("lime", "Chartreuse"), ("green", "Green"), ("lime", "Spring Green"), ("cyan", "Cyan"),
         ("light_blue", "Capri"), ("blue", "Ultramarine"), ("purple", "Violet"), ("purple", "Purple"), ("magenta", "Magenta"), ("pink", "Rose"),
         ("gray", "Dark Gray"), ("light_gray", "Light Gray"), ("white", "White")]


def boxes(solid):
    """Covers cells with as few boxes as is easily possible."""
    solid, result = set(solid), []
    for start in sorted(solid):
        if start not in solid: continue
        low, high = list(start), list(start)
        for axis in (2, 1, 0):
            while True:
                nxt = [range(low[i], high[i] + 1) for i in range(3)]
                nxt[axis] = [high[axis] + 1]
                if not all((y, z, x) in solid for y in nxt[0] for z in nxt[1] for x in nxt[2]): break
                high[axis] += 1
        solid -= {(y, z, x) for y in range(low[0], high[0] + 1) for z in range(low[1], high[1] + 1) for x in range(low[2], high[2] + 1)}
        result.append([low[2] - 8, low[0] - 3, low[1] - 8, high[2] - 8, high[0] - 3, high[1] - 8])
    return result


def spire():
    solid, air, y, z = [], [], -1, 0
    for line in (ROOT.parent / "src/main/resources/legacystructures/nether_spire.txt").read_text().splitlines():
        if line == "layer":
            y, z = y + 1, 0
            continue
        for x, c in enumerate(line[1:]):
            if c != " ": (solid if c == "#" else air).append((y, z, x))
        z += 1

    def wall(cell):
        y, z, x = cell
        ring, height = max(abs(x - 8), abs(z - 8)), y - 3
        return y >= 2 and (ring == 8 or ring == 5 and height >= 5 or ring == 3 and height >= 11)

    text = "// Made by tools/build.py from the measurements by DieGo367. Boxes around the core: from x, y, z to x, y, z.\n"
    for name, group in (("NETHERRACK", solid), ("AIR", air), ("WALLS", [c for c in solid if wall(c)])):
        text += f"export const {name} = {json.dumps(boxes(group), separators=(',', ':'))};\n"
    return text


def small_structures():
    """Things that scripts can not make: stacks of 99, spawners and containers with a name."""
    def save(name, *args):
        STRUCTURES.mkdir(parents=True, exist_ok=True)
        (STRUCTURES / f"{name}.mcstructure").write_bytes(nbt.structure(*args))

    chest = ("minecraft:chest", {"minecraft:cardinal_direction": "north"})

    def chests(name, facing, items, pair=None):
        """One chest, or two of them with the second one next to it at pair."""
        def content(part, extra):
            stacks = [{"Name": f"minecraft:{item}", "Count": Byte(1 if SINGLE.fullmatch(item) else 99), "Damage": Short(0), "Slot": Byte(slot), "WasPickedUp": Byte(0),
                       **({"tag": {"display": {"Name": title}}} if title else {})} for slot, (item, title) in enumerate(part)]
            return {"id": "Chest", "isMovable": Byte(1), "Findable": Byte(0), **extra, "Items": stacks}
        block = ("minecraft:chest", {"minecraft:cardinal_direction": facing})
        if not pair: return save(name, (1, 1, 1), {(0, 0, 0): block}, (), {(0, 0, 0): content(items, {})})
        x, z = pair
        link = lambda to, lead: {"pairx": to[0], "pairz": to[1], "pairlead": Byte(lead)}
        save(name, (x + 1, 1, z + 1), {(0, 0, 0): block, (x, 0, z): block}, (),
             {(0, 0, 0): content(items[:27], link(pair, True)), (x, 0, z): content(items[27:], link((0, 0), False))})

    plain = lambda names: [(name, None) for name in names]
    chests("block_chest", "west", plain(BLOCKS), (0, 1))
    chests("tool_chest", "east", plain(TOOLS))
    chests("tnt_chest", "north", plain(["tnt"] * 54), (1, 0))
    chests("cloth_chest", "west", [(f"{color}_wool", f"§r{title} Cloth") for color, title in CLOTH])
    for mob in ("skeleton", "zombie", "spider"):
        save(f"spawner_{mob}", (1, 1, 1), {(0, 0, 0): ("minecraft:mob_spawner", {})}, (), {(0, 0, 0): {"id": "MobSpawner", "EntityIdentifier": f"minecraft:{mob}"}})
    save("moon_chest", (1, 1, 1), {(0, 0, 0): chest}, (), {(0, 0, 0): {"id": "Chest", "CustomName": "Moon Mission Resupply Crate", "Findable": Byte(0), "isMovable": Byte(1),
                                                                     "Items": [], "LootTable": f"{ORIGINAL_LOOT}/moon_resuply.json", "LootTableSeed": 0}})
    save("moon_lab", (1, 1, 1), {(0, 0, 0): ("minecraft:green_shulker_box", {})}, (), {(0, 0, 0): {"id": "ShulkerBox", "CustomName": "Lunar Laboratory Equipment", "facing": Byte(1),
                                                                                                  "Items": [], "LootTable": f"{ORIGINAL_LOOT}/moon_lab.json", "LootTableSeed": 0}})


def main():
    if not (GENERATED / "behavior_pack/scripts/data.js").exists(): sys.exit("Run convert.py first, see README.md.")
    small_structures()
    (GENERATED / "behavior_pack/scripts/spire.js").write_text(spire())
    files = {}
    for pack, name in ((BP, "LegacyStructuresBP"), (RP, "LegacyStructuresRP")):
        for folder in (pack, GENERATED / pack.name):
            for file in sorted(folder.rglob("*")):
                if file.is_file(): files[f"{name}/{file.relative_to(folder).as_posix()}"] = file.read_bytes()
    # Both halves have textures and sounds.
    for name, part, inside in (("textures/terrain_texture.json", "terrain_texture.json", "texture_data"), ("blocks.json", "blocks.json", None)):
        data = json.loads(files[f"LegacyStructuresRP/{name}"])
        (data[inside] if inside else data).update(json.loads((GENERATED / part).read_text()))
        files[f"LegacyStructuresRP/{name}"] = json.dumps(data).encode()
    target = Path(sys.argv[2])
    target.mkdir(parents=True, exist_ok=True)
    target /= f"legacy-structures-bedrock-{'' if GENERATED.name == 'generated_free' else 'full-'}{VERSION}.mcaddon"
    with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as addon:
        for name, data in files.items(): addon.writestr(zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0)), data, zipfile.ZIP_DEFLATED)
    print(target, target.stat().st_size >> 10, "KB,", len(files), "files")


main()

# Legacy Structures for Bedrock Edition

`behavior_pack` and `resource_pack` are the parts written by hand. The rest is made from the Java mod: its real generators run in an
empty world, and what they place is converted into Bedrock structures, blocks and loot. That is why both versions build the same things.

| Step | Command |
|---|---|
| 1. Export | Run a server with the Java mod and the small mod in `exporter`, with `-Dlegacystructures.export=<export folder>` |
| 2. Convert | `python3 tools/convert.py <export folder> <legacystructures_originals> <client.jar> <items.json>` |
| 3. Pack | `python3 tools/build.py generated <output folder>` |

`legacystructures_originals` is the folder the Java mod makes on its first start. `items.json` is from
[GeyserMC/mappings](https://github.com/GeyserMC/mappings) (MIT). Step 2 needs Pillow.

With `none` in place of `legacystructures_originals`, and `generated_free` in step 3, the add-on contains nothing from Mojang's own
files. Both versions are in `downloads`, the complete one has `full` in its name.

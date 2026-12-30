import { CommandPermissionLevel, CustomCommandParamType, CustomCommandStatus, Player, system, world } from "@minecraft/server";
import { isAreaLoaded } from "./ground.js";
import { placeHouse } from "./house.js";
import { registerReactor } from "./reactor.js";
import { registerBlocks } from "./blocks.js";
import { registerDimensions, startBooks } from "./books.js";
import { LAYOUTS } from "./data.js";
import { startGenerating } from "./generate.js";
import { JavaRandom } from "./javaRandom.js";
import { locate } from "./locate.js";
import { startLunarBases } from "./lunarBase.js";
import { optionFor } from "./rules.js";
import { build, loadPlaced } from "./structures.js";

const ENABLED = "legacystructures:generate", HOUSE = "legacystructures:house";

system.beforeEvents.startup.subscribe((event) => {
  registerReactor(event.blockComponentRegistry);
  registerBlocks(event.blockComponentRegistry);
  registerDimensions(event.dimensionRegistry);
  const names = Object.keys(LAYOUTS).filter((name) => optionFor(name));
  event.customCommandRegistry.registerEnum("legacystructures:structure", names);
  event.customCommandRegistry.registerEnum("legacystructures:findable", [...names, "brick_pyramid", "cut_off_pyramid", "cave_pyramid", "monolith", "void_monolith"]);
  event.customCommandRegistry.registerCommand({
    name: "legacystructures:place",
    description: "Builds an old structure where you are.",
    permissionLevel: CommandPermissionLevel.GameDirectors,
    mandatoryParameters: [{ name: "legacystructures:structure", type: CustomCommandParamType.Enum }],
  }, ({ sourceEntity: entity }, name) => {
    if (!entity) return { status: CustomCommandStatus.Failure, message: "Only players can do this." };
    system.run(() => {
      const { x, z } = entity.location;
      const seed = BigInt(Math.floor(Math.random() * 2 ** 48));
      const built = build(entity.dimension, name, Math.floor(x / 16), Math.floor(z / 16), new JavaRandom(seed));
      if (entity instanceof Player) entity.sendMessage(built ? `Building ${name}.` : `${name} does not fit here.`);
    });
    return { status: CustomCommandStatus.Success };
  });
  event.customCommandRegistry.registerCommand({
    name: "legacystructures:locate",
    description: "Finds the nearest place of an old structure.",
    permissionLevel: CommandPermissionLevel.GameDirectors,
    mandatoryParameters: [{ name: "legacystructures:findable", type: CustomCommandParamType.Enum }],
  }, ({ sourceEntity: entity }, name) => {
    if (!(entity instanceof Player)) return { status: CustomCommandStatus.Failure, message: "Only players can do this." };
    system.runJob(locate(entity.dimension, name, entity.location, (message) => entity.isValid && entity.sendMessage(message)));
    return { status: CustomCommandStatus.Success, message: `Looking for ${name}...` };
  });
  event.customCommandRegistry.registerCommand({
    name: "legacystructures:generate",
    description: "Turns the old structures on or off for this world.",
    permissionLevel: CommandPermissionLevel.GameDirectors,
    cheatsRequired: false,
    mandatoryParameters: [{ name: "enabled", type: CustomCommandParamType.Boolean }],
  }, (_, enabled) => {
    system.run(() => world.setDynamicProperty(ENABLED, enabled));
    return { status: CustomCommandStatus.Success, message: `Old structures are ${enabled ? "on. They can cover things you built" : "off"}.` };
  });
});

world.afterEvents.worldLoad.subscribe(() => {
  // In a world that already exists a structure could end up on top of somebody's base, so there it has to be turned on.
  if (world.getDynamicProperty(ENABLED) === undefined) {
    const isNew = world.getAbsoluteTime() < 100;
    world.setDynamicProperty(ENABLED, isNew);
    world.setDynamicProperty(HOUSE, isNew);
  }
  loadPlaced();
  startBooks();
  startLunarBases();
  startGenerating(() => world.getDynamicProperty(ENABLED) === true);
});

world.afterEvents.playerSpawn.subscribe(({ player, initialSpawn }) => {
  if (!initialSpawn || world.getDynamicProperty(HOUSE) !== true) return;
  world.setDynamicProperty(HOUSE, false);
  // The player may still be falling, or the ground not loaded yet.
  const wait = system.runInterval(() => {
    if (!player.isValid) {
      world.setDynamicProperty(HOUSE, true);
      system.clearRun(wait);
      return;
    }
    if (player.dimension.id !== "minecraft:overworld" || !player.isOnGround && !player.isInWater && !player.isFlying) return;
    const x = Math.floor(player.location.x), y = Math.floor(player.location.y + 0.01), z = Math.floor(player.location.z);
    if (!isAreaLoaded(player.dimension, x - 3, z - 3, x + 3, z + 3)) return;
    system.clearRun(wait);
    placeHouse(player.dimension, { x, y, z });
    player.teleport({ x: x + 0.5, y, z: z + 0.5 });
  }, 5);
});

import { EquipmentSlot, GameMode, ItemStack, system } from "@minecraft/server";
import { antComponent, portalComponent } from "./books.js";

/* What the wooden and stone building blocks of the add-on do. */

const OPEN = "legacystructures:open", POWERED = "legacystructures:powered", DOUBLE = "legacystructures:double";
const state = (block, name) => block.permutation.getState(/** @type {any} */ (name));
const set = (block, name, value) => block.setPermutation(block.permutation.withState(/** @type {any} */ (name), value));

export function registerBlocks(registry) {
  registry.registerCustomComponent("legacystructures:ant", antComponent);
  registry.registerCustomComponent("legacystructures:funky_portal", portalComponent);
  registry.registerCustomComponent("legacystructures:openable", {
    onPlayerInteract({ block, dimension }, { params }) {
      const open = !state(block, OPEN);
      set(block, OPEN, open);
      const part = state(block, "minecraft:multi_block_part");
      if (part !== undefined) {
        const other = part === 0 ? block.above() : block.below();
        if (other?.typeId === block.typeId) set(other, OPEN, open);
      }
      dimension.playSound(`${open ? "open" : "close"}.${params.sound}`, block.center());
    },
  });
  registry.registerCustomComponent("legacystructures:button", {
    onPlayerInteract({ block, dimension }) {
      if (state(block, POWERED)) return;
      const { location, typeId } = block;
      set(block, POWERED, true);
      dimension.playSound("click_on.bamboo_wood_button", block.center());
      system.runTimeout(() => {
        const now = dimension.isChunkLoaded(location) ? dimension.getBlock(location) : undefined;
        if (now?.typeId === typeId) set(now, POWERED, false);
      }, 30);
    },
  });
  registry.registerCustomComponent("legacystructures:pressure_plate", {
    onTick({ block, dimension }) {
      const { x, y, z } = block.location, powered = state(block, POWERED);
      // Something else may have replaced it in the same tick.
      if (powered === undefined) return;
      const pressed = dimension.getEntities({ location: { x: x + 0.1, y, z: z + 0.1 }, volume: { x: 0.8, y: 0.25, z: 0.8 } }).length > 0;
      if (pressed !== powered) set(block, POWERED, pressed);
    },
  });
  registry.registerCustomComponent("legacystructures:slab", {
    onPlayerBreak({ block, brokenBlockPermutation, player, dimension }) {
      // The game itself only drops one.
      if (!brokenBlockPermutation.getState(/** @type {any} */ (DOUBLE)) || player?.getGameMode() === GameMode.Creative) return;
      dimension.spawnItem(new ItemStack(brokenBlockPermutation.type.id), block.center());
    },
    onPlayerInteract({ block, player, face, dimension }) {
      const hand = player?.getComponent("minecraft:equippable")?.getEquipmentSlot(EquipmentSlot.Mainhand);
      if (!player || !hand?.hasItem() || hand.typeId !== block.typeId || state(block, DOUBLE)) return;
      if (face !== (state(block, "minecraft:vertical_half") === "bottom" ? "Up" : "Down")) return;
      set(block, DOUBLE, true);
      dimension.playSound("use.stone", block.center());
      if (player.getGameMode() === GameMode.Creative) return;
      if (hand.amount > 1) hand.amount--;
      else hand.setItem(undefined);
    },
  });
}

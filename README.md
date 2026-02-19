# chest-organiser-mod

A mod for organising chests with carpets.

Press **O** while a chest-like container GUI is open to:
1. Merge compatible partial stacks inside the container (item + NBT compatible).
2. Compact items toward the top-left.
3. Move all remaining non-carpet items into the player inventory (via simulated
shift-click).
4. If an item can't be moved (inventory full / blocked), drop the whole stack.
5. Carpets remain in the chest.

## Carpet detection
Prefers the vanilla tag `#minecraft:wool_carpets` but falls back to registry
ID suffix `_carpet`.

## Build
Java 17. Uses Fabric Loader + Fabric API for Minecraft 1.20.4.

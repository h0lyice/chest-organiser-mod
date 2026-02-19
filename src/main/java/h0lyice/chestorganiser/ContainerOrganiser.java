package h0lyice.chestorganiser;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Identifier;

import java.util.Objects;

import static h0lyice.chestorganiser.ChestOrganiserClient.sendMsg;

public final class ContainerOrganiser {
	private static final TagKey<Item> WOOL_CARPETS_TAG = TagKey.of(
		RegistryKeys.ITEM,
		new Identifier("minecraft", "wool_carpets"));

	private ContainerOrganiser() {}

	public static boolean trySortOpenContainer(MinecraftClient mc) {
		ClientPlayerEntity player = mc.player;
		if (player == null) {
			return false;
		}

		ScreenHandler handler = player.currentScreenHandler;
		if (handler == null) {
			return false;
		}

		ContainerSection section = findContainerSection(player, handler);
		if (section == null) {
			return false;
		}

		ClientPlayerInteractionManager im = mc.interactionManager;
		if (im == null) {
			return false;
		}

		// Require a handled screen container (syncId valid)
		int syncId = handler.syncId;

		// Move non-carpet items to player inventory or drop if blocked
		MoveResult moveResult = moveNonCarpetsOut(
			handler,
			im,
			player,
			syncId,
			section.firstContainerSlot,
			section.containerSlotCount);

		// Merge compatible partial stacks inside the container section
		int mergedMoves = mergeStacks(
			handler,
			im,
			player,
			syncId,
			section.firstContainerSlot,
			section.containerSlotCount);

		// Compact by moving stacks forward into earliest empty slots
		int compactSwaps = compact(
			handler,
			im,
			player,
			syncId,
			section.firstContainerSlot,
			section.containerSlotCount);

		sendMsg(
			"Chest sorted — merged " + mergedMoves +
			", compact swaps " + compactSwaps +
			", moved " + moveResult.movedStacks +
			", dropped " + moveResult.droppedStacks
		);

		return true;
	}

	/**
	 * Determines which slots belong to the "container" (not the player's
	 * inventory). Heuristic: scan from slot 0 upwards until we hit slots
	 * backed by the player's inventory.
	 */
	private static ContainerSection findContainerSection(
		ClientPlayerEntity player, ScreenHandler handler) {
		if (handler.slots.isEmpty()) {
			return null;
		}

		PlayerInventory playerInv = player.getInventory();

		int firstPlayerSlot = -1;
		for (int i = 0; i < handler.slots.size(); i++) {
			Slot s = handler.getSlot(i);
			if (s.inventory == playerInv) {
				firstPlayerSlot = i;
				break;
			}
		}

		// Abort if no player inventory slots are found
		if (firstPlayerSlot <= 0) {
			return null;
		}

		int containerCount = firstPlayerSlot;

		// Ensure container has slots that are multiples of 9
		if (containerCount < 9 || (containerCount % 9) != 0) {
			return null;
		}

		return new ContainerSection(0, containerCount, firstPlayerSlot);
	}

	/**
	 * Merge stacks by repeatedly filling earlier stacks from later compatible
	 * stacks. Uses normal PICKUP clicks. Compatibility uses canCombine (item +
	 * NBT semantics).
	 */
	private static int mergeStacks(
		ScreenHandler handler,
		ClientPlayerInteractionManager im,
		ClientPlayerEntity player,
		int syncId,
		int start,
		int count) {
		int moves = 0;

		for (int i = start; i < start + count; i++) {
			ItemStack target = handler.getSlot(i).getStack();
			if (target.isEmpty()) {
				continue;
			}
			if (!target.isStackable()) {
				continue;
			}

			int max = target.getMaxCount();
			if (target.getCount() >= max) {
				continue;
			}

			for (int j = i + 1; j < start + count; j++) {
				ItemStack src = handler.getSlot(j).getStack();
				if (src.isEmpty()) {
					continue;
				}
				if (!src.isStackable()) {
					continue;
				}
				if (!ItemStack.canCombine(target, src)) {
					continue;
				}

				// Pickup source stack
				click(im, player, syncId, j, 0, SlotActionType.PICKUP);

				// Merge into target slot
				click(im, player, syncId, i, 0, SlotActionType.PICKUP);

				// Return leftovers to source slot (if any)
				click(im, player, syncId, j, 0, SlotActionType.PICKUP);

				moves++;

				// Refresh container view
				target = handler.getSlot(i).getStack();
				if (target.isEmpty() || target.getCount() >= target.getMaxCount()) {
					break;
				}
			}
		}

		return moves;
	}

	/**
	 * Compacts items forward by swapping the next non-empty stack into the
	 * earliest empty slot.
	 */
	private static int compact(
		ScreenHandler handler,
		ClientPlayerInteractionManager im,
		ClientPlayerEntity player,
		int syncId,
		int start,
		int count) {
		int swaps = 0;

		for (int i = start; i < start + count; i++) {
			if (!handler.getSlot(i).getStack().isEmpty()) {
				continue;
			}

			int k = -1;
			for (int j = i + 1; j < start + count; j++) {
				if (!handler.getSlot(j).getStack().isEmpty()) {
					k = j;
					break;
				}
			}
			if (k == -1) {
				break;
			}

			click(im, player, syncId, k, 0, SlotActionType.PICKUP);
			click(im, player, syncId, i, 0, SlotActionType.PICKUP);
			click(im, player, syncId, k, 0, SlotActionType.PICKUP);
			swaps++;
		}

		return swaps;
	}

	private static MoveResult moveNonCarpetsOut(
		ScreenHandler handler,
		ClientPlayerInteractionManager im,
		ClientPlayerEntity player,
		int syncId,
		int start,
		int count) {
		int moved = 0;
		int dropped = 0;

		for (int i = start; i < start + count; i++) {
			ItemStack current = handler.getSlot(i).getStack();
			if (current.isEmpty() || isCarpet(current)) {
				continue;
			}

			boolean movedAnythingFromThisSlot = false;

			while (true) {
				ItemStack before = handler.getSlot(i).getStack();
				if (before.isEmpty() || isCarpet(before)) {
					break;
				}

				click(im, player, syncId, i, 0, SlotActionType.QUICK_MOVE);
				ItemStack after = handler.getSlot(i).getStack();

				if (itemStacksEqualCountNbt(before, after)) {
					// blocked: drop remainder so slot is cleared
					click(im, player, syncId, i, 1, SlotActionType.THROW);
					dropped++;
					break;
				}

				movedAnythingFromThisSlot = true;

				if (after.isEmpty() || isCarpet(after)) {
					break;
				}
			}

			if (movedAnythingFromThisSlot) {
				moved++;
			}
		}

		return new MoveResult(moved, dropped);
	}

	private static boolean isCarpet(ItemStack stack) {
		if (stack.isIn(WOOL_CARPETS_TAG)) {
			return true;
		}

		Identifier id = Registries.ITEM.getId(stack.getItem());
		String path = id.getPath();
		return path.endsWith("_carpet");
	}

	private static boolean itemStacksEqualCountNbt(ItemStack a, ItemStack b) {
		if (a.isEmpty() && b.isEmpty()) {
			return true;
		}
		if (a.isEmpty() != b.isEmpty()) {
			return false;
		}
		if (a.getCount() != b.getCount()) {
			return false;
		}
		if (!ItemStack.canCombine(a, b)) {
			return false;
		}
		return Objects.equals(a.getNbt(), b.getNbt());
	}

	private static void click(
		ClientPlayerInteractionManager im,
		ClientPlayerEntity player,
		int syncId,
		int slot,
		int button,
		SlotActionType actionType) {
		im.clickSlot(syncId, slot, button, actionType, player);
	}

	private record ContainerSection(
		int firstContainerSlot, int containerSlotCount, int firstPlayerSlot) {}

	private record MoveResult(int movedStacks, int droppedStacks) {}
}

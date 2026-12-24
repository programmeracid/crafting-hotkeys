package com.programmeracid.craftinghotkeys.recipe;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Deterministic, session-independent signature for a crafting recipe so hotkeys persist across restarts.
 */
public record RecipeSignature(
		String resultItemId,
		int resultCount,
		boolean shaped,
		int width,
		int height,
		List<String> ingredientSignature
) {
	public static Optional<RecipeSignature> fromDisplay(RecipeDisplay display, ContextMap context) {
		if (display instanceof ShapedCraftingRecipeDisplay shapedDisplay) {
			ItemStack result = shapedDisplay.result().resolveForFirstStack(context);
			if (result.isEmpty()) {
				return Optional.empty();
			}
			List<String> slotSigs = new ArrayList<>(shapedDisplay.ingredients().size());
			for (SlotDisplay slot : shapedDisplay.ingredients()) {
				slotSigs.add(encodeSlot(slot, context));
			}
			return Optional.of(new RecipeSignature(
					BuiltInRegistries.ITEM.getKey(result.getItem()).toString(),
					result.getCount(),
					true,
					shapedDisplay.width(),
					shapedDisplay.height(),
					List.copyOf(slotSigs)
			));
		}

		if (display instanceof ShapelessCraftingRecipeDisplay shapelessDisplay) {
			ItemStack result = shapelessDisplay.result().resolveForFirstStack(context);
			if (result.isEmpty()) {
				return Optional.empty();
			}
			List<String> slotSigs = new ArrayList<>(shapelessDisplay.ingredients().size());
			for (SlotDisplay slot : shapelessDisplay.ingredients()) {
				slotSigs.add(encodeSlot(slot, context));
			}
			Collections.sort(slotSigs);
			return Optional.of(new RecipeSignature(
					BuiltInRegistries.ITEM.getKey(result.getItem()).toString(),
					result.getCount(),
					false,
					0,
					0,
					List.copyOf(slotSigs)
			));
		}

		return Optional.empty();
	}

	private static String encodeSlot(SlotDisplay slot, ContextMap context) {
		List<ItemStack> stacks = slot.resolveForStacks(context);
		if (stacks.isEmpty()) {
			return "";
		}
		return stacks.stream()
				.filter(s -> !s.isEmpty())
				.map(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).toString())
				.distinct()
				.sorted()
				.collect(Collectors.joining(","));
	}
}

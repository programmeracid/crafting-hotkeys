package com.programmeracid.craftinghotkeys.recipe;

import com.programmeracid.craftinghotkeys.config.HotkeyBinding;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.item.crafting.display.RecipeDisplayId;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Queries unlocked crafting recipes from the client recipe book and checks inventory ingredient availability.
 */
public final class RecipeService {
	public record RecipeEntryInfo(
			RecipeDisplayEntry entry,
			RecipeSignature signature,
			ItemStack resultStack,
			List<List<ItemStack>> gridSlots,
			boolean shaped,
			int width,
			int height,
			boolean fitsIn2x2
	) {
		public String displayName() {
			return resultStack.getHoverName().getString();
		}
	}

	public record MissingIngredient(
			ItemStack displayStack,
			int missingCount
	) {
	}

	private RecipeService() {
	}

	public static Optional<ContextMap> getContext(Minecraft client) {
		if (client.level == null) {
			return Optional.empty();
		}
		return Optional.of(SlotDisplayContext.fromLevel(client.level));
	}

	public static List<RecipeEntryInfo> getAllCraftingRecipes(Minecraft client) {
		LocalPlayer player = client.player;
		Optional<ContextMap> contextOpt = getContext(client);
		if (player == null || contextOpt.isEmpty()) {
			return List.of();
		}
		ContextMap context = contextOpt.get();

		List<RecipeEntryInfo> result = new ArrayList<>();
		Set<RecipeDisplayId> seenIds = new HashSet<>();

		for (RecipeCollection collection : player.getRecipeBook().getCollections()) {
			for (RecipeDisplayEntry entry : collection.getRecipes()) {
				if (!seenIds.add(entry.id())) {
					continue;
				}
				toEntryInfo(entry, context).ifPresent(result::add);
			}
		}

		result.sort(Comparator
				.comparing((RecipeEntryInfo info) -> info.displayName().toLowerCase())
				.thenComparing(info -> info.signature().resultItemId())
				.thenComparingInt(info -> info.entry().id().index()));
		return result;
	}

	public static Optional<RecipeEntryInfo> findRecipeForBinding(Minecraft client, HotkeyBinding binding) {
		if (binding == null) {
			return Optional.empty();
		}
		for (RecipeEntryInfo info : getAllCraftingRecipes(client)) {
			if (binding.matchesSignature(info.signature())) {
				return Optional.of(info);
			}
		}
		return Optional.empty();
	}

	public static Optional<RecipeEntryInfo> toEntryInfo(RecipeDisplayEntry entry, ContextMap context) {
		RecipeDisplay display = entry.display();
		Optional<RecipeSignature> sigOpt = RecipeSignature.fromDisplay(display, context);
		if (sigOpt.isEmpty()) {
			return Optional.empty();
		}
		RecipeSignature sig = sigOpt.get();

		if (display instanceof ShapedCraftingRecipeDisplay shaped) {
			ItemStack resultStack = shaped.result().resolveForFirstStack(context);
			List<List<ItemStack>> slots = new ArrayList<>(9);
			for (int i = 0; i < 9; i++) {
				slots.add(List.of());
			}
			int w = shaped.width();
			int h = shaped.height();
			List<SlotDisplay> raw = shaped.ingredients();
			for (int row = 0; row < h && row < 3; row++) {
				for (int col = 0; col < w && col < 3; col++) {
					int srcIdx = row * w + col;
					if (srcIdx < raw.size()) {
						List<ItemStack> resolved = raw.get(srcIdx).resolveForStacks(context);
						slots.set(row * 3 + col, resolved);
					}
				}
			}
			return Optional.of(new RecipeEntryInfo(
					entry, sig, resultStack, List.copyOf(slots),
					true, w, h, w <= 2 && h <= 2
			));
		}

		if (display instanceof ShapelessCraftingRecipeDisplay shapeless) {
			ItemStack resultStack = shapeless.result().resolveForFirstStack(context);
			List<List<ItemStack>> slots = new ArrayList<>(9);
			for (int i = 0; i < 9; i++) {
				slots.add(List.of());
			}
			List<SlotDisplay> raw = shapeless.ingredients();
			for (int i = 0; i < raw.size() && i < 9; i++) {
				slots.set(i, raw.get(i).resolveForStacks(context));
			}
			return Optional.of(new RecipeEntryInfo(
					entry, sig, resultStack, List.copyOf(slots),
					false, 0, 0, raw.size() <= 4
			));
		}

		return Optional.empty();
	}

	/**
	 * Checks which ingredients are missing from the player's inventory to craft one batch of the recipe.
	 */
	public static List<MissingIngredient> findMissingIngredients(
			LocalPlayer player,
			RecipeDisplayEntry entry,
			ContextMap context
	) {
		if (player == null) {
			return List.of();
		}

		NonNullList<ItemStack> inv = player.getInventory().getNonEquipmentItems();
		int[] availableCounts = new int[inv.size()];
		for (int i = 0; i < inv.size(); i++) {
			ItemStack stack = inv.get(i);
			availableCounts[i] = stack.isEmpty() ? 0 : stack.getCount();
		}

		Map<Item, Integer> missingByItem = new LinkedHashMap<>();

		Optional<List<Ingredient>> reqsOpt = entry.craftingRequirements();
		if (reqsOpt.isPresent()) {
			for (Ingredient ingredient : reqsOpt.get()) {
				if (ingredient.isEmpty()) {
					continue;
				}
				boolean matched = false;
				for (int i = 0; i < inv.size(); i++) {
					if (availableCounts[i] > 0 && ingredient.test(inv.get(i))) {
						availableCounts[i]--;
						matched = true;
						break;
					}
				}
				if (!matched) {
					Item repItem = ingredient.items()
							.findFirst()
							.map(Holder::value)
							.orElse(null);
					if (repItem != null) {
						missingByItem.merge(repItem, 1, Integer::sum);
					}
				}
			}
		} else {
			List<SlotDisplay> slotDisplays = switch (entry.display()) {
				case ShapedCraftingRecipeDisplay shaped -> shaped.ingredients();
				case ShapelessCraftingRecipeDisplay shapeless -> shapeless.ingredients();
				default -> List.of();
			};
			for (SlotDisplay slot : slotDisplays) {
				List<ItemStack> candidates = slot.resolveForStacks(context);
				if (candidates.isEmpty()) {
					continue;
				}
				boolean matched = false;
				for (int i = 0; i < inv.size() && !matched; i++) {
					if (availableCounts[i] <= 0) {
						continue;
					}
					Item invItem = inv.get(i).getItem();
					for (ItemStack cand : candidates) {
						if (!cand.isEmpty() && cand.getItem() == invItem) {
							availableCounts[i]--;
							matched = true;
							break;
						}
					}
				}
				if (!matched) {
					ItemStack first = candidates.getFirst();
					if (!first.isEmpty()) {
						missingByItem.merge(first.getItem(), 1, Integer::sum);
					}
				}
			}
		}

		List<MissingIngredient> missing = new ArrayList<>();
		for (Map.Entry<Item, Integer> e : missingByItem.entrySet()) {
			missing.add(new MissingIngredient(new ItemStack(e.getKey()), e.getValue()));
		}
		return missing;
	}
}

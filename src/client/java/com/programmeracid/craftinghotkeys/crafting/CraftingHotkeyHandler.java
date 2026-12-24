package com.programmeracid.craftinghotkeys.crafting;

import com.programmeracid.craftinghotkeys.config.HotkeyConfigManager;
import com.programmeracid.craftinghotkeys.config.HotkeyConfigManager.MatchResult;
import com.programmeracid.craftinghotkeys.gui.CraftingHotkeysScreen;
import com.programmeracid.craftinghotkeys.recipe.RecipeService;
import com.programmeracid.craftinghotkeys.recipe.RecipeService.MissingIngredient;
import com.programmeracid.craftinghotkeys.recipe.RecipeService.RecipeEntryInfo;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.context.ContextMap;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Listens for configured crafting hotkeys inside CraftingScreen (and 2x2 InventoryScreen),
 * detects missing ingredients, and places recipes into the crafting grid.
 */
public final class CraftingHotkeyHandler {
	private static Component statusMessage;
	private static int statusColor = 0xFFFFFFFF;
	private static long statusExpiresAt = 0L;

	private CraftingHotkeyHandler() {
	}

	public static void register() {
		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (!(screen instanceof CraftingScreen) && !(screen instanceof InventoryScreen)) {
				return;
			}

			if (screen instanceof CraftingScreen) {
				int btnWidth = 52;
				int btnHeight = 16;
				int btnX = (scaledWidth - 176) / 2 + 176 - btnWidth;
				int btnY = (scaledHeight - 166) / 2 - 18;
				Screens.getWidgets(screen).add(
						Button.builder(Component.translatable("button.crafting-hotkeys.open"), btn ->
								client.setScreenAndShow(new CraftingHotkeysScreen(screen))
						).bounds(btnX, Math.max(4, btnY), btnWidth, btnHeight).build()
				);
			}

			ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> handleKeyPress(client, s, event));
			ScreenEvents.afterExtract(screen).register((s, graphics) ->
					renderStatusOverlay(client, s, graphics)
			);
		});
	}

	private static boolean handleKeyPress(Minecraft client, Screen screen, KeyEvent event) {
		if (event.repeat()) {
			return true;
		}
		if (screen.getFocused() instanceof EditBox) {
			return true;
		}

		Optional<MatchResult> matchOpt = HotkeyConfigManager.findMatchingBinding(event);
		if (matchOpt.isEmpty()) {
			return true;
		}

		LocalPlayer player = client.player;
		if (player == null || client.gameMode == null) {
			return true;
		}
		if (!(screen instanceof AbstractContainerScreen<?> containerScreen)) {
			return true;
		}

		MatchResult match = matchOpt.get();
		Optional<RecipeEntryInfo> recipeOpt = RecipeService.findRecipeForBinding(client, match.binding());
		if (recipeOpt.isEmpty()) {
			setStatus(Component.translatable("message.crafting-hotkeys.recipe_unavailable"), 0xFFEF5350, 3500L);
			return false;
		}

		RecipeEntryInfo info = recipeOpt.get();
		if (screen instanceof InventoryScreen && !info.fitsIn2x2()) {
			setStatus(Component.translatable("message.crafting-hotkeys.requires_table", info.displayName()), 0xFFFFCA28, 3500L);
			return false;
		}

		Optional<ContextMap> contextOpt = RecipeService.getContext(client);
		if (contextOpt.isEmpty()) {
			return false;
		}

		List<MissingIngredient> missing = RecipeService.findMissingIngredients(player, info.entry(), contextOpt.get());
		if (!missing.isEmpty()) {
			String summary = missing.stream()
					.limit(3)
					.map(m -> m.missingCount() + "x " + m.displayStack().getHoverName().getString())
					.collect(Collectors.joining(", "));
			if (missing.size() > 3) {
				summary += ", ...";
			}
			Component msg = Component.translatable("message.crafting-hotkeys.missing", summary);
			setStatus(msg, 0xFFEF5350, 4000L);
			player.sendOverlayMessage(msg);
			return false;
		}

		client.gameMode.handlePlaceRecipe(
				containerScreen.getMenu().containerId,
				info.entry().id(),
				match.craftMax()
		);
		setStatus(Component.translatable("message.crafting-hotkeys.placed", info.displayName()), 0xFF66BB6A, 2000L);
		return false;
	}

	private static void setStatus(Component message, int color, long durationMs) {
		statusMessage = message;
		statusColor = color;
		statusExpiresAt = System.currentTimeMillis() + durationMs;
	}

	private static void renderStatusOverlay(Minecraft client, Screen screen, GuiGraphicsExtractor graphics) {
		if (statusMessage == null || System.currentTimeMillis() > statusExpiresAt) {
			return;
		}
		Font font = client.font;
		int textWidth = font.width(statusMessage);
		int x = (screen.width - textWidth) / 2;
		int y = screen.height - 22;
		graphics.fill(x - 6, y - 4, x + textWidth + 6, y + 12, 0xCC111111);
		graphics.text(font, statusMessage, x, y, statusColor);
	}
}

package com.programmeracid.craftinghotkeys.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.programmeracid.craftinghotkeys.config.HotkeyBinding;
import com.programmeracid.craftinghotkeys.config.HotkeyConfigManager;
import com.programmeracid.craftinghotkeys.recipe.RecipeService;
import com.programmeracid.craftinghotkeys.recipe.RecipeService.MissingIngredient;
import com.programmeracid.craftinghotkeys.recipe.RecipeService.RecipeEntryInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * In-game menu for searching crafting recipes, selecting variants, and assigning keyboard shortcuts.
 */
public class CraftingHotkeysScreen extends Screen {
	private static final int LIST_LEFT = 16;
	private static final int TOP_BAR_Y = 28;
	private static final int LIST_TOP = 56;
	private static final int BOTTOM_MARGIN = 34;

	private final Screen parent;
	private EditBox searchBox;
	private Button filterButton;
	private Button assignButton;
	private Button clearButton;
	private RecipeListWidget recipeList;

	private List<RecipeEntryInfo> allRecipes = List.of();
	private RecipeEntryInfo selectedRecipe;
	private List<MissingIngredient> selectedMissing = List.of();
	private boolean boundOnly = false;
	private boolean capturingKey = false;
	private int detailX;
	private int detailWidth;

	public CraftingHotkeysScreen(Screen parent) {
		super(Component.translatable("screen.crafting-hotkeys.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		super.init();

		int listWidth = Math.max(190, Math.min(270, (this.width - 48) / 2));
		this.detailX = LIST_LEFT + listWidth + 16;
		this.detailWidth = this.width - this.detailX - 16;

		this.allRecipes = RecipeService.getAllCraftingRecipes(this.minecraft);

		String prevQuery = this.searchBox != null ? this.searchBox.getValue() : "";
		this.searchBox = new EditBox(this.font, LIST_LEFT, TOP_BAR_Y, listWidth - 86, 20, Component.translatable("screen.crafting-hotkeys.search"));
		this.searchBox.setHint(Component.translatable("screen.crafting-hotkeys.search_hint"));
		this.searchBox.setValue(prevQuery);
		this.searchBox.setResponder(q -> rebuildList());
		addRenderableWidget(this.searchBox);

		this.filterButton = addRenderableWidget(Button.builder(getFilterLabel(), btn -> {
			this.boundOnly = !this.boundOnly;
			btn.setMessage(getFilterLabel());
			rebuildList();
		}).bounds(LIST_LEFT + listWidth - 82, TOP_BAR_Y, 82, 20).build());

		int listHeight = Math.max(60, this.height - LIST_TOP - BOTTOM_MARGIN);
		this.recipeList = new RecipeListWidget(this.minecraft, listWidth, listHeight, LIST_TOP);
		this.recipeList.setX(LIST_LEFT);
		addRenderableWidget(this.recipeList);

		int controlsY = this.height - BOTTOM_MARGIN - 26;
		int assignWidth = Math.max(100, this.detailWidth - 68);
		this.assignButton = addRenderableWidget(Button.builder(
				Component.translatable("screen.crafting-hotkeys.assign"),
				btn -> startKeyCapture()
		).bounds(this.detailX, controlsY, assignWidth, 20).build());

		this.clearButton = addRenderableWidget(Button.builder(
				Component.translatable("screen.crafting-hotkeys.clear"),
				btn -> clearSelectedBinding()
		).bounds(this.detailX + assignWidth + 6, controlsY, 62, 20).build());

		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, btn -> onClose())
				.bounds(this.width / 2 - 75, this.height - 26, 150, 20)
				.build());

		rebuildList();
		updateSelectionButtons();
		setInitialFocus(this.searchBox);
	}

	private Component getFilterLabel() {
		return Component.translatable(this.boundOnly
				? "screen.crafting-hotkeys.filter.bound"
				: "screen.crafting-hotkeys.filter.all");
	}

	private void rebuildList() {
		if (this.recipeList == null) {
			return;
		}
		String query = this.searchBox != null ? this.searchBox.getValue().trim().toLowerCase() : "";
		List<RecipeEntryInfo> filtered = new ArrayList<>();

		for (RecipeEntryInfo info : this.allRecipes) {
			if (this.boundOnly && HotkeyConfigManager.findBindingForRecipe(info.signature()).isEmpty()) {
				continue;
			}
			if (!query.isEmpty()) {
				String name = info.displayName().toLowerCase();
				String id = info.signature().resultItemId().toLowerCase();
				if (!name.contains(query) && !id.contains(query)) {
					continue;
				}
			}
			filtered.add(info);
		}

		this.recipeList.replaceEntries(filtered);

		if (this.selectedRecipe != null) {
			for (RecipeListEntry entry : this.recipeList.children()) {
				if (entry.info.signature().equals(this.selectedRecipe.signature())) {
					this.recipeList.setSelected(entry);
					break;
				}
			}
		}
		if (this.recipeList.getSelected() == null && !this.recipeList.children().isEmpty()) {
			RecipeListEntry first = this.recipeList.children().getFirst();
			this.recipeList.setSelected(first);
			selectRecipe(first.info);
		} else if (this.recipeList.children().isEmpty()) {
			selectRecipe(null);
		}
	}

	private void selectRecipe(RecipeEntryInfo info) {
		this.selectedRecipe = info;
		this.capturingKey = false;
		if (info != null && this.minecraft != null && this.minecraft.player != null) {
			Optional<ContextMap> ctx = RecipeService.getContext(this.minecraft);
			this.selectedMissing = ctx
					.map(c -> RecipeService.findMissingIngredients(this.minecraft.player, info.entry(), c))
					.orElse(List.of());
		} else {
			this.selectedMissing = List.of();
		}
		updateSelectionButtons();
	}

	private void startKeyCapture() {
		if (this.selectedRecipe == null) {
			return;
		}
		this.capturingKey = true;
		updateSelectionButtons();
	}

	private void clearSelectedBinding() {
		if (this.selectedRecipe == null) {
			return;
		}
		this.capturingKey = false;
		HotkeyConfigManager.removeBinding(this.selectedRecipe.signature());
		if (this.boundOnly) {
			rebuildList();
		}
		updateSelectionButtons();
	}

	private void updateSelectionButtons() {
		if (this.assignButton == null || this.clearButton == null) {
			return;
		}
		boolean hasSelection = this.selectedRecipe != null;
		this.assignButton.active = hasSelection;
		if (this.capturingKey) {
			this.assignButton.setMessage(Component.translatable("screen.crafting-hotkeys.press_key"));
		} else {
			this.assignButton.setMessage(Component.translatable("screen.crafting-hotkeys.assign"));
		}
		boolean hasBinding = hasSelection && HotkeyConfigManager.findBindingForRecipe(this.selectedRecipe.signature()).isPresent();
		this.clearButton.active = hasBinding && !this.capturingKey;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (this.capturingKey && this.selectedRecipe != null) {
			if (event.isEscape()) {
				this.capturingKey = false;
				updateSelectionButtons();
				return true;
			}
			int keyCode = event.key();
			if (isModifierOnlyKey(keyCode)) {
				return true;
			}
			InputConstants.Key key = InputConstants.getKey(event);
			HotkeyConfigManager.setBinding(this.selectedRecipe.signature(), key.getName(), event.modifiers());
			this.capturingKey = false;
			updateSelectionButtons();
			return true;
		}
		return super.keyPressed(event);
	}

	private static boolean isModifierOnlyKey(int keyCode) {
		return keyCode == InputConstants.KEY_LSHIFT
				|| keyCode == InputConstants.KEY_RSHIFT
				|| keyCode == InputConstants.KEY_LCONTROL
				|| keyCode == InputConstants.KEY_RCONTROL
				|| keyCode == InputConstants.KEY_LALT
				|| keyCode == InputConstants.KEY_RALT
				|| keyCode == 343 // GLFW_KEY_LEFT_SUPER
				|| keyCode == 347; // GLFW_KEY_RIGHT_SUPER
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tickDelta) {
		super.extractRenderState(graphics, mouseX, mouseY, tickDelta);
		graphics.centeredText(this.font, this.title, this.width / 2, 10, 0xFFFFFFFF);
		renderDetailPanel(graphics, mouseX, mouseY);
	}

	private void renderDetailPanel(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		int panelTop = LIST_TOP;
		int panelBottom = this.height - BOTTOM_MARGIN;
		graphics.fill(this.detailX - 4, panelTop, this.detailX + this.detailWidth + 4, panelBottom, 0x66000000);

		if (this.selectedRecipe == null) {
			Component msg = this.allRecipes.isEmpty()
					? Component.translatable("screen.crafting-hotkeys.no_world")
					: Component.translatable("screen.crafting-hotkeys.no_selection");
			graphics.textWithWordWrap(this.font, msg, this.detailX + 8, panelTop + 16, this.detailWidth - 16, 0xFFAAAAAA);
			return;
		}

		// Result header
		ItemStack result = this.selectedRecipe.resultStack();
		graphics.item(result, this.detailX + 8, panelTop + 10);
		graphics.itemDecorations(this.font, result, this.detailX + 8, panelTop + 10);
		graphics.text(this.font, this.selectedRecipe.displayName(), this.detailX + 30, panelTop + 10, 0xFFFFFFFF);

		String typeLabel = this.selectedRecipe.shaped()
				? "Shaped (" + this.selectedRecipe.width() + "x" + this.selectedRecipe.height() + ")"
				: "Shapeless";
		graphics.text(this.font, typeLabel, this.detailX + 30, panelTop + 21, 0xFFAAAAAA);

		// Bound shortcut status
		Optional<HotkeyBinding> bindingOpt = HotkeyConfigManager.findBindingForRecipe(this.selectedRecipe.signature());
		String shortcutText = bindingOpt
				.map(b -> "Hotkey: " + b.getDisplayShortcut().getString())
				.orElse("Hotkey: None");
		int shortcutColor = bindingOpt.isPresent() ? 0xFFFFD54F : 0xFF888888;
		graphics.text(this.font, shortcutText, this.detailX + 8, panelTop + 38, shortcutColor);

		// 3x3 crafting grid preview
		int gridX = this.detailX + 10;
		int gridY = panelTop + 54;
		int slotSize = 20;
		long cycleIndex = System.currentTimeMillis() / 1000L;
		ItemStack hoveredStack = ItemStack.EMPTY;

		List<List<ItemStack>> slots = this.selectedRecipe.gridSlots();
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 3; col++) {
				int sx = gridX + col * slotSize;
				int sy = gridY + row * slotSize;
				graphics.fill(sx, sy, sx + 18, sy + 18, 0xFF333333);
				graphics.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xFF1E1E1E);

				List<ItemStack> candidates = slots.get(row * 3 + col);
				if (!candidates.isEmpty()) {
					ItemStack stack = candidates.get((int) (cycleIndex % candidates.size()));
					graphics.item(stack, sx + 1, sy + 1);
					if (mouseX >= sx && mouseX < sx + 18 && mouseY >= sy && mouseY < sy + 18) {
						hoveredStack = stack;
					}
				}
			}
		}

		// Arrow + output preview next to 3x3 grid
		int outX = gridX + 3 * slotSize + 14;
		int outY = gridY + slotSize;
		graphics.text(this.font, "->", gridX + 3 * slotSize + 2, outY + 5, 0xFFCCCCCC);
		graphics.fill(outX, outY, outX + 20, outY + 20, 0xFF444444);
		graphics.fill(outX + 1, outY + 1, outX + 19, outY + 19, 0xFF1E1E1E);
		graphics.item(result, outX + 2, outY + 2);
		graphics.itemDecorations(this.font, result, outX + 2, outY + 2);
		if (mouseX >= outX && mouseX < outX + 20 && mouseY >= outY && mouseY < outY + 20) {
			hoveredStack = result;
		}

		// Ingredient availability summary
		int infoY = gridY + 3 * slotSize + 10;
		if (this.selectedMissing.isEmpty()) {
			graphics.text(this.font, Component.translatable("screen.crafting-hotkeys.ingredients_ok"), this.detailX + 8, infoY, 0xFF66BB6A);
		} else {
			graphics.text(this.font, Component.translatable("screen.crafting-hotkeys.ingredients_missing"), this.detailX + 8, infoY, 0xFFEF5350);
			int lineY = infoY + 12;
			int maxY = this.height - BOTTOM_MARGIN - 32;
			for (MissingIngredient mi : this.selectedMissing) {
				if (lineY + 10 > maxY) {
					graphics.text(this.font, "...", this.detailX + 12, lineY, 0xFFEF9A9A);
					break;
				}
				String line = "- " + mi.missingCount() + "x " + mi.displayStack().getHoverName().getString();
				graphics.text(this.font, line, this.detailX + 12, lineY, 0xFFEF9A9A);
				lineY += 11;
			}
		}

		if (!hoveredStack.isEmpty()) {
			graphics.setTooltipForNextFrame(this.font, hoveredStack, mouseX, mouseY);
		}
	}

	@Override
	public void onClose() {
		if (this.minecraft != null) {
			this.minecraft.setScreenAndShow(this.parent);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private class RecipeListWidget extends ObjectSelectionList<RecipeListEntry> {
		public RecipeListWidget(Minecraft minecraft, int width, int height, int y) {
			super(minecraft, width, height, y, 24);
		}

		public void replaceEntries(List<RecipeEntryInfo> recipes) {
			clearEntries();
			for (RecipeEntryInfo info : recipes) {
				addEntry(new RecipeListEntry(info));
			}
		}

		@Override
		public int getRowWidth() {
			return this.width - 14;
		}

		@Override
		protected int scrollBarX() {
			return this.getX() + this.width - 6;
		}
	}

	private class RecipeListEntry extends ObjectSelectionList.Entry<RecipeListEntry> {
		private final RecipeEntryInfo info;

		public RecipeListEntry(RecipeEntryInfo info) {
			this.info = info;
		}

		@Override
		public Component getNarration() {
			return Component.literal(this.info.displayName());
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			if (event.button() == 0) {
				CraftingHotkeysScreen.this.recipeList.setSelected(this);
				CraftingHotkeysScreen.this.selectRecipe(this.info);
				return true;
			}
			return false;
		}

		@Override
		public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float tickDelta) {
			int x = getContentX();
			int y = getContentY();
			int w = getContentWidth();

			ItemStack stack = this.info.resultStack();
			graphics.item(stack, x + 2, y + 2);
			graphics.itemDecorations(CraftingHotkeysScreen.this.font, stack, x + 2, y + 2);

			Optional<HotkeyBinding> bindingOpt = HotkeyConfigManager.findBindingForRecipe(this.info.signature());
			String badge = bindingOpt.map(b -> "[" + b.getDisplayShortcut().getString() + "]").orElse("");
			int badgeWidth = badge.isEmpty() ? 0 : CraftingHotkeysScreen.this.font.width(badge) + 6;

			int maxNameWidth = Math.max(20, w - 26 - badgeWidth);
			String name = CraftingHotkeysScreen.this.font.plainSubstrByWidth(this.info.displayName(), maxNameWidth);
			graphics.text(CraftingHotkeysScreen.this.font, name, x + 24, y + 6, 0xFFFFFFFF);

			if (!badge.isEmpty()) {
				graphics.text(CraftingHotkeysScreen.this.font, badge, x + w - badgeWidth + 2, y + 6, 0xFFFFD54F);
			}
		}
	}
}

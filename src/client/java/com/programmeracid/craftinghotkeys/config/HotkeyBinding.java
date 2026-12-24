package com.programmeracid.craftinghotkeys.config;

import com.mojang.blaze3d.platform.InputConstants;
import com.programmeracid.craftinghotkeys.recipe.RecipeSignature;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Persistent mapping between a keyboard shortcut and a specific crafting recipe signature.
 */
public class HotkeyBinding {
	public static final int RELEVANT_MODIFIERS = InputConstants.MOD_CONTROL | InputConstants.MOD_ALT | InputConstants.MOD_SHIFT;

	private String keyName;
	private int modifiers;
	private String resultItemId;
	private int resultCount;
	private boolean shaped;
	private int width;
	private int height;
	private List<String> ingredientSignature = new ArrayList<>();

	public HotkeyBinding() {
	}

	public HotkeyBinding(String keyName, int modifiers, RecipeSignature signature) {
		this.keyName = keyName;
		this.modifiers = modifiers & RELEVANT_MODIFIERS;
		this.resultItemId = signature.resultItemId();
		this.resultCount = signature.resultCount();
		this.shaped = signature.shaped();
		this.width = signature.width();
		this.height = signature.height();
		this.ingredientSignature = new ArrayList<>(signature.ingredientSignature());
	}

	public String getKeyName() {
		return keyName;
	}

	public void setKeyName(String keyName) {
		this.keyName = keyName;
	}

	public int getModifiers() {
		return modifiers;
	}

	public void setModifiers(int modifiers) {
		this.modifiers = modifiers & RELEVANT_MODIFIERS;
	}

	public String getResultItemId() {
		return resultItemId;
	}

	public int getResultCount() {
		return resultCount;
	}

	public boolean isShaped() {
		return shaped;
	}

	public int getWidth() {
		return width;
	}

	public int getHeight() {
		return height;
	}

	public List<String> getIngredientSignature() {
		return ingredientSignature;
	}

	public boolean matchesSignature(RecipeSignature signature) {
		if (signature == null) {
			return false;
		}
		return resultCount == signature.resultCount()
				&& shaped == signature.shaped()
				&& width == signature.width()
				&& height == signature.height()
				&& java.util.Objects.equals(resultItemId, signature.resultItemId())
				&& java.util.Objects.equals(ingredientSignature, signature.ingredientSignature());
	}

	public boolean matchesShortcut(String otherKeyName, int otherModifiers) {
		return java.util.Objects.equals(keyName, otherKeyName)
				&& (modifiers & RELEVANT_MODIFIERS) == (otherModifiers & RELEVANT_MODIFIERS);
	}

	public Component getDisplayShortcut() {
		if (keyName == null || keyName.isEmpty()) {
			return Component.literal("Unbound");
		}
		StringBuilder sb = new StringBuilder();
		if ((modifiers & InputConstants.MOD_CONTROL) != 0) {
			sb.append("Ctrl + ");
		}
		if ((modifiers & InputConstants.MOD_ALT) != 0) {
			sb.append("Alt + ");
		}
		if ((modifiers & InputConstants.MOD_SHIFT) != 0) {
			sb.append("Shift + ");
		}
		try {
			InputConstants.Key key = InputConstants.getKey(keyName);
			sb.append(key.getDisplayName().getString());
		} catch (IllegalArgumentException e) {
			sb.append(keyName);
		}
		return Component.literal(sb.toString());
	}
}

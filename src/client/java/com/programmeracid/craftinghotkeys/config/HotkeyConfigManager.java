package com.programmeracid.craftinghotkeys.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.mojang.blaze3d.platform.InputConstants;
import com.programmeracid.craftinghotkeys.CraftingHotkeys;
import com.programmeracid.craftinghotkeys.recipe.RecipeSignature;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.input.KeyEvent;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Loads and persists crafting hotkey bindings to config/crafting-hotkeys.json.
 */
public final class HotkeyConfigManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Type BINDING_LIST_TYPE = new TypeToken<List<HotkeyBinding>>() {}.getType();
	private static final Path CONFIG_PATH = FabricLoader.getInstance()
			.getConfigDir()
			.resolve("crafting-hotkeys.json");

	private static final List<HotkeyBinding> BINDINGS = new ArrayList<>();

	public record MatchResult(HotkeyBinding binding, boolean craftMax) {
	}

	private HotkeyConfigManager() {
	}

	public static void load() {
		BINDINGS.clear();
		if (!Files.exists(CONFIG_PATH)) {
			return;
		}
		try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
			List<HotkeyBinding> loaded = GSON.fromJson(reader, BINDING_LIST_TYPE);
			if (loaded != null) {
				for (HotkeyBinding binding : loaded) {
					if (binding != null && binding.getKeyName() != null && binding.getResultItemId() != null) {
						BINDINGS.add(binding);
					}
				}
			}
		} catch (Exception e) {
			CraftingHotkeys.LOGGER.error("Failed to load crafting hotkeys config from {}", CONFIG_PATH, e);
		}
	}

	public static void save() {
		try {
			Files.createDirectories(CONFIG_PATH.getParent());
			try (Writer writer = Files.newBufferedWriter(CONFIG_PATH)) {
				GSON.toJson(BINDINGS, BINDING_LIST_TYPE, writer);
			}
		} catch (IOException e) {
			CraftingHotkeys.LOGGER.error("Failed to save crafting hotkeys config to {}", CONFIG_PATH, e);
		}
	}

	public static List<HotkeyBinding> getBindings() {
		return Collections.unmodifiableList(BINDINGS);
	}

	public static Optional<HotkeyBinding> findBindingForRecipe(RecipeSignature signature) {
		if (signature == null) {
			return Optional.empty();
		}
		for (HotkeyBinding binding : BINDINGS) {
			if (binding.matchesSignature(signature)) {
				return Optional.of(binding);
			}
		}
		return Optional.empty();
	}

	public static void setBinding(RecipeSignature signature, String keyName, int modifiers) {
		int cleanMods = modifiers & HotkeyBinding.RELEVANT_MODIFIERS;
		// Ensure one recipe per shortcut and one shortcut per recipe
		BINDINGS.removeIf(b -> b.matchesSignature(signature) || b.matchesShortcut(keyName, cleanMods));
		BINDINGS.add(new HotkeyBinding(keyName, cleanMods, signature));
		save();
	}

	public static boolean removeBinding(RecipeSignature signature) {
		boolean removed = BINDINGS.removeIf(b -> b.matchesSignature(signature));
		if (removed) {
			save();
		}
		return removed;
	}

	public static Optional<MatchResult> findMatchingBinding(KeyEvent event) {
		InputConstants.Key key = InputConstants.getKey(event);
		String keyName = key.getName();
		int mods = event.modifiers() & HotkeyBinding.RELEVANT_MODIFIERS;

		// Exact match first (allows Shift+Key to be bound explicitly)
		for (HotkeyBinding binding : BINDINGS) {
			if (binding.matchesShortcut(keyName, mods)) {
				return Optional.of(new MatchResult(binding, event.hasShiftDown()));
			}
		}

		// If Shift is held for "craft max", also allow matching an unmodified binding
		if ((mods & InputConstants.MOD_SHIFT) != 0) {
			int modsWithoutShift = mods & ~InputConstants.MOD_SHIFT;
			for (HotkeyBinding binding : BINDINGS) {
				if (binding.matchesShortcut(keyName, modsWithoutShift)) {
					return Optional.of(new MatchResult(binding, true));
				}
			}
		}

		return Optional.empty();
	}
}

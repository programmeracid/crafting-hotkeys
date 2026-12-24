package com.programmeracid.craftinghotkeys;

import com.mojang.blaze3d.platform.InputConstants;
import com.programmeracid.craftinghotkeys.config.HotkeyConfigManager;
import com.programmeracid.craftinghotkeys.crafting.CraftingHotkeyHandler;
import com.programmeracid.craftinghotkeys.gui.CraftingHotkeysScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public class CraftingHotkeysClient implements ClientModInitializer {
	private static KeyMapping openMenuKey;

	@Override
	public void onInitializeClient() {
		CraftingHotkeys.LOGGER.info("Initializing Crafting Hotkeys client");

		HotkeyConfigManager.load();
		CraftingHotkeyHandler.register();

		KeyMapping.Category category = KeyMapping.Category.register(
				Identifier.fromNamespaceAndPath(CraftingHotkeys.MOD_ID, "main")
		);
		openMenuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.crafting-hotkeys.open_menu",
				InputConstants.KEY_K,
				category
		));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (openMenuKey.consumeClick()) {
				client.setScreenAndShow(new CraftingHotkeysScreen(null));
			}
		});
	}
}

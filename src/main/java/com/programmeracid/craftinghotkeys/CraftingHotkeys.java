package com.programmeracid.craftinghotkeys;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CraftingHotkeys implements ModInitializer {
	public static final String MOD_ID = "crafting-hotkeys";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		LOGGER.info("Initializing Crafting Hotkeys");
	}
}

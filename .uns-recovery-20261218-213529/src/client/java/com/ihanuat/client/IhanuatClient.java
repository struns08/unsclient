package com.ihanuat.client;

import com.ihanuat.client.init.*;
import com.ihanuat.client.keybinds.Keybinds;
import com.ihanuat.client.render.HighlightRenderer;

import net.fabricmc.api.ClientModInitializer;

public class IhanuatClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		Keybinds.init();
		EventInit.init();
		HighlightRenderer.init();
	}
}
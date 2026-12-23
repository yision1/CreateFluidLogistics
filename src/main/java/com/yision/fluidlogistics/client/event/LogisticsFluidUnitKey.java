package com.yision.fluidlogistics.client.event;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelScreen;
import com.simibubi.create.content.logistics.redstoneRequester.RedstoneRequesterScreen;
import com.simibubi.create.content.logistics.stockTicker.StockKeeperRequestScreen;
import com.yision.fluidlogistics.content.logistics.factoryGauge.client.ResourceFactoryGaugeScreen;
import com.yision.fluidlogistics.infrastructure.config.Config;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;

public final class LogisticsFluidUnitKey {
	public static final KeyMapping TOGGLE = new KeyMapping("key.fluidlogistics.toggle_fluid_unit",
		KeyConflictContext.GUI, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Q,
		"itemGroup.fluidlogistics.fluidlogistics_tab");

	private static boolean held;

	private static boolean canToggle(Screen screen) {
		return (screen instanceof ResourceFactoryGaugeScreen || screen instanceof FactoryPanelScreen
			|| screen instanceof StockKeeperRequestScreen || screen instanceof RedstoneRequesterScreen)
			&& screen.children().stream().noneMatch(child -> child instanceof EditBox box && box.isFocused());
	}

	private static void toggle() {
		Config.LOGISTICS_MILLIBUCKETS.set(!Config.LOGISTICS_MILLIBUCKETS.get());
		Config.LOGISTICS_MILLIBUCKETS.save();
	}

	@SubscribeEvent
	public static void onKeyPressed(ScreenEvent.KeyPressed.Pre event) {
		if (!canToggle(event.getScreen()) || !TOGGLE.isActiveAndMatches(
			InputConstants.getKey(event.getKeyCode(), event.getScanCode())))
			return;
		if (!held)
			toggle();
		held = true;
		event.setCanceled(true);
	}

	@SubscribeEvent
	public static void onKeyReleased(ScreenEvent.KeyReleased.Pre event) {
		if (TOGGLE.matches(event.getKeyCode(), event.getScanCode()))
			held = false;
	}

	@SubscribeEvent
	public static void onClose(ScreenEvent.Closing event) {
		held = false;
	}

	@SubscribeEvent
	public static void onMousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
		if (canToggle(event.getScreen()) && TOGGLE.isActiveAndMatches(
			InputConstants.Type.MOUSE.getOrCreate(event.getButton()))) {
			toggle();
			event.setCanceled(true);
		}
	}
}

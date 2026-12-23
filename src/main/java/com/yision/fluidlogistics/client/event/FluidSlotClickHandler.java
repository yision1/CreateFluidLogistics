package com.yision.fluidlogistics.client.event;

import com.mojang.blaze3d.platform.InputConstants;
import com.simibubi.create.content.logistics.redstoneRequester.RedstoneRequesterMenu;
import com.simibubi.create.content.logistics.redstoneRequester.RedstoneRequesterScreen;
import com.yision.fluidlogistics.api.packager.client.PackageResourceClient;
import com.yision.fluidlogistics.content.logistics.fluidPackage.FluidPackageResourceType;
import com.yision.fluidlogistics.content.logistics.redstoneRequester.RedstoneRequesterAmountsAccess;
import com.yision.fluidlogistics.foundation.fluid.FluidAmountHelper;
import com.yision.fluidlogistics.foundation.fluid.FluidFilterHelper;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.SlotItemHandler;

public final class FluidSlotClickHandler {
	private static Screen swallowReleaseScreen;
	private static int swallowReleaseButton = -1;

	private FluidSlotClickHandler() {
	}

	@SubscribeEvent
	public static void onMouseButtonPressed(ScreenEvent.MouseButtonPressed.Pre event) {
		int button = event.getButton();
		if (button != InputConstants.MOUSE_BUTTON_LEFT && button != InputConstants.MOUSE_BUTTON_RIGHT) {
			return;
		}
		if (!(event.getScreen() instanceof RedstoneRequesterScreen screen) || !Screen.hasAltDown()) {
			return;
		}
		if (!(screen.getSlotUnderMouse() instanceof SlotItemHandler slot)
			|| slot.getItemHandler() != screen.getMenu().ghostInventory) {
			return;
		}
		if (handleRedstoneRequester(screen, slot.getSlotIndex())) {
			swallowReleaseScreen = screen;
			swallowReleaseButton = button;
			event.setCanceled(true);
		}
	}

	@SubscribeEvent
	public static void onMouseButtonReleased(ScreenEvent.MouseButtonReleased.Pre event) {
		if (swallowReleaseButton == -1) {
			return;
		}
		boolean matches = event.getScreen() == swallowReleaseScreen && event.getButton() == swallowReleaseButton;
		swallowReleaseScreen = null;
		swallowReleaseButton = -1;
		if (matches) {
			event.setCanceled(true);
		}
	}

	private static boolean handleRedstoneRequester(RedstoneRequesterScreen screen, int slotIndex) {
		RedstoneRequesterMenu menu = screen.getMenu();
		ItemStack carried = menu.getCarried();
		if (PackageResourceClient.trySubmitRequestSelector(menu, slotIndex, carried)) {
			return true;
		}

		FluidStack fluid = FluidFilterHelper.resolveFluid(menu.contentHolder.getLevel(), carried);
		if (fluid.isEmpty()) {
			return false;
		}

		PackageResourceClient.submitGhostItem(menu, slotIndex, FluidPackageResourceType.createFluidKey(fluid));
		((RedstoneRequesterAmountsAccess) screen).fluidlogistics$getAmounts()
			.set(slotIndex, FluidAmountHelper.DEFAULT_FLUID_REQUEST_AMOUNT);
		return true;
	}
}

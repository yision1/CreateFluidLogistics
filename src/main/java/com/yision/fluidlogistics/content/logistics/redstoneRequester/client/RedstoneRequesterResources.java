package com.yision.fluidlogistics.content.logistics.redstoneRequester.client;

import java.util.ArrayList;
import java.util.List;

import com.simibubi.create.content.logistics.redstoneRequester.RedstoneRequesterMenu;
import com.simibubi.create.foundation.gui.widget.ScrollInput;
import com.simibubi.create.foundation.utility.CreateLang;
import com.yision.fluidlogistics.api.packager.PackageResourceDisplay;
import com.yision.fluidlogistics.api.packager.PackageResources;
import com.yision.fluidlogistics.api.packager.client.PackageResourceClient;
import com.yision.fluidlogistics.foundation.fluid.FluidFilterHelper;
import com.yision.fluidlogistics.foundation.gui.LogisticsFluidAmounts;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.items.SlotItemHandler;

public final class RedstoneRequesterResources {
	private static final int SLOT_X = 27;
	private static final int SLOT_Y = 28;
	private static final int SLOT_SPACING = 20;
	private static final int SLOT_SIZE = 16;

	private ItemStack hintStack = ItemStack.EMPTY;
	private boolean hasFluid;
	private long nextHintCheck;

	public String amountText(List<Integer> amounts, ItemStack stack, int x, int guiLeft, String fallback) {
		int slotIndex = (x - (guiLeft + SLOT_X)) / SLOT_SPACING;
		if (slotIndex < 0 || slotIndex >= amounts.size()) {
			return fallback;
		}
		return PackageResources.formatAmount(stack, amounts.get(slotIndex), PackageResourceDisplay.Format.COMPACT)
			.orElse(fallback);
	}

	public void renderHint(RedstoneRequesterMenu menu, Slot hoveredSlot, GuiGraphics graphics, Font font,
		int mouseX, int mouseY) {
		if (!(hoveredSlot instanceof SlotItemHandler slot) || slot.getItemHandler() != menu.ghostInventory
			|| slot.hasItem()) {
			return;
		}

		ItemStack carried = menu.getCarried();
		if (carried.isEmpty()) {
			return;
		}

		Component hint = PackageResourceClient.getRequestSelectorHint(carried).orElse(null);
		if (hint == null) {
			if (!hasContainedFluid(menu, carried)) {
				return;
			}
			hint = CreateLang.translateDirect("fluidlogistics.redstone_requester.hold_alt_to_set_contained_fluid");
		}

		graphics.renderComponentTooltip(font,
			List.of(hint.copy().withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC)),
			mouseX, mouseY);
	}

	private boolean hasContainedFluid(RedstoneRequesterMenu menu, ItemStack carried) {
		var level = menu.contentHolder.getLevel();
		long now = level.getGameTime();
		if (now >= nextHintCheck
			|| !ItemStack.isSameItemSameComponents(carried, hintStack)) {
			hintStack = carried.copyWithCount(1);
			hasFluid = !FluidFilterHelper.resolveFluid(level, carried).isEmpty();
			nextHintCheck = now + 10;
		}
		return hasFluid;
	}

	public List<Component> tooltip(RedstoneRequesterMenu menu, Slot hoveredSlot, List<Integer> amounts,
		List<Component> tooltip) {
		if (!(hoveredSlot instanceof SlotItemHandler slot) || slot.getItemHandler() != menu.ghostInventory)
			return tooltip;

		int index = slot.getSlotIndex();
		ItemStack stack = slot.getItem();
		Component name = PackageResources.nameOf(stack).orElse(null);
		if (name == null || index < 0 || index >= amounts.size() || tooltip.isEmpty())
			return tooltip;

		int amount = amounts.get(index);
		String text = PackageResources.formatAmount(stack, amount, PackageResourceDisplay.Format.PRECISE)
			.orElse(Integer.toString(amount));
		List<Component> lines = new ArrayList<>(tooltip);
		lines.set(0, CreateLang.translate("gui.factory_panel.send_item", name.copy().append(" x" + text))
			.color(ScrollInput.HEADER_RGB)
			.component());
		return lines;
	}

	public boolean scroll(RedstoneRequesterMenu menu, List<Integer> amounts, int x, int y,
		double mouseX, double mouseY, double scrollY) {
		int inputY = y + SLOT_Y;
		if (mouseY < inputY || mouseY >= inputY + SLOT_SIZE) {
			return false;
		}
		for (int i = 0; i < amounts.size(); i++) {
			int inputX = x + SLOT_X + i * SLOT_SPACING;
			if (mouseX < inputX || mouseX >= inputX + SLOT_SIZE) {
				continue;
			}
			ItemStack stack = menu.ghostInventory.getStackInSlot(i);
			var adjusted = LogisticsFluidAmounts.adjustAmount(stack, new PackageResourceDisplay.Adjustment(
				amounts.get(i),
				scrollY > 0,
				Screen.hasShiftDown(),
				Screen.hasControlDown(),
				1,
				Integer.MAX_VALUE,
				Mth.ceil(Math.abs(scrollY)),
				PackageResourceDisplay.Interaction.REDSTONE_REQUESTER));
			if (adjusted.isEmpty()) {
				return false;
			}
			amounts.set(i, adjusted.getAsInt());
			return true;
		}
		return false;
	}
}

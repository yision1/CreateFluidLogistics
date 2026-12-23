package com.yision.fluidlogistics.content.logistics.factoryGauge.client;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.foundation.gui.widget.ScrollInput;
import com.simibubi.create.foundation.utility.CreateLang;
import com.yision.fluidlogistics.api.packager.PackageResourceDisplay;
import com.yision.fluidlogistics.api.packager.PackageResources;
import com.yision.fluidlogistics.foundation.gui.LogisticsFluidAmounts;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class FactoryPanelResources {
	private FactoryPanelResources() {
	}

	public static List<Component> tooltip(BigItemStack itemStack, boolean restocker, List<Component> tooltips) {
		Component resourceName = PackageResources.nameOf(itemStack.stack)
			.orElse(null);
		if (resourceName == null) {
			return tooltips;
		}

		String amountText = PackageResources.formatAmount(itemStack.stack, itemStack.count,
			PackageResourceDisplay.Format.PRECISE)
			.orElse(Integer.toString(itemStack.count));
		List<Component> resourceTooltips = new ArrayList<>();
		String header = restocker ? resourceName.getString() : resourceName.getString() + " x" + amountText;
		resourceTooltips.add(CreateLang.translate("gui.factory_panel.sending_item", header)
			.color(ScrollInput.HEADER_RGB)
			.component());
		if (restocker) {
			resourceTooltips.add(CreateLang.translate("gui.factory_panel.sending_item_tip")
				.style(ChatFormatting.GRAY)
				.component());
			resourceTooltips.add(CreateLang.translate("gui.factory_panel.sending_item_tip_1")
				.style(ChatFormatting.GRAY)
				.component());
		} else {
			resourceTooltips.add(CreateLang.translate("gui.factory_panel.scroll_to_change_amount")
				.style(ChatFormatting.DARK_GRAY)
				.style(ChatFormatting.ITALIC)
				.component());
			resourceTooltips.add(CreateLang.translate("gui.factory_panel.left_click_disconnect")
				.style(ChatFormatting.DARK_GRAY)
				.style(ChatFormatting.ITALIC)
				.component());
		}
		return resourceTooltips;
	}

	public static OptionalInt adjustAmount(BigItemStack itemStack, int value) {
		PackageResourceDisplay display = PackageResources.displayOf(itemStack.stack)
			.orElse(null);
		if (display == null)
			return OptionalInt.empty();

		int maximum = display.factoryPanelRestockPolicy(itemStack.stack)
			.maxRequestPerBatch();
		return LogisticsFluidAmounts.adjustAmount(itemStack.stack,
			new PackageResourceDisplay.Adjustment(
				itemStack.count,
				value > itemStack.count,
				Screen.hasShiftDown(),
				Screen.hasControlDown(),
				1,
				maximum,
				1,
				PackageResourceDisplay.Interaction.FACTORY_PANEL));
	}
}

package com.yision.fluidlogistics.content.logistics.stockTicker;

import java.util.ArrayList;
import java.util.List;

import com.simibubi.create.content.logistics.BigItemStack;
import com.yision.fluidlogistics.api.packager.PackageResourceDisplay;
import com.yision.fluidlogistics.api.packager.PackageResources;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public final class StockKeeperResourceRenderer {
	private StockKeeperResourceRenderer() {
	}

	public static List<Component> withResourceAmount(List<Component> nativeLines, String amount) {
		if (nativeLines.isEmpty()) {
			return nativeLines;
		}
		List<Component> lines = new ArrayList<>(nativeLines);
		lines.add(1, Component.literal(amount).withStyle(ChatFormatting.GRAY));
		return lines;
	}

	public static boolean renderItemTooltip(GuiGraphics graphics, Font font, ItemStack stack,
		BigItemStack entry, int mouseX, int mouseY) {
		var amount = PackageResources.formatAmount(
			entry.stack, entry.count, PackageResourceDisplay.Format.PRECISE);
		if (amount.isPresent()) {
			List<Component> lines = Screen.getTooltipFromItem(Minecraft.getInstance(), stack);
			graphics.renderTooltip(font, withResourceAmount(lines, amount.get()),
				stack.getTooltipImage(), stack, mouseX, mouseY);
			return true;
		}
		return false;
	}
}

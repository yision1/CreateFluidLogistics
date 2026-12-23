package com.yision.fluidlogistics.foundation.gui;

import java.util.OptionalInt;

import com.yision.fluidlogistics.api.packager.PackageResourceDisplay.Adjustment;
import com.yision.fluidlogistics.api.packager.PackageResources;
import com.yision.fluidlogistics.content.logistics.fluidPackage.FluidProxyRegistry;
import com.yision.fluidlogistics.foundation.fluid.FluidAmountHelper;
import com.yision.fluidlogistics.infrastructure.config.Config;

import net.minecraft.world.item.ItemStack;

public final class LogisticsFluidAmounts {
	private LogisticsFluidAmounts() {
	}

	public static OptionalInt adjustAmount(ItemStack stack, Adjustment adjustment) {
		return adjustAmount(stack, adjustment, false);
	}

	public static OptionalInt adjustAmount(ItemStack stack, Adjustment adjustment, boolean scrolling) {
		if (!FluidProxyRegistry.isProxy(stack))
			return PackageResources.adjustAmount(stack, adjustment);

		boolean millibuckets = Config.LOGISTICS_MILLIBUCKETS.get();
		int unit = millibuckets ? 1 : FluidAmountHelper.MB_PER_BUCKET;
		int step = switch (adjustment.interaction()) {
		case STOCK_KEEPER_INVENTORY, STOCK_KEEPER_ORDER -> {
			if (!scrolling && adjustment.shift()) {
				int capacity = Config.getFluidPerPackage();
				yield millibuckets ? Math.max(1, capacity / 10) : capacity;
			}
			yield adjustment.control() ? 10 * unit : unit;
		}
		default -> adjustment.shift() ? 10 * unit : unit;
		};
		int delta = adjustment.forward() ? step : -step;
		return OptionalInt.of(FluidAmountHelper.adjustByDelta(adjustment.currentAmount(), delta,
			adjustment.minAmount(), adjustment.maxAmount(), adjustment.steps()));
	}
}

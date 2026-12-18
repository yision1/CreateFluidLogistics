package com.yision.fluidlogistics.foundation.fluid;

import com.yision.fluidlogistics.content.logistics.fluidPackage.FluidProxyRegistry;

import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.fluids.FluidStack;

public final class FluidDisplayHelper {
	private FluidDisplayHelper() {
	}

	public static FluidStack getDisplayFluid(ItemStack stack) {
		return FluidProxyRegistry.getFluid(stack);
	}
}

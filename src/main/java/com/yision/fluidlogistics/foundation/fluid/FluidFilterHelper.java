package com.yision.fluidlogistics.foundation.fluid;

import com.simibubi.create.content.logistics.filter.FilterItemStack;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import net.neoforged.neoforge.fluids.FluidStack;

public final class FluidFilterHelper {
	private FluidFilterHelper() {
	}

	public static FluidStack resolveFluid(Level level, ItemStack stack) {
		if (stack == null || stack.isEmpty())
			return FluidStack.EMPTY;

		return FilterItemStack.of(stack.copyWithCount(1)).fluid(level);
	}
}

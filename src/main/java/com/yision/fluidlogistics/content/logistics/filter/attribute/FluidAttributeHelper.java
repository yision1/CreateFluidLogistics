package com.yision.fluidlogistics.content.logistics.filter.attribute;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.content.logistics.filter.AttributeFilterWhitelistMode;
import com.simibubi.create.content.logistics.item.filter.attribute.ItemAttribute;
import com.yision.fluidlogistics.content.logistics.fluidPackage.FluidPackageResourceType;
import com.yision.fluidlogistics.foundation.fluid.FluidFilterHelper;

import net.createmod.catnip.data.Pair;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;

public class FluidAttributeHelper {
	@Nullable
	public static Boolean testAttributes(Level level, FluidStack stack, AttributeFilterWhitelistMode mode,
		List<Pair<ItemAttribute, Boolean>> tests) {
		boolean hasFluidAttribute = false;
		for (Pair<ItemAttribute, Boolean> test : tests) {
			if (!(test.getFirst() instanceof FluidAttribute attribute)) {
				continue;
			}
			hasFluidAttribute = true;
			boolean matches = attribute.appliesTo(stack, level) != test.getSecond();
			if (mode == AttributeFilterWhitelistMode.WHITELIST_CONJ) {
				if (!matches) {
					return false;
				}
			} else if (matches) {
				return mode == AttributeFilterWhitelistMode.WHITELIST_DISJ;
			}
		}
		return hasFluidAttribute ? mode != AttributeFilterWhitelistMode.WHITELIST_DISJ : null;
	}

	public static List<FluidStack> extractFluids(ItemStack stack, Level level) {
		List<FluidStack> result = new ArrayList<>();
		Set<FluidStackKey> seen = new HashSet<>();

		addIfNew(result, seen, FluidPackageResourceType.getFluid(stack));

		IFluidHandlerItem handler = stack.getCapability(Capabilities.FluidHandler.ITEM);
		if (handler != null) {
			for (int i = 0; i < handler.getTanks(); i++)
				addIfNew(result, seen, handler.getFluidInTank(i));
		}

		if (result.isEmpty())
			addIfNew(result, seen, FluidFilterHelper.resolveFluid(level, stack));

		return result;
	}

	private static void addIfNew(List<FluidStack> result, Set<FluidStackKey> seen, FluidStack fluid) {
		if (fluid.isEmpty())
			return;
		FluidStackKey key = new FluidStackKey(fluid);
		if (seen.add(key))
			result.add(fluid);
	}

	record FluidStackKey(Fluid fluid, DataComponentPatch components) {
		FluidStackKey(FluidStack stack) {
			this(stack.getFluid(), stack.getComponentsPatch());
		}
	}
}

package com.yision.fluidlogistics.content.logistics.factoryGauge.builtin;

import java.util.Optional;

import org.jetbrains.annotations.ApiStatus;

import com.simibubi.create.content.logistics.filter.FilterItem;
import com.yision.fluidlogistics.api.factorygauge.FactoryGaugeFilterResolver;
import com.yision.fluidlogistics.api.packager.PackageResources;
import com.yision.fluidlogistics.content.logistics.fluidPackage.FluidPackageResourceType;
import com.yision.fluidlogistics.foundation.fluid.FluidFilterHelper;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import net.neoforged.neoforge.fluids.FluidStack;

@ApiStatus.Internal
public final class FluidContainerProbe implements FactoryGaugeFilterResolver {
	public static final FluidContainerProbe INSTANCE = new FluidContainerProbe();

	private FluidContainerProbe() {
	}

	@Override
	public Optional<ItemStack> resolve(Level level, ItemStack candidateCopy) {
		if (candidateCopy == null || candidateCopy.isEmpty()
			|| candidateCopy.getItem() instanceof FilterItem)
			return Optional.empty();

		if (isFluidKey(candidateCopy))
			return Optional.of(candidateCopy.copyWithCount(1));

		FluidStack fluid = FluidFilterHelper.resolveFluid(level, candidateCopy);
		if (fluid.isEmpty())
			return Optional.empty();

		ItemStack key = FluidPackageResourceType.createFluidKey(fluid.copyWithAmount(1));
		return isFluidKey(key) ? Optional.of(key) : Optional.empty();
	}

	private static boolean isFluidKey(ItemStack stack) {
		return PackageResources.findType(stack)
			.map(type -> type.id().equals(FluidPackageResourceType.FLUID))
			.orElse(false);
	}
}

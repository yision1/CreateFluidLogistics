package com.yision.fluidlogistics.api.packager;

import com.yision.fluidlogistics.content.logistics.fluidPackage.FluidPackageResourceType;
import com.yision.fluidlogistics.infrastructure.config.Config;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.fluids.FluidStack;

@Deprecated
public final class PackageResourceTypes {
	public static final ResourceLocation FLUID = FluidPackageResourceType.FLUID;

	private PackageResourceTypes() {
		throw new AssertionError("This class should not be instantiated");
	}

	public static PackageResourceType fluid() {
		return FluidPackageResourceType.fluid();
	}

	public static ItemStack createFluidKey(FluidStack fluid) {
		return FluidPackageResourceType.createFluidKey(fluid);
	}

	public static FluidStack getFluid(ItemStack carrierOrKey) {
		return FluidPackageResourceType.getFluid(carrierOrKey);
	}

	public static int getFluidPerPackage() {
		return Config.getFluidPerPackage();
	}
}

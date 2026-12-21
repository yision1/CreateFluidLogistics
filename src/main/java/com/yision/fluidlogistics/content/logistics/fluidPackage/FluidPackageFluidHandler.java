package com.yision.fluidlogistics.content.logistics.fluidPackage;

import com.yision.fluidlogistics.infrastructure.config.Config;

import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;

public class FluidPackageFluidHandler implements IFluidHandlerItem {
	private final ItemStack container;

	public FluidPackageFluidHandler(ItemStack container) {
		this.container = container;
	}

	@Override
	public ItemStack getContainer() {
		return container;
	}

	@Override
	public int getTanks() {
		return FluidPackageContentHelper.getTanks(container).size();
	}

	@Override
	public FluidStack getFluidInTank(int tank) {
		return FluidPackageContentHelper.getFluidInTank(container, tank);
	}

	@Override
	public int getTankCapacity(int tank) {
		return tank >= 0 && tank < getTanks() ? Config.getFluidPerPackage() : 0;
	}

	@Override
	public int fill(FluidStack resource, FluidAction action) {
		return 0;
	}

	@Override
	public FluidStack drain(int maxDrain, FluidAction action) {
		if (maxDrain < FluidPackageContentHelper.PACKAGE_DRAIN_AMOUNT) {
			return FluidStack.EMPTY;
		}
		return FluidPackageContentHelper.drainMatchingBucket(container, null, action.simulate());
	}

	@Override
	public FluidStack drain(FluidStack resource, FluidAction action) {
		if (resource.getAmount() < FluidPackageContentHelper.PACKAGE_DRAIN_AMOUNT) {
			return FluidStack.EMPTY;
		}
		return FluidPackageContentHelper.drainMatchingBucket(container, resource, action.simulate());
	}

	@Override
	public boolean isFluidValid(int tank, FluidStack stack) {
		return false;
	}
}

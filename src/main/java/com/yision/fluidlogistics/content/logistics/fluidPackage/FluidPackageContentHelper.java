package com.yision.fluidlogistics.content.logistics.fluidPackage;

import static com.yision.fluidlogistics.registry.AllDataComponents.PACKAGE_FLUID_CONTENT;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.foundation.item.ItemHelper;
import com.yision.fluidlogistics.datacomponent.FluidTankContent;
import com.yision.fluidlogistics.datacomponent.PackageFluidContents;
import com.yision.fluidlogistics.infrastructure.config.Config;
import com.yision.fluidlogistics.registry.AllItems;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.items.ItemStackHandler;

public final class FluidPackageContentHelper {
	public static final int PACKAGE_DRAIN_AMOUNT = FluidType.BUCKET_VOLUME;

	private FluidPackageContentHelper() {
	}

	public static FluidStack getSingleContainedFluid(ItemStack packageStack) {
		if (packageStack == null || !PackageItem.isPackage(packageStack) || hasItemContents(packageStack)) {
			return FluidStack.EMPTY;
		}
		return getContainedFluid(packageStack);
	}

	public static FluidStack getContainedFluid(ItemStack packageStack) {
		List<FluidTankContent> tanks = getTanks(packageStack);
		return tanks.size() == 1 ? tanks.getFirst().fluid() : FluidStack.EMPTY;
	}

	public static List<FluidTankContent> getTanks(ItemStack packageStack) {
		if (packageStack == null || !PackageItem.isPackage(packageStack))
			return List.of();
		PackageFluidContents content = packageStack.get(PACKAGE_FLUID_CONTENT);
		return content == null ? List.of() : content.tanks();
	}

	static FluidStack getFluidInTank(ItemStack packageStack, int tank) {
		List<FluidTankContent> tanks = getTanks(packageStack);
		return tank >= 0 && tank < tanks.size() ? tanks.get(tank).fluid() : FluidStack.EMPTY;
	}

	public static List<FluidStack> getContainedFluids(ItemStack packageStack) {
		return getTanks(packageStack).stream().map(FluidTankContent::fluid).toList();
	}

	public static ItemStackHandler readRawContents(ItemStack packageStack) {
		ItemContainerContents component = packageStack.getOrDefault(
			AllDataComponents.PACKAGE_CONTENTS, ItemContainerContents.EMPTY);
		ItemStackHandler contents = new ItemStackHandler(Math.max(PackageItem.SLOTS, component.getSlots()));
		ItemHelper.fillItemStackHandler(component, contents);
		return contents;
	}

	public static boolean hasItemContents(ItemStack packageStack) {
		return packageStack.getOrDefault(AllDataComponents.PACKAGE_CONTENTS, ItemContainerContents.EMPTY)
			.nonEmptyItems().iterator().hasNext();
	}

	public static ItemStack createCanonicalPackage(FluidStack fluid) {
		ItemStack packageStack = AllItems.createFluidPackage();
		setCanonicalContents(packageStack, fluid);
		return packageStack;
	}

	public static void setCanonicalContents(ItemStack packageStack, FluidStack fluid) {
		if (packageStack == null || !PackageItem.isPackage(packageStack)) {
			throw new IllegalArgumentException("Cannot replace invalid package contents");
		}
		int capacity = Config.getFluidPerPackage();
		if (fluid.isEmpty() || fluid.getAmount() > capacity) {
			throw new IllegalArgumentException("fluid amount must be between 1 and " + capacity + " mB");
		}
		PackageFluidContents content = packageStack.get(PACKAGE_FLUID_CONTENT);
		if (content != null && content.tanks().size() > 1) {
			throw new IllegalArgumentException("Combined package must be split before replacing fluid contents");
		}
		if (FluidPackageItem.isFluidPackage(packageStack) && hasItemContents(packageStack)) {
			throw new IllegalArgumentException("Fluid package cannot contain ordinary items");
		}
		packageStack.set(PACKAGE_FLUID_CONTENT, PackageFluidContents.single(fluid));
	}

	public static FluidStack peekDrainOneBucket(ItemStack packageStack) {
		return drainOneBucket(packageStack, true);
	}

	public static FluidStack drainOneBucket(ItemStack packageStack, boolean simulate) {
		return drainOneBucket(packageStack, 0, simulate);
	}

	static FluidStack drainMatchingBucket(ItemStack packageStack, @Nullable FluidStack filter, boolean simulate) {
		if (packageStack.getCount() != 1 || !PackageItem.isPackage(packageStack))
			return FluidStack.EMPTY;
		PackageFluidContents content = packageStack.get(PACKAGE_FLUID_CONTENT);
		if (content == null)
			return FluidStack.EMPTY;
		for (int i = 0; i < content.tanks().size(); i++) {
			FluidTankContent tank = content.tanks().get(i);
			if (tank.getAmount() >= PACKAGE_DRAIN_AMOUNT && (filter == null || tank.matches(filter)))
				return drainOneBucket(packageStack, content, i, simulate);
		}
		return FluidStack.EMPTY;
	}

	public static FluidStack drainOneBucket(ItemStack packageStack, int tank, boolean simulate) {
		if (packageStack == null || !PackageItem.isPackage(packageStack) || packageStack.getCount() != 1) {
			return FluidStack.EMPTY;
		}
		PackageFluidContents content = packageStack.get(PACKAGE_FLUID_CONTENT);
		if (content == null || tank < 0 || tank >= content.tanks().size()) {
			return FluidStack.EMPTY;
		}
		if (content.tanks().get(tank).getAmount() < PACKAGE_DRAIN_AMOUNT)
			return FluidStack.EMPTY;
		return drainOneBucket(packageStack, content, tank, simulate);
	}

	private static FluidStack drainOneBucket(ItemStack packageStack, PackageFluidContents content, int tank,
		boolean simulate) {
		FluidTankContent contained = content.tanks().get(tank);
		FluidStack drained = contained.fluid();
		drained.setAmount(PACKAGE_DRAIN_AMOUNT);
		if (!simulate) {
			List<FluidTankContent> remainingTanks = new ArrayList<>(content.tanks());
			int remaining = contained.getAmount() - PACKAGE_DRAIN_AMOUNT;
			if (remaining <= 0) {
				remainingTanks.remove(tank);
			} else {
				remainingTanks.set(tank, new FluidTankContent(drained.copyWithAmount(remaining)));
			}
			if (remainingTanks.isEmpty()) {
				packageStack.remove(PACKAGE_FLUID_CONTENT);
				if (!hasItemContents(packageStack)) {
					packageStack.shrink(1);
				}
			} else {
				packageStack.set(PACKAGE_FLUID_CONTENT, new PackageFluidContents(remainingTanks));
			}
		}
		return drained;
	}
}

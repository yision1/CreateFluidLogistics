package com.yision.fluidlogistics.content.logistics.fluidPackage;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.jetbrains.annotations.ApiStatus;

import com.simibubi.create.content.logistics.box.PackageEntity;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.yision.fluidlogistics.FluidLogistics;
import com.yision.fluidlogistics.api.packager.PackageDestroyContext;
import com.yision.fluidlogistics.api.packager.PackageInspection;
import com.yision.fluidlogistics.api.packager.PackageResource;
import com.yision.fluidlogistics.api.packager.PackageResourceDisplay;
import com.yision.fluidlogistics.api.packager.PackageResourceGoggleInformation;
import com.yision.fluidlogistics.api.packager.PackageResourceType;
import com.yision.fluidlogistics.api.packager.PackageUnpackContext;
import com.yision.fluidlogistics.compat.CompatMods;
import com.yision.fluidlogistics.compat.createenchantmentindustry.CreateEnchantmentIndustryCompat;
import com.yision.fluidlogistics.datacomponent.FluidTankContent;
import com.yision.fluidlogistics.datacomponent.PackageFluidContents;
import com.yision.fluidlogistics.foundation.fluid.FluidAmountHelper;
import com.yision.fluidlogistics.infrastructure.config.Config;
import com.yision.fluidlogistics.registry.AllDataComponents;
import com.yision.fluidlogistics.registry.AllItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

@ApiStatus.Internal
public final class FluidPackageResourceType {
	public static final ResourceLocation FLUID = FluidLogistics.asResource("fluid");
	private static final PackageResourceType FLUID_TYPE = new FluidResourceType();

	private FluidPackageResourceType() {
		throw new AssertionError("This class should not be instantiated");
	}

	public static PackageResourceType fluid() {
		return FLUID_TYPE;
	}

	public static ItemStack createFluidKey(FluidStack fluid) {
		if (fluid == null || fluid.isEmpty()) {
			return ItemStack.EMPTY;
		}
		return FluidProxyRegistry.createKey(fluid);
	}

	public static FluidStack getFluid(ItemStack carrierOrKey) {
		return carrierOrKey == null ? FluidStack.EMPTY : FluidProxyRegistry.getFluid(carrierOrKey);
	}


	private static final class FluidResourceType
		implements PackageResourceType, PackageResourceGoggleInformation {
		private static final PackageResourceDisplay DISPLAY = new FluidResourceDisplay();

		@Override
		public ResourceLocation id() {
			return FluidPackageResourceType.FLUID;
		}

		@Override
		public Collection<Item> keyItems() {
			return FluidProxyRegistry.items();
		}

		@Override
		public boolean isValidCarrier(ItemStack stack) {
			return stack != null && FluidProxyRegistry.isProxy(stack);
		}

		@Override
		public ItemStack normalizeKey(ItemStack stack) {
			if (!isValidCarrier(stack)) {
				throw new IllegalArgumentException("invalid fluid resource carrier");
			}
			return FluidProxyRegistry.createKey(getFluid(stack));
		}

		@Override
		public boolean matches(ItemStack firstNormalizedKey, ItemStack secondNormalizedKey) {
			if (!isValidCarrier(firstNormalizedKey) || !isValidCarrier(secondNormalizedKey)) {
				return false;
			}
			return FluidStack.isSameFluidSameComponents(
				getFluid(firstNormalizedKey), getFluid(secondNormalizedKey));
		}

		@Override
		public int identityHash(ItemStack normalizedKey) {
			return ItemStack.hashItemAndComponents(normalizeKey(normalizedKey));
		}

		@Override
		public int maxPerPackage(ItemStack normalizedKey) {
			normalizeKey(normalizedKey);
			return Config.getFluidPerPackage();
		}

		@Override
		public int remainingCombinedCapacity(ItemStack packageStack, ItemStack normalizedKey) {
			var contents = packageStack.get(AllDataComponents.PACKAGE_FLUID_CONTENT);
			int capacity = Config.getFluidPerPackage();
			if (contents == null) {
				return capacity;
			}
			FluidStack fluid = getFluid(normalizedKey);
			boolean hasSlot = contents.tanks().size() < PackageFluidContents.MAX_FLUIDS;
			for (FluidTankContent tank : contents.tanks()) {
				capacity -= tank.getAmount();
				hasSlot |= FluidStack.isSameFluidSameComponents(tank.fluid(), fluid);
			}
			return hasSlot ? capacity : 0;
		}

		@Override
		public ItemStack createPackage(ItemStack normalizedKey, int amount) {
			ItemStack key = normalizeKey(normalizedKey);
			if (amount <= 0 || amount > Config.getFluidPerPackage()) {
				throw new IllegalArgumentException("invalid fluid resource amount");
			}
			return FluidPackageContentHelper.createCanonicalPackage(getFluid(key).copyWithAmount(amount));
		}

		@Override
		public List<PackageResource> readPackageResources(ItemStack packageStack) {
			var content = packageStack.get(AllDataComponents.PACKAGE_FLUID_CONTENT);
			if (content == null || content.isEmpty()) {
				return List.of();
			}
			return content.tanks().stream()
				.map(tank -> new PackageResource(id(), createFluidKey(tank.fluid()), tank.getAmount()))
				.toList();
		}

		@Override
		public void setPackageResources(ItemStack packageStack, List<PackageResource> resources) {
			if (!PackageItem.isPackage(packageStack)) {
				throw new IllegalArgumentException("Cannot replace invalid package contents");
			}
			if (FluidPackageItem.isFluidPackage(packageStack)
				&& (resources.size() != 1 || FluidPackageContentHelper.hasItemContents(packageStack))) {
				throw new IllegalArgumentException(
					"Fluid package must contain exactly one fluid and no ordinary items");
			}
			List<FluidTankContent> tanks = new ArrayList<>(resources.size());
			long totalAmount = 0;
			for (PackageResource resource : resources) {
				FluidStack fluid = getFluid(resource.key());
				if (!id().equals(resource.typeId()) || fluid.isEmpty()
					|| resource.amount() <= 0) {
					throw new IllegalArgumentException("invalid fluid package resource");
				}
				totalAmount += resource.amount();
				if (totalAmount > Config.getFluidPerPackage()) {
					throw new IllegalArgumentException("combined fluid amount exceeds package capacity");
				}
				int matchingTank = -1;
				for (int tank = 0; tank < tanks.size(); tank++) {
					if (FluidStack.isSameFluidSameComponents(tanks.get(tank).fluid(), fluid)) {
						matchingTank = tank;
						break;
					}
				}
				if (matchingTank >= 0) {
					tanks.set(matchingTank, new FluidTankContent(
						fluid.copyWithAmount(tanks.get(matchingTank).getAmount() + resource.amount())));
				} else {
					if (tanks.size() == PackageFluidContents.MAX_FLUIDS) {
						throw new IllegalArgumentException("too many fluids in package");
					}
					tanks.add(new FluidTankContent(fluid.copyWithAmount(resource.amount())));
				}
			}
			if (tanks.isEmpty()) {
				packageStack.remove(AllDataComponents.PACKAGE_FLUID_CONTENT);
			} else {
				packageStack.set(AllDataComponents.PACKAGE_FLUID_CONTENT,
					new PackageFluidContents(tanks));
			}
		}

		@Override
		public Set<DataComponentType<?>> packageComponents() {
			return Set.of(AllDataComponents.PACKAGE_FLUID_CONTENT);
		}

		@Override
		public ItemStack withPackageAmount(ItemStack packageStack, ItemStack key, int amount) {
			FluidPackageContentHelper.setCanonicalContents(packageStack, getFluid(key).copyWithAmount(amount));
			return packageStack;
		}

		@Override
		public Optional<PackageResource> readCanonicalPackage(ItemStack packageStack) {
			if (!FluidPackageItem.isFluidPackage(packageStack)) {
				return Optional.empty();
			}
			FluidStack fluid = FluidPackageContentHelper.getSingleContainedFluid(packageStack);
			if (fluid.isEmpty()) {
				return Optional.empty();
			}
			ItemStack key = createFluidKey(fluid);
			return Optional.of(new PackageResource(FluidPackageResourceType.FLUID, key, fluid.getAmount()));
		}

		@Override
		public int unpackAmount(PackageUnpackContext context, PackageResource resource, boolean simulate) {
			if (!resource.typeId().equals(FluidPackageResourceType.FLUID)) {
				return 0;
			}
			Level level = context.level();
			IFluidHandler handler = level.getCapability(
				Capabilities.FluidHandler.BLOCK,
				context.targetPos(),
				context.targetState(),
				context.targetBlockEntity(),
				context.side());
			if (handler == null) {
				return 0;
			}
			FluidStack fluid = getFluid(resource.key()).copyWithAmount(resource.amount());
			return handler.fill(fluid, simulate ? FluidAction.SIMULATE : FluidAction.EXECUTE);
		}

		@Override
		public PackageResourceDisplay display() {
			return DISPLAY;
		}

		@Override
		public boolean addToGoggleTooltip(
			List<Component> tooltip,
			boolean isPlayerSneaking,
			ItemStack packageStack,
			List<PackageResource> resources) {
			List<FluidStack> fluids = resources.stream()
				.map(resource -> getFluid(resource.key()).copyWithAmount(resource.amount()))
				.filter(fluid -> !fluid.isEmpty())
				.toList();
			return FluidPackageGoggleInfo.append(tooltip, fluids, Config.getFluidPerPackage());
		}

		@Override
		public boolean survivesWater(ItemStack packageStack, PackageInspection inspection) {
			return inspection.canonical();
		}

		@Override
		public void onDestroyed(PackageDestroyContext context, List<PackageResource> resources) {
			ServerLevel level = context.level();
			PackageEntity entity = context.entity();
			boolean selectedFluid = false;
			for (PackageResource resource : resources) {
				FluidStack fluid = getFluid(resource.key()).copyWithAmount(resource.amount());
				if (CompatMods.createEnchantmentIndustryLoaded()
					&& CreateEnchantmentIndustryCompat.tryDropExperienceFromFluid(level, entity.position(), fluid)) {
					continue;
				}
				if (!selectedFluid && tryPlaceFluid(level, entity.blockPosition(), fluid)) {
					selectedFluid = true;
				}
			}
		}

		private static boolean tryPlaceFluid(ServerLevel level, BlockPos pos, FluidStack fluid) {
			if (fluid.getAmount() < FluidAmountHelper.MB_PER_BUCKET) {
				return false;
			}
			if (level.dimensionType().ultraWarm() && fluid.getFluid().is(FluidTags.WATER)) {
				level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F,
					2.6F + (level.random.nextFloat() - level.random.nextFloat()) * 0.8F);
				for (int i = 0; i < 8; i++) {
					level.sendParticles(ParticleTypes.LARGE_SMOKE,
						pos.getX() + level.random.nextDouble(),
						pos.getY() + level.random.nextDouble(),
						pos.getZ() + level.random.nextDouble(),
						1, 0.0D, 0.0D, 0.0D, 0.0D);
				}
				return true;
			}
			BlockState fluidState = fluid.getFluid().defaultFluidState().createLegacyBlock();
			if (fluidState.isAir()) {
				return true;
			}
			BlockState existingState = level.getBlockState(pos);
			if (!existingState.canBeReplaced() || !fluidState.canSurvive(level, pos)) {
				return true;
			}
			level.setBlock(pos, fluidState, Block.UPDATE_ALL);
			return true;
		}
	}

	private static final class FluidResourceDisplay implements PackageResourceDisplay {
		private static final int MAX_FACTORY_PANEL_AMOUNT = 100 * FluidAmountHelper.MB_PER_BUCKET;
		private static final int MAX_FACTORY_PANEL_SETTING_AMOUNT = 1000 * FluidAmountHelper.MB_PER_BUCKET;
		private static final List<FactoryPanelUnit> FACTORY_PANEL_UNITS = List.of(
			new FactoryPanelUnit("mB", 10, 10),
			new FactoryPanelUnit(" B", 10 * FluidAmountHelper.MB_PER_BUCKET, 10));

		@Override
		public String baseUnit() {
			return "mB";
		}

		@Override
		public String format(ItemStack normalizedKey, int amount, Format format) {
			Objects.requireNonNull(format, "format");
			return switch (format) {
			case COMPACT -> FluidAmountHelper.format(amount);
			case PRECISE -> FluidAmountHelper.formatPrecise(amount);
			case DETAILED -> FluidAmountHelper.formatDetailed(amount);
			};
		}

		@Override
		public Component name(ItemStack normalizedKey) {
			return getFluid(normalizedKey).getHoverName().copy();
		}

		@Override
		public boolean showsAmountInTooltip(TooltipContext context) {
			return context == TooltipContext.STOCK_KEEPER_ORDER
				|| context == TooltipContext.STOCK_KEEPER_CRAFTABLE;
		}

		@Override
		public List<FactoryPanelUnit> factoryPanelUnits(ItemStack normalizedKey) {
			return FACTORY_PANEL_UNITS;
		}

		@Override
		public int factoryPanelMaxValue(ItemStack normalizedKey) {
			return 100;
		}

		@Override
		public int factoryPanelTargetMaximum(ItemStack key) {
			return FluidAmountHelper.MAX_FACTORY_GAUGE_TARGET_AMOUNT;
		}

		@Override
		public boolean hasExactTargetInput() {
			return true;
		}

		@Override
		public String factoryPanelValueLabel(ItemStack key, int row, int value, int exactAmount) {
			return format(key, exactAmount, Format.PRECISE);
		}

		@Override
		public String promisedTranslationKey() {
			return "fluidlogistics.gauge.promised_fluid";
		}

		@Override
		public ItemStack packagePreview(ItemStack packageStack) {
			return packageStack.transmuteCopy(AllItems.FLUID_PACKAGE.get());
		}

		@Override
		public int factoryPanelMilestoneInterval(ItemStack normalizedKey) {
			return 10;
		}

		@Override
		public FactoryPanelRestockPolicy factoryPanelRestockPolicy(ItemStack normalizedKey) {
			long configuredBatch = (long) Config.getFluidPerPackage() * 100L;
			int batchLimit = (int) Math.clamp(configuredBatch, 1L, MAX_FACTORY_PANEL_AMOUNT);
			return new FactoryPanelRestockPolicy(
				true, true, true, MAX_FACTORY_PANEL_SETTING_AMOUNT, batchLimit);
		}

		@Override
		public int adjust(ItemStack normalizedKey, Adjustment adjustment) {
			Objects.requireNonNull(adjustment, "adjustment");
			if (adjustment.interaction() == Interaction.STOCK_KEEPER_INVENTORY) {
				return FluidAmountHelper.adjustStockKeeperFluidInventoryAmount(
					adjustment.currentAmount(),
					adjustment.forward(),
					adjustment.shift(),
					adjustment.control(),
					adjustment.minAmount(),
					adjustment.maxAmount(),
					adjustment.steps());
			}
			if (adjustment.interaction() == Interaction.STOCK_KEEPER) {
				return FluidAmountHelper.adjustStockKeeperFluidRequestAmount(
					adjustment.currentAmount(),
					adjustment.forward(),
					adjustment.shift(),
					adjustment.control(),
					adjustment.minAmount(),
					adjustment.maxAmount(),
					adjustment.steps());
			}
			return FluidAmountHelper.adjustFluidRequestAmount(
				adjustment.currentAmount(),
				adjustment.forward(),
				adjustment.shift(),
				adjustment.control(),
				adjustment.minAmount(),
				adjustment.maxAmount(),
				adjustment.steps());
		}
	}
}

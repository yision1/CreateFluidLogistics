package com.yision.fluidlogistics.mixin.logistics;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.packager.repackager.PackageRepackageHelper;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts.CraftingEntry;
import com.yision.fluidlogistics.FluidLogistics;
import com.yision.fluidlogistics.api.packager.PackageResources;
import com.yision.fluidlogistics.content.logistics.packageResource.OrdinaryItemSummary;
import com.yision.fluidlogistics.content.logistics.packageResource.ResourceCraftingPackage;
import com.yision.fluidlogistics.content.logistics.packageResource.ResourceRepackagingPlan;

import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.items.ItemStackHandler;

@Mixin(PackageRepackageHelper.class)
public abstract class PackageRepackageHelperMixin {
	@Shadow
	protected Map<Integer, List<ItemStack>> collectedPackages;

	@Shadow
	public abstract List<BigItemStack> repack(int orderId, RandomSource random);

	@Unique
	private Map<Integer, List<BigItemStack>> fluidlogistics$preparedOrders;
	@Unique
	@Nullable
	private ResourceRepackagingPlan fluidlogistics$pendingPlan;
	@Unique
	private Set<Integer> fluidlogistics$rejectedOrders;
	@Unique
	private Cache<Integer, String> fluidlogistics$reportedFailures;
	@Unique
	private ResourceRepackagingPlan.Group fluidlogistics$group;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void fluidlogistics$init(CallbackInfo ci) {
		fluidlogistics$preparedOrders = new HashMap<>();
		fluidlogistics$rejectedOrders = new HashSet<>();
		fluidlogistics$reportedFailures = CacheBuilder.newBuilder()
			.maximumSize(256).expireAfterAccess(10, TimeUnit.MINUTES).build();
	}

	@Inject(method = "clear", at = @At("RETURN"))
	private void fluidlogistics$clear(CallbackInfo ci) {
		fluidlogistics$preparedOrders.clear();
		fluidlogistics$rejectedOrders.clear();
	}

	@Inject(method = "isFragmented", at = @At("HEAD"), cancellable = true)
	private void fluidlogistics$passThroughCompletedRecipe(ItemStack box, CallbackInfoReturnable<Boolean> cir) {
		var data = box.get(AllDataComponents.PACKAGE_ORDER_DATA);
		if (!PackageResources.isBootstrapped() || data == null || data.linkIndex() != 0 || !data.isFinalLink()
			|| data.fragmentIndex() != 0 || !data.isFinal()) {
			return;
		}
		PackageOrderWithCrafts context = data.orderContext();
		if (context != null && context.isEmpty() && context.orderedCrafts().size() == 1) {
			CraftingEntry craft = context.orderedCrafts().getFirst();
			if (craft.count() == 1 && ResourceCraftingPackage.usesResourceAmounts(craft.pattern())) {
				cir.setReturnValue(false);
			}
		}
	}

	@Inject(method = "addPackageFragment", at = @At("RETURN"), cancellable = true)
	private void fluidlogistics$prepareOrder(ItemStack box, CallbackInfoReturnable<Integer> cir) {
		int orderId = cir.getReturnValueI();
		if (orderId == -1) {
			return;
		}
		if (!PackageResources.isBootstrapped() || fluidlogistics$rejectedOrders.contains(orderId)) {
			cir.setReturnValue(-1);
			return;
		}
		try {
			ResourceRepackagingPlan plan = ResourceRepackagingPlan.prepare(orderId, collectedPackages.get(orderId));
			if (plan != null) {
				ResourceRepackagingPlan previous = fluidlogistics$pendingPlan;
				fluidlogistics$pendingPlan = plan;
				try {
					fluidlogistics$preparedOrders.put(orderId, repack(orderId, RandomSource.create()));
				} finally {
					fluidlogistics$pendingPlan = previous;
				}
			}
			fluidlogistics$reportedFailures.invalidate(orderId);
		} catch (RuntimeException exception) {
			fluidlogistics$rejectedOrders.add(orderId);
			String reason = exception.toString();
			if (!reason.equals(fluidlogistics$reportedFailures.getIfPresent(orderId))) {
				fluidlogistics$reportedFailures.put(orderId, reason);
				FluidLogistics.LOGGER.warn("Could not repackage order {} for address '{}': {}",
					orderId, PackageItem.getAddress(box), reason, exception);
			}
			cir.setReturnValue(-1);
		}
	}

	@WrapMethod(method = "repack")
	private List<BigItemStack> fluidlogistics$repack(int orderId, RandomSource random,
		Operation<List<BigItemStack>> original) {
		if (fluidlogistics$rejectedOrders.contains(orderId)) {
			throw new IllegalStateException("resource order could not be prepared: " + orderId);
		}
		List<BigItemStack> prepared = fluidlogistics$preparedOrders.get(orderId);
		if (prepared != null) {
			return prepared.stream().map(entry -> new BigItemStack(entry.stack.copy(), entry.count)).toList();
		}
		if (!PackageResources.isBootstrapped()) {
			return original.call(orderId, random);
		}
		List<ItemStack> packages = collectedPackages.get(orderId);
		ResourceRepackagingPlan plan = fluidlogistics$pendingPlan;
		if (plan != null && plan.orderId() == orderId) {
			fluidlogistics$pendingPlan = null;
		} else {
			plan = ResourceRepackagingPlan.prepare(orderId, packages);
			if (plan == null)
				return original.call(orderId, random);
		}
		ResourceRepackagingPlan.Group previousGroup = fluidlogistics$group;
		List<BigItemStack> recipes = new ArrayList<>();
		List<BigItemStack> remainder = new ArrayList<>();
		try {
			for (ResourceRepackagingPlan.Group group : plan.groups()) {
				fluidlogistics$group = group;
				collectedPackages.put(orderId, group.packages());
				group.collect(original.call(orderId, random), recipes, remainder);
			}
			return plan.finish(recipes, remainder);
		} finally {
			collectedPackages.put(orderId, packages);
			fluidlogistics$group = previousGroup;
		}
	}

	@WrapOperation(method = "repack", at = @At(value = "NEW",
		target = "com/simibubi/create/content/logistics/packager/InventorySummary"))
	private InventorySummary fluidlogistics$countOrdinarySlots(Operation<InventorySummary> original) {
		return new OrdinaryItemSummary();
	}

	@WrapMethod(method = "repackBasedOnRecipes")
	private List<BigItemStack> fluidlogistics$repackResourceRecipes(InventorySummary summary,
		PackageOrderWithCrafts order, String address, RandomSource random, Operation<List<BigItemStack>> original) {
		var group = fluidlogistics$group;
		List<BigItemStack> output;
		if (group == null || !group.hasResourceRecipes()) {
			output = original.call(summary, order, address, random);
		} else {
			output = new ArrayList<>();
			for (CraftingEntry craft : order.orderedCrafts()) {
				BigItemStack resourceRecipe = group.createResourceRecipe(craft, summary, random);
				if (resourceRecipe != null) {
					output.add(resourceRecipe);
				} else {
					var single = new PackageOrderWithCrafts(order.orderedStacks(), List.of(craft));
					output.addAll(original.call(summary, single, address, random));
				}
			}
		}
		if (group != null) {
			group.decorateRecipes(output);
		}
		return output;
	}

	@WrapOperation(method = "repack", at = @At(value = "INVOKE",
		target = "Lcom/simibubi/create/content/logistics/box/PackageItem;containing("
			+ "Lnet/neoforged/neoforge/items/ItemStackHandler;)Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack fluidlogistics$packResources(ItemStackHandler contents, Operation<ItemStack> original) {
		ItemStack box = original.call(contents);
		return fluidlogistics$group == null ? box : fluidlogistics$group.packRemainingResources(box);
	}

	@Inject(method = "repack", slice = @Slice(from = @At(value = "NEW",
		target = "net/neoforged/neoforge/items/ItemStackHandler", ordinal = 0)),
		at = @At(value = "INVOKE", target = "Ljava/util/List;iterator()Ljava/util/Iterator;", ordinal = 1))
	private void fluidlogistics$appendResources(int orderId, RandomSource random,
		CallbackInfoReturnable<List<BigItemStack>> cir,
		@Local(name = "exportingPackages") List<BigItemStack> output) {
		if (fluidlogistics$group != null) {
			fluidlogistics$group.appendRemaining(output);
		}
	}
}

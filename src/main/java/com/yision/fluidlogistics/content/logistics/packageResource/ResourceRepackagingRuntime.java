package com.yision.fluidlogistics.content.logistics.packageResource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts.CraftingEntry;
import com.yision.fluidlogistics.FluidLogistics;
import com.yision.fluidlogistics.api.packager.PackageResources;

import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

public final class ResourceRepackagingRuntime {
	private final Map<Integer, List<BigItemStack>> preparedOrders = new HashMap<>();
	private final Set<Integer> rejectedOrders = new HashSet<>();
	private final Cache<Integer, String> reportedFailures = CacheBuilder.newBuilder()
		.maximumSize(256).expireAfterAccess(10, TimeUnit.MINUTES).build();

	@Nullable
	private ResourceRepackagingPlan pendingPlan;
	@Nullable
	private ResourceRepackagingPlan.Group activeGroup;

	public void clear() {
		preparedOrders.clear();
		rejectedOrders.clear();
	}

	public static boolean isCompletedRecipe(ItemStack box) {
		var data = box.get(AllDataComponents.PACKAGE_ORDER_DATA);
		if (!PackageResources.isBootstrapped() || data == null || data.linkIndex() != 0 || !data.isFinalLink()
			|| data.fragmentIndex() != 0 || !data.isFinal()) {
			return false;
		}
		PackageOrderWithCrafts context = data.orderContext();
		if (context == null || !context.isEmpty() || context.orderedCrafts().size() != 1) {
			return false;
		}
		CraftingEntry craft = context.orderedCrafts().getFirst();
		return craft.count() == 1 && ResourceCraftingPackage.usesResourceAmounts(craft.pattern());
	}

	public boolean prepareOrder(int orderId, ItemStack box, Map<Integer, List<ItemStack>> collectedPackages,
		Supplier<List<BigItemStack>> repack) {
		if (!PackageResources.isBootstrapped() || rejectedOrders.contains(orderId)) {
			return false;
		}
		try {
			ResourceRepackagingPlan plan = ResourceRepackagingPlan.prepare(orderId, collectedPackages.get(orderId));
			if (plan != null) {
				ResourceRepackagingPlan previous = pendingPlan;
				pendingPlan = plan;
				try {
					preparedOrders.put(orderId, repack.get());
				} finally {
					pendingPlan = previous;
				}
			}
			reportedFailures.invalidate(orderId);
			return true;
		} catch (RuntimeException exception) {
			rejectedOrders.add(orderId);
			String reason = exception.toString();
			if (!reason.equals(reportedFailures.getIfPresent(orderId))) {
				reportedFailures.put(orderId, reason);
				FluidLogistics.LOGGER.warn("Could not repackage order {} for address '{}': {}",
					orderId, PackageItem.getAddress(box), reason, exception);
			}
			return false;
		}
	}

	public List<BigItemStack> repack(int orderId, Map<Integer, List<ItemStack>> collectedPackages,
		Supplier<List<BigItemStack>> original) {
		if (rejectedOrders.contains(orderId)) {
			throw new IllegalStateException("resource order could not be prepared: " + orderId);
		}
		List<BigItemStack> prepared = preparedOrders.get(orderId);
		if (prepared != null) {
			return prepared.stream().map(entry -> new BigItemStack(entry.stack.copy(), entry.count)).toList();
		}
		if (!PackageResources.isBootstrapped()) {
			return original.get();
		}
		List<ItemStack> packages = collectedPackages.get(orderId);
		ResourceRepackagingPlan plan = pendingPlan;
		if (plan != null && plan.orderId() == orderId) {
			pendingPlan = null;
		} else {
			plan = ResourceRepackagingPlan.prepare(orderId, packages);
			if (plan == null)
				return original.get();
		}
		ResourceRepackagingPlan.Group previousGroup = activeGroup;
		List<BigItemStack> recipes = new ArrayList<>();
		List<BigItemStack> remainder = new ArrayList<>();
		try {
			for (ResourceRepackagingPlan.Group group : plan.groups()) {
				activeGroup = group;
				collectedPackages.put(orderId, group.packages());
				group.collect(original.get(), recipes, remainder);
			}
			return plan.finish(recipes, remainder);
		} finally {
			collectedPackages.put(orderId, packages);
			activeGroup = previousGroup;
		}
	}

	public List<BigItemStack> repackRecipes(InventorySummary summary, PackageOrderWithCrafts order,
		RandomSource random, Function<PackageOrderWithCrafts, List<BigItemStack>> original) {
		var group = activeGroup;
		List<BigItemStack> output;
		if (group == null || !group.hasResourceRecipes()) {
			output = original.apply(order);
		} else {
			output = new ArrayList<>();
			for (CraftingEntry craft : order.orderedCrafts()) {
				BigItemStack resourceRecipe = group.createResourceRecipe(craft, summary, random);
				if (resourceRecipe != null) {
					output.add(resourceRecipe);
				} else {
					var single = new PackageOrderWithCrafts(order.orderedStacks(), List.of(craft));
					output.addAll(original.apply(single));
				}
			}
		}
		if (group != null) {
			group.decorateRecipes(output);
		}
		return output;
	}

	public ItemStack packRemainingResources(ItemStack box) {
		return activeGroup == null ? box : activeGroup.packRemainingResources(box);
	}

	public void appendRemaining(List<BigItemStack> output) {
		if (activeGroup != null) {
			activeGroup.appendRemaining(output);
		}
	}
}

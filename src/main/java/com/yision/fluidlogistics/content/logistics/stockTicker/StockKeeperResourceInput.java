package com.yision.fluidlogistics.content.logistics.stockTicker;

import java.util.List;
import java.util.OptionalInt;
import java.util.function.ToIntFunction;

import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.stockTicker.CraftableBigItemStack;
import com.simibubi.create.content.logistics.stockTicker.StockTickerBlockEntity;
import com.yision.fluidlogistics.api.packager.PackageResourceCrafting;
import com.yision.fluidlogistics.api.packager.PackageResourceCraftingData;
import com.yision.fluidlogistics.api.packager.PackageResourceDisplay;
import com.yision.fluidlogistics.api.packager.PackageResources;
import com.yision.fluidlogistics.content.logistics.stockTicker.StockKeeperOrderItems.Change;
import com.yision.fluidlogistics.foundation.gui.LogisticsFluidAmounts;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

public final class StockKeeperResourceInput {
	private StockKeeperResourceInput() {
	}

	public static void reserve(InventorySummary balance, ItemStack stack, int amount) {
		int remaining = balance.getCountOf(stack) - amount;
		balance.erase(stack);
		balance.add(stack, remaining);
	}

	public static int availableSets(List<BigItemStack> requirements, InventorySummary stock,
		List<BigItemStack> existingOrders, int limit) {
		return getCraftableSets(requirements,
			stack -> stock.getCountOf(stack) - StockKeeperOrderItems.count(existingOrders, stack), limit);
	}

	public static int getCraftableSets(List<BigItemStack> requirements,
		ToIntFunction<ItemStack> available, int limit) {
		if (requirements.isEmpty()) {
			return 0;
		}
		for (BigItemStack requirement : requirements) {
			if (requirement.count <= 0) {
				return 0;
			}
			limit = Math.min(limit, available.applyAsInt(requirement.stack) / requirement.count);
		}
		return Math.max(0, limit);
	}

	public static boolean isCustomResourceCraftable(CraftableBigItemStack cbis) {
		return PackageResourceCrafting.has(cbis)
			&& PackageResources.findType(cbis.stack).isPresent();
	}

	public static OptionalInt adjustAmount(BigItemStack entry, BigItemStack existingOrder, boolean orderClicked,
		boolean forward, int maxAvailable, int steps, boolean scrolling) {
		return LogisticsFluidAmounts.adjustAmount(entry.stack, new PackageResourceDisplay.Adjustment(
			existingOrder == null ? 0 : existingOrder.count,
			forward,
			Screen.hasShiftDown(),
			Screen.hasControlDown(),
			0,
			Math.max(0, maxAvailable),
			steps,
			orderClicked
				? PackageResourceDisplay.Interaction.STOCK_KEEPER_ORDER
				: PackageResourceDisplay.Interaction.STOCK_KEEPER_INVENTORY), scrolling);
	}

	public static int getResourceRecipeStepAmount(CraftableBigItemStack cbis, int steps) {
		boolean shift = Screen.hasShiftDown();
		boolean control = Screen.hasControlDown();
		int step = shift || control
			? PackageResources.adjustAmount(cbis.stack, new PackageResourceDisplay.Adjustment(
				0, true, shift, control, 0, BigItemStack.INF, 1,
				PackageResourceDisplay.Interaction.STOCK_KEEPER_INVENTORY)).orElse(1)
			: PackageResourceCrafting.get(cbis).map(PackageResourceCraftingData::outputCount).orElse(1);
		return (int) Math.min(Integer.MAX_VALUE, (long) step * steps);
	}

	public static Change changeRecipe(List<BigItemStack> itemsToOrder, StockTickerBlockEntity blockEntity,
		List<CraftableBigItemStack> recipes, int index, boolean decrease, int steps, boolean scrolling) {
		CraftableBigItemStack entry = recipes.get(index);
		if (!scrolling && decrease && entry.count == 0 && PackageResourceCrafting.has(entry)) {
			recipes.remove(index);
			return Change.REMOVED;
		}
		if (!isCustomResourceCraftable(entry)) {
			return Change.PASS;
		}
		if (steps <= 0) {
			return Change.UNCHANGED;
		}
		int delta = getResourceRecipeStepAmount(entry, steps);
		return requestRecipe(itemsToOrder, blockEntity, entry, decrease ? -delta : delta)
			? Change.UPDATED : Change.UNCHANGED;
	}

	public static boolean requestRecipe(List<BigItemStack> itemsToOrder, StockTickerBlockEntity blockEntity,
		CraftableBigItemStack cbis, int requestedDifference) {
		PackageResourceCraftingData data = PackageResourceCrafting.get(cbis).orElse(null);
		if (data == null) {
			return false;
		}
		int outputCount = data.outputCount();
		if (outputCount <= 0) {
			return false;
		}

		boolean takeOrdersAway = requestedDifference < 0;
		if (takeOrdersAway) {
			requestedDifference = Math.max(-cbis.count, requestedDifference);
		}
		if (requestedDifference == 0) {
			return false;
		}

		List<BigItemStack> requirements = data.requirements();
		int requestedSets = (int) Math.ceilDiv(Math.abs((long) requestedDifference), outputCount);
		int applicableSets;

		if (takeOrdersAway) {
			applicableSets = Math.min(requestedSets, cbis.count / outputCount);
		} else {
			InventorySummary availableItems = blockEntity.getLastClientsideStockSnapshotAsSummary();
			if (availableItems == null) {
				return false;
			}

			if (!StockKeeperOrderItems.canFit(itemsToOrder, requirements)) {
				return false;
			}

			InventorySummary required = new InventorySummary();
			required.addAllBigItemStacks(requirements);
			int maxSets = (Integer.MAX_VALUE - cbis.count) / outputCount;
			applicableSets = availableSets(required.getStacks(), availableItems, itemsToOrder,
				Math.min(requestedSets, maxSets));
		}

		if (applicableSets <= 0) {
			return false;
		}

		int amountDelta = applicableSets * outputCount;
		cbis.count += takeOrdersAway ? -amountDelta : amountDelta;

		for (BigItemStack requirement : requirements) {
			int delta = requirement.count * applicableSets;
			BigItemStack existingOrder = StockKeeperOrderItems.find(itemsToOrder, requirement.stack);

			if (takeOrdersAway) {
				if (existingOrder == null) {
					continue;
				}
				existingOrder.count -= delta;
				if (existingOrder.count <= 0) {
					itemsToOrder.remove(existingOrder);
				}
				continue;
			}

			if (existingOrder == null) {
				existingOrder = new BigItemStack(requirement.stack.copyWithCount(1), 0);
				itemsToOrder.add(existingOrder);
			}
			existingOrder.count += delta;
		}

		return true;
	}
}

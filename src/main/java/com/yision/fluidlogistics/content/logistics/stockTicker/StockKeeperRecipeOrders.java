package com.yision.fluidlogistics.content.logistics.stockTicker;

import java.util.List;
import java.util.function.BiFunction;

import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.stockTicker.CraftableBigItemStack;
import com.simibubi.create.content.logistics.stockTicker.StockTickerBlockEntity;
import com.yision.fluidlogistics.api.packager.PackageResourceCrafting;
import com.yision.fluidlogistics.api.packager.PackageResourceCraftingData;

import net.createmod.catnip.data.Pair;

public final class StockKeeperRecipeOrders {
	private StockKeeperRecipeOrders() {
	}

	public static boolean updateAmounts(List<BigItemStack> itemsToOrder, List<CraftableBigItemStack> recipesToOrder,
		StockTickerBlockEntity blockEntity,
		BiFunction<CraftableBigItemStack, InventorySummary, Pair<Integer, List<List<BigItemStack>>>> maxCraftable) {
		InventorySummary balance = null;
		boolean hasResourceOrder = false;
		for (CraftableBigItemStack entry : recipesToOrder) {
			if (entry.count <= 0) {
				continue;
			}
			PackageResourceCraftingData data = PackageResourceCrafting.get(entry).orElse(null);
			if (data == null) {
				continue;
			}
			if (balance == null) {
				balance = new InventorySummary();
				balance.addAllBigItemStacks(itemsToOrder);
			}
			InventorySummary required = new InventorySummary();
			required.addAllBigItemStacks(data.requirements());
			List<BigItemStack> requirements = required.getStacks();
			int sets = StockKeeperResourceInput.getCraftableSets(requirements, balance::getCountOf,
				entry.count / data.outputCount());
			entry.count = sets * data.outputCount();
			if (sets > 0) {
				hasResourceOrder = true;
				for (BigItemStack item : requirements) {
					StockKeeperResourceInput.reserve(balance, item.stack, item.count * sets);
				}
			}
		}
		if (!hasResourceOrder) {
			return false;
		}
		for (CraftableBigItemStack entry : recipesToOrder) {
			if (entry.count <= 0 || PackageResourceCrafting.has(entry)) {
				continue;
			}
			var choices = maxCraftable.apply(entry, balance);
			entry.count = Math.min(entry.count, choices.getFirst());
			int sets = entry.count / entry.getOutputCount(blockEntity.getLevel());
			for (List<BigItemStack> slot : choices.getSecond()) {
				int remaining = sets;
				for (BigItemStack choice : slot) {
					int used = Math.min(remaining, choice.count);
					StockKeeperResourceInput.reserve(balance, choice.stack, used);
					remaining -= used;
					if (remaining == 0) {
						break;
					}
				}
			}
		}
		return true;
	}
}

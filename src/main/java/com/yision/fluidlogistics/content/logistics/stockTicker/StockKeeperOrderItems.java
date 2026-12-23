package com.yision.fluidlogistics.content.logistics.stockTicker;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.content.logistics.BigItemStack;

import net.minecraft.world.item.ItemStack;

public final class StockKeeperOrderItems {
	private static final int MAX_ORDER_SLOTS = 9;

	private StockKeeperOrderItems() {
	}

	@Nullable
	public static BigItemStack find(List<BigItemStack> orders, ItemStack target) {
		for (BigItemStack order : orders) {
			if (ItemStack.isSameItemSameComponents(order.stack, target)) {
				return order;
			}
		}
		return null;
	}

	public static int count(List<BigItemStack> orders, ItemStack target) {
		int total = 0;
		for (BigItemStack order : orders) {
			if (ItemStack.isSameItemSameComponents(order.stack, target)) {
				total += order.count;
			}
		}
		return total;
	}

	public static boolean canFit(List<BigItemStack> orders, List<BigItemStack> requirements) {
		List<BigItemStack> additions = new ArrayList<>();
		for (BigItemStack requirement : requirements) {
			if (find(orders, requirement.stack) != null || find(additions, requirement.stack) != null) {
				continue;
			}
			additions.add(requirement);
			if (orders.size() + additions.size() > MAX_ORDER_SLOTS) {
				return false;
			}
		}
		return true;
	}

	public enum Change {
		PASS, UNCHANGED, ADDED, REMOVED, UPDATED
	}

	public static Change changeDirectOrder(List<BigItemStack> itemsToOrder, BigItemStack entry,
		boolean orderClicked, boolean forward, int maxAvailable, int steps, boolean scrolling) {
		BigItemStack existingOrder = orderClicked ? entry : find(itemsToOrder, entry.stack);
		var adjusted = StockKeeperResourceInput.adjustAmount(entry, existingOrder, orderClicked, forward,
			maxAvailable, steps, scrolling);
		if (adjusted.isEmpty()) {
			return Change.PASS;
		}
		int newAmount = adjusted.getAsInt();
		if (existingOrder == null) {
			if (!forward || itemsToOrder.size() >= MAX_ORDER_SLOTS || newAmount <= 0) {
				return Change.UNCHANGED;
			}
			itemsToOrder.add(new BigItemStack(entry.stack.copyWithCount(1), newAmount));
			return Change.ADDED;
		}
		if (newAmount <= 0) {
			return itemsToOrder.remove(existingOrder) ? Change.REMOVED : Change.UNCHANGED;
		}
		int previousAmount = existingOrder.count;
		existingOrder.count = newAmount;
		return newAmount != previousAmount ? Change.UPDATED : Change.UNCHANGED;
	}
}

package com.yision.fluidlogistics.content.logistics.packageResource;

import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.packagerLink.RequestPromise;
import com.yision.fluidlogistics.api.packager.PackageResources;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class ResourcePromiseQueue {
	private ResourcePromiseQueue() {
	}

	public static int getTotalPromisedAndRemoveExpired(Map<Item, List<RequestPromise>> promisesByItem,
		ItemStack key, int expiryTime, Runnable onChanged) {
		List<RequestPromise> list = promisesByItem.get(key.getItem());
		if (list == null) {
			return 0;
		}

		long promised = 0;
		boolean changed = false;
		for (Iterator<RequestPromise> iterator = list.iterator(); iterator.hasNext();) {
			RequestPromise promise = iterator.next();
			if (!PackageResources.sameResource(promise.promisedStack.stack, key)) {
				continue;
			}
			if (expiryTime != -1 && promise.ticksExisted >= expiryTime) {
				iterator.remove();
				changed = true;
			} else {
				promised += promise.promisedStack.count;
			}
		}
		finishUpdate(promisesByItem, key, list, changed, onChanged);
		return (int) Math.min(BigItemStack.INF, promised);
	}

	public static void itemEnteredSystem(Map<Item, List<RequestPromise>> promisesByItem,
		ItemStack key, int amount, Runnable onChanged) {
		if (amount <= 0) {
			return;
		}
		List<RequestPromise> list = promisesByItem.get(key.getItem());
		if (list == null) {
			return;
		}

		boolean changed = false;
		for (Iterator<RequestPromise> iterator = list.iterator(); iterator.hasNext();) {
			RequestPromise promise = iterator.next();
			if (!PackageResources.sameResource(promise.promisedStack.stack, key)) {
				continue;
			}
			int transferred = Math.min(amount, promise.promisedStack.count);
			amount -= transferred;
			promise.promisedStack.count -= transferred;
			changed |= transferred > 0;
			if (promise.promisedStack.count <= 0) {
				iterator.remove();
				changed = true;
			}
			if (amount <= 0) {
				break;
			}
		}
		finishUpdate(promisesByItem, key, list, changed, onChanged);
	}

	private static void finishUpdate(Map<Item, List<RequestPromise>> promisesByItem, ItemStack key,
		List<RequestPromise> list, boolean changed, Runnable onChanged) {
		if (list.isEmpty()) {
			promisesByItem.remove(key.getItem());
		}
		if (changed) {
			onChanged.run();
		}
	}
}

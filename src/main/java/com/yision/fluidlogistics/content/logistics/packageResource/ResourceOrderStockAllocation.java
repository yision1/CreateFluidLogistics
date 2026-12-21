package com.yision.fluidlogistics.content.logistics.packageResource;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

import com.yision.fluidlogistics.api.packager.PackageResourceType;

import net.minecraft.world.item.ItemStack;

final class ResourceOrderStockAllocation {
	private final IdentityHashMap<Object, Map<PackageResourceKey, Demand>> storageDemands = new IdentityHashMap<>();

	boolean add(Object storage, PackageResourceType type, ItemStack key, long amount, int available, boolean infinite) {
		if (amount <= 0)
			return false;
		Map<PackageResourceKey, Demand> demands = storageDemands.computeIfAbsent(storage, unused -> new HashMap<>());
		Demand demand = demands.computeIfAbsent(new PackageResourceKey(type, key), unused -> new Demand());
		if (Long.MAX_VALUE - demand.amount < amount)
			return false;
		demand.amount += amount;
		demand.available = Math.max(demand.available, available);
		demand.infinite |= infinite;
		return true;
	}

	boolean canFulfill() {
		for (Map<PackageResourceKey, Demand> demands : storageDemands.values())
			for (Demand demand : demands.values())
				if (!demand.infinite && demand.amount > demand.available)
					return false;
		return true;
	}

	private static final class Demand {
		private long amount;
		private int available;
		private boolean infinite;
	}
}

package com.yision.fluidlogistics.content.logistics.packageResource;

import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.google.common.collect.Multimap;
import com.simibubi.create.content.logistics.packager.IdentifiedInventory;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packager.PackagingRequest;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour.RequestType;
import com.simibubi.create.content.logistics.packagerLink.LogisticsManager;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.yision.fluidlogistics.api.packager.PackageResourceType;
import com.yision.fluidlogistics.api.packager.PackageResources;
import com.yision.fluidlogistics.api.packager.ResourcePackager;
import com.yision.fluidlogistics.api.packager.ResourcePackagers;

import net.minecraft.world.item.ItemStack;

public final class ResourceOrder {
	private static final int MAX_ATTEMPTS_PER_PACKAGER = 100;

	private final Multimap<PackagerBlockEntity, PackagingRequest> requests;
	private final long requested;

	private ResourceOrder(Multimap<PackagerBlockEntity, PackagingRequest> requests, long requested) {
		this.requests = requests;
		this.requested = requested;
	}

	@Nullable
	public static ResourceOrder prepare(UUID network, RequestType type, PackageOrderWithCrafts order,
		@Nullable IdentifiedInventory ignored, String address) {
		var requests = LogisticsManager.findPackagersForRequest(network, order, ignored, address);
		long requested = order.stacks().stream().filter(entry -> !entry.stack.isEmpty() && entry.count > 0)
			.mapToLong(entry -> entry.count).sum();
		if (requested == 0 || requests.values().stream().mapToLong(PackagingRequest::getCount).sum() != requested)
			return null;

		for (PackagerBlockEntity packager : requests.keySet())
			if (packager.isTooBusyFor(type))
				return null;
		return new ResourceOrder(requests, requested);
	}

	public static boolean canPackage(Multimap<PackagerBlockEntity, PackagingRequest> requests) {
		for (var entry : requests.asMap().entrySet()) {
			ResourcePackager packager = ResourcePackagers.ownerOf(entry.getKey()).orElse(null);
			if (packager != null && !canPackage(packager, entry.getValue()))
				return false;
		}
		return true;
	}

	public static boolean canPackageAll(Collection<ResourceOrder> orders) {
		ResourceOrderStockAllocation allocation = new ResourceOrderStockAllocation();
		IdentityHashMap<ResourcePackager, Boolean> packagersWithoutStorageIdentity = new IdentityHashMap<>();
		for (ResourceOrder order : orders) {
			for (var entry : order.requests.asMap().entrySet()) {
				ResourcePackager packager = ResourcePackagers.ownerOf(entry.getKey()).orElse(null);
				if (packager == null)
					continue;
				for (PackagingRequest request : entry.getValue()) {
					PackageResourceType type = PackageResources.findType(request.item()).orElse(null);
					if (type == null || !type.id().equals(packager.resourceTypeId()) || request.getCount() <= 0)
						return false;
					ItemStack key = type.normalizeKey(request.item().copy());
					Object storage = ResourcePackagerEngine.storageIdentity(packager);
					if (storage == null) {
						packagersWithoutStorageIdentity.put(packager, true);
						if (packagersWithoutStorageIdentity.size() > 1)
							return false;
					}
					int available = Math.max(0, packager.owner().getAvailableItems().getCountOf(key));
					if (!allocation.add(storage == null ? packager : storage, type, key, request.getCount(),
						available, packager.isInfiniteSource(key)))
						return false;
				}
			}
		}
		return allocation.canFulfill();
	}

	private static boolean canPackage(ResourcePackager packager, Collection<PackagingRequest> requests) {
		int remaining = MAX_ATTEMPTS_PER_PACKAGER;
		Map<PackageResourceKey, Long> allocated = new HashMap<>();
		for (PackagingRequest request : requests) {
			PackageResourceType type = PackageResources.findType(request.item()).orElse(null);
			if (type == null || !type.id().equals(packager.resourceTypeId()))
				return false;
			ItemStack key = type.normalizeKey(request.item().copy());
			int capacity = type.maxPerPackage(key.copy());
			int count = request.getCount();
			if (capacity <= 0 || count <= 0 || (long) capacity * remaining < count)
				return false;
			long total = allocated.merge(new PackageResourceKey(type, key), (long) count, Long::sum);
			if (total > count && total > packager.owner().getAvailableItems().getCountOf(key))
				return false;
			int first = Math.min(count, capacity);
			int simulated = packager.extract(key.copy(), first, true);
			if (simulated <= 0 || simulated > first || (long) simulated * remaining < count)
				return false;
			remaining -= 1 + (count - 1) / simulated;
		}
		return true;
	}

	public long execute() {
		LogisticsManager.performPackageRequests(requests);
		return requested - requests.values().stream().mapToLong(PackagingRequest::getCount).sum();
	}

	public boolean executeFully() {
		return execute() == requested;
	}
}

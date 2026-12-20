package com.yision.fluidlogistics.content.logistics.packageResource;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicLong;

import org.jetbrains.annotations.Nullable;

import com.google.common.collect.MapMaker;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packagerLink.LogisticsManager;
import com.simibubi.create.content.logistics.packagerLink.PackagerLinkBlock;
import com.simibubi.create.content.logistics.packagerLink.PackagerLinkBlockEntity;
import com.yision.fluidlogistics.api.packager.PackageResourceType;
import com.yision.fluidlogistics.api.packager.PackageResources;
import com.yision.fluidlogistics.api.packager.ResourcePackager;
import com.yision.fluidlogistics.content.logistics.packageResource.ResourcePackagerEngine.StockScan;
import com.yision.fluidlogistics.content.logistics.packageResource.ResourcePackagerEngine.StockScanner;

import net.createmod.catnip.data.Iterate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

final class ResourcePackagerStock {
	private static final AtomicLong SUMMARY_OBSERVATIONS = new AtomicLong();
	private static final Map<Object, Set<ResourcePackagerRuntime>> STORAGE_USERS = new MapMaker().weakKeys().makeMap();

	private ResourcePackagerStock() {
	}

	static void bindStorage(ResourcePackagerRuntime state, @Nullable ResourcePackagerInventoryIdentifier identity) {
		if (state.storageIdentity == identity)
			return;
		if (state.storageIdentity != null) {
			Set<ResourcePackagerRuntime> users = STORAGE_USERS.get(state.storageIdentity.storageIdentity());
			if (users != null)
				users.remove(state);
		}
		state.storageIdentity = identity;
		if (identity != null)
			STORAGE_USERS.computeIfAbsent(identity.storageIdentity(),
				key -> Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()))).add(state);
	}

	private static ResourcePackagerRuntime[] users(Object storage) {
		Set<ResourcePackagerRuntime> users = STORAGE_USERS.get(storage);
		return users == null ? new ResourcePackagerRuntime[0] : users.toArray(ResourcePackagerRuntime[]::new);
	}

	static InventorySummary currentResources(ResourcePackager packager, boolean supplyOnly) {
		ResourcePackagerRuntime state = ResourcePackagerEngine.state(packager);
		refreshAvailableResources(packager, state);
		synchronized (state) {
			return state.hasSummary(supplyOnly) ? state.summary.copy() : InventorySummary.EMPTY;
		}
	}

	static int currentCount(ResourcePackager packager, ItemStack key, boolean supplyOnly) {
		ResourcePackagerRuntime state = ResourcePackagerEngine.state(packager);
		refreshAvailableResources(packager, state);
		synchronized (state) {
			return state.hasSummary(supplyOnly) ? state.summary.getCountOf(key) : 0;
		}
	}

	static InventorySummary getLastKnownResources(
		ResourcePackager packager, @Nullable InventorySummary lastKnown) {
		ResourcePackagerRuntime state = ResourcePackagerEngine.state(packager);
		synchronized (state) {
			if (state.summary == null && lastKnown != null) {
				state.summary = lastKnown.copy();
				state.restoredSummaryPending = true;
				((ResourcePackagerRuntimeAccess) packager.owner()).fluidlogistics$setResourceSummary(state.summary);
			}
		}
		refreshAvailableResources(packager, state);
		synchronized (state) {
			return state.summary == null ? InventorySummary.EMPTY : state.summary.copy();
		}
	}

	static void restoreAvailableResources(
		ResourcePackager packager, @Nullable InventorySummary lastKnown) {
		ResourcePackagerRuntime state = ResourcePackagerEngine.state(packager);
		synchronized (state) {
			state.restore(lastKnown);
			((ResourcePackagerRuntimeAccess) packager.owner()).fluidlogistics$setResourceSummary(state.summary);
		}
	}

	@Nullable
	static InventorySummary cachedSummary(ResourcePackager packager) {
		ResourcePackagerRuntime state = ResourcePackagerEngine.state(packager);
		synchronized (state) {
			return state.summary == null ? null : state.summary.copy();
		}
	}

	@Nullable
	static ResourcePackagerInventoryIdentifier inventoryIdentity(ResourcePackager packager) {
		ResourcePackagerRuntime state = ResourcePackagerEngine.state(packager);
		refreshAvailableResources(packager, state);
		synchronized (state) {
			return state.stockState == ResourcePackagerRuntime.StockState.AVAILABLE ? state.storageIdentity : null;
		}
	}

	@Nullable
	static Object storageIdentity(ResourcePackager packager) {
		var identity = inventoryIdentity(packager);
		return identity == null ? null : identity.storageIdentity();
	}

	static void triggerStockCheck(ResourcePackager packager) {
		ResourcePackagerRuntime state = ResourcePackagerEngine.state(packager);
		synchronized (state) {
			state.dirty = true;
		}
		refreshAvailableResources(packager, state);
		invalidateNetworkSummaries(packager.owner());
	}

	@Nullable
	private static StockScan scanStock(ResourcePackager packager) {
		if (packager instanceof StockScanner scanner)
			return scanner.scanStock();
		ResourcePackager.Snapshot snapshot = Objects.requireNonNull(packager.scan(), "resource packager snapshot");
		return snapshot.storageIdentity() == null ? null
			: new StockScan(snapshot.storageIdentity(), snapshot.accessRange(), snapshot.resources(),
				snapshot.canSupply(), null);
	}

	private static void refreshAvailableResources(ResourcePackager packager, ResourcePackagerRuntime state) {
		PackagerBlockEntity owner = packager.owner();
		Level level = owner.getLevel();
		long scanTick = level == null ? 0 : level.getGameTime();
		synchronized (state) {
			if (level != null && !state.dirty) {
				if (state.lastScanTick == scanTick)
					return;
				if (state.scanRevision != null && packager.isScanRevisionCurrent(state.scanRevision)) {
					state.lastScanTick = scanTick;
					return;
				}
			}

			StockScan snapshot = scanStock(packager);
			if (snapshot == null) {
				state.markUnavailable(scanTick, false);
				return;
			}
			var storageIdentity = ResourcePackagerInventoryIdentifier.of(snapshot.storageIdentity(),
				snapshot.accessRange(), packager.resourceTypeId());
			InventorySummary current = snapshot.resources();
			validateSummary(packager, current);
			if (packager.requiresStorageSettling()
				&& state.storageIdentity != storageIdentity
				&& current.isEmpty()
				&& !state.storageSettled(storageIdentity, scanTick)) {
				state.markUnavailable(scanTick, true);
				return;
			}

			InventorySummary previous = state.storageIdentity == storageIdentity
				|| state.restoredSummaryPending
				? state.summary : null;
			long previousObservation = state.summaryObservation;
			boolean summaryChanged = previous == null || !ResourcePackagerPromiseHelper.sameSummary(previous, current);
			boolean supplyChanged = state.canSupply != snapshot.canSupply();
			boolean restoredSummaryPending = state.restoredSummaryPending;
			long currentObservation = SUMMARY_OBSERVATIONS.incrementAndGet();
			state.update(storageIdentity, current, snapshot.canSupply(), scanTick, currentObservation,
				packager instanceof StockScanner ? snapshot.revision() : packager.scanRevision());
			((ResourcePackagerRuntimeAccess) owner).fluidlogistics$setResourceSummary(current);
			if (level != null && !level.isClientSide && summaryChanged) {
				level.blockEntityChanged(owner.getBlockPos());
			}
			if (summaryChanged || supplyChanged || restoredSummaryPending) {
				ResourcePackagerPromiseHelper.notifyNewArrivals(packager, storageIdentity,
					previous, previousObservation, currentObservation, current, state.canSupply);
			}
		}
	}

	static void invalidateStorage(ResourcePackager packager) {
		ResourcePackagerRuntime source = ResourcePackagerEngine.state(packager);
		ResourcePackagerInventoryIdentifier identity;
		synchronized (source) {
			source.dirty = true;
			identity = source.storageIdentity;
		}
		invalidateNetworkSummaries(packager.owner());
		if (identity == null)
			return;
		Object storage = identity.storageIdentity();
		for (ResourcePackagerRuntime other : users(storage)) {
			if (other == source)
				continue;
			ResourcePackager peer = other.packager;
			if (peer.owner().isRemoved())
				continue;
			synchronized (other) {
				if (other.storageIdentity == null || !other.storageIdentity.matches(storage))
					continue;
				other.dirty = true;
			}
			invalidateNetworkSummaries(peer.owner());
		}
	}

	private static void invalidateNetworkSummaries(PackagerBlockEntity owner) {
		Level level = owner.getLevel();
		if (level == null) {
			return;
		}
		for (Direction direction : Iterate.directions) {
			BlockPos linkPos = owner.getBlockPos().relative(direction);
			if (!level.isLoaded(linkPos)) {
				continue;
			}
			BlockState linkState = level.getBlockState(linkPos);
			if (!AllBlocks.STOCK_LINK.has(linkState)
				|| PackagerLinkBlock.getConnectedDirection(linkState) != direction) {
				continue;
			}
			if (level.getBlockEntity(linkPos) instanceof PackagerLinkBlockEntity link) {
				LogisticsManager.ACCURATE_SUMMARIES.invalidate(link.behaviour.freqId);
				LogisticsManager.SUMMARIES.invalidate(link.behaviour.freqId);
			}
		}
	}

	private static void validateSummary(ResourcePackager packager, InventorySummary summary) {
		ResourceLocation expectedType = Objects.requireNonNull(
			packager.resourceTypeId(), "resource packager type id");
		for (var group : summary.getItemMap().values()) {
			for (BigItemStack entry : group) {
				PackageResourceType type = PackageResources.findType(entry.stack)
					.orElseThrow(() -> new IllegalStateException(
						"resource packager summary contains an unregistered key"));
				if (!expectedType.equals(type.id()) || entry.count < 0) {
					throw new IllegalStateException(
						"resource packager summary contains a key outside " + expectedType);
				}
			}
		}
	}
}

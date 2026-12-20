package com.yision.fluidlogistics.content.logistics.packageResource;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.yision.fluidlogistics.api.packager.ResourcePackager;

@ApiStatus.Internal
public final class ResourcePackagerRuntime {
	private static final int STORAGE_SETTLE_TICKS = 65;

	enum StockState {
		UNINITIALIZED, UNAVAILABLE, SETTLING, AVAILABLE
	}

	final ResourcePackager packager;
	@Nullable
	ResourcePackagerInventoryIdentifier storageIdentity;
	@Nullable
	InventorySummary summary;
	@Nullable
	Object scanRevision;
	StockState stockState = StockState.UNINITIALIZED;
	boolean canSupply;
	boolean dirty = true;
	boolean restoredSummaryPending;
	long lastScanTick;
	long summaryObservation;
	@Nullable
	private ResourcePackagerInventoryIdentifier pendingStorageIdentity;
	private long pendingStorageSince;

	public ResourcePackagerRuntime(ResourcePackager packager) {
		this.packager = packager;
	}

	public void checkBinding(ResourcePackager candidate) {
		if (packager != candidate && !packager.equals(candidate))
			throw new IllegalStateException("multiple resource packagers use the same owner at "
				+ candidate.owner().getBlockPos());
	}

	public synchronized void detach() {
		ResourcePackagerStock.bindStorage(this, null);
		pendingStorageIdentity = null;
		stockState = StockState.UNINITIALIZED;
		canSupply = false;
		dirty = true;
		restoredSummaryPending = summary != null;
		summaryObservation = 0;
		scanRevision = null;
	}

	void restore(@Nullable InventorySummary lastKnown) {
		summary = lastKnown == null ? null : lastKnown.copy();
		detach();
	}

	boolean hasSummary(boolean supplyOnly) {
		return stockState == StockState.AVAILABLE && summary != null && (!supplyOnly || canSupply);
	}

	boolean storageSettled(ResourcePackagerInventoryIdentifier identity, long tick) {
		if (pendingStorageIdentity != identity) {
			pendingStorageIdentity = identity;
			pendingStorageSince = tick;
			return false;
		}
		return tick - pendingStorageSince >= STORAGE_SETTLE_TICKS;
	}

	void markUnavailable(long tick, boolean settling) {
		if (!settling)
			pendingStorageIdentity = null;
		stockState = settling ? StockState.SETTLING : StockState.UNAVAILABLE;
		canSupply = false;
		lastScanTick = tick;
		dirty = false;
		scanRevision = null;
	}

	void update(ResourcePackagerInventoryIdentifier identity, InventorySummary current, boolean supply,
		long tick, long observation, @Nullable Object scanRevision) {
		pendingStorageIdentity = null;
		ResourcePackagerStock.bindStorage(this, identity);
		stockState = StockState.AVAILABLE;
		canSupply = supply;
		summary = current;
		restoredSummaryPending = false;
		lastScanTick = tick;
		dirty = false;
		summaryObservation = observation;
		this.scanRevision = scanRevision;
	}
}

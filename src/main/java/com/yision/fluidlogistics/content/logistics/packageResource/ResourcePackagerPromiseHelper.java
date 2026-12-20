package com.yision.fluidlogistics.content.logistics.packageResource;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.Create;
import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelBehaviour;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelBlock;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelBlockEntity;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.packagerLink.LogisticsManager;
import com.simibubi.create.content.logistics.packagerLink.PackagerLinkBlock;
import com.simibubi.create.content.logistics.packagerLink.PackagerLinkBlockEntity;
import com.simibubi.create.content.logistics.packagerLink.RequestPromiseQueue;
import com.yision.fluidlogistics.api.packager.ResourcePackager;

import net.createmod.catnip.data.Iterate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

@ApiStatus.Internal
final class ResourcePackagerPromiseHelper {
	private static final Cache<ResourcePackagerInventoryIdentifier, Cache<RequestPromiseQueue, ObservedSummary>>
		SUMMARIES_BY_STORAGE = CacheBuilder.newBuilder().weakKeys().build();

	private ResourcePackagerPromiseHelper() {
	}

	public static void notifyNewArrivals(
		ResourcePackager packager,
		ResourcePackagerInventoryIdentifier inventory,
		@Nullable InventorySummary before,
		long beforeObservation,
		long currentObservation,
		InventorySummary after, boolean canSupply) {
		Level level = packager.owner().getLevel();
		if (level == null || level.isClientSide) {
			return;
		}

		Set<PromiseTarget> promiseTargets = findPromiseTargets(level, packager.owner().getBlockPos());
		for (PromiseTarget target : promiseTargets) {
			if (!canSupply && target.networkId() != null)
				continue;
			RequestPromiseQueue queue = target.queue();
			InventorySummary queueBefore = updateAndGetPrevious(queue, inventory,
				before, beforeObservation, after, currentObservation);
			if (queueBefore == null) {
				continue;
			}
			boolean summariesInvalidated = false;
			for (BigItemStack entry : after.getStacks()) {
				int increase = entry.count - queueBefore.getCountOf(entry.stack);
				if (increase > 0) {
					if (!summariesInvalidated && target.networkId() != null) {
						invalidateNetworkSummaries(target.networkId());
						summariesInvalidated = true;
					}
					if (entry.count < BigItemStack.INF || !packager.isInfiniteSource(entry.stack))
						queue.itemEnteredSystem(entry.stack, increase);
				}
			}
		}
	}

	private static Set<PromiseTarget> findPromiseTargets(Level level, BlockPos packagerPos) {
		Set<PromiseTarget> promiseTargets = new HashSet<>();
		for (Direction direction : Iterate.directions) {
			BlockPos adjacentPos = packagerPos.relative(direction);
			if (!level.isLoaded(adjacentPos)) {
				continue;
			}

			BlockState adjacentState = level.getBlockState(adjacentPos);
			if (AllBlocks.FACTORY_GAUGE.has(adjacentState)
				&& FactoryPanelBlock.connectedDirection(adjacentState) == direction
				&& level.getBlockEntity(adjacentPos) instanceof FactoryPanelBlockEntity panel
				&& panel.restocker) {
				for (FactoryPanelBehaviour behaviour : panel.panels.values()) {
					if (behaviour.isActive()) {
						promiseTargets.add(new PromiseTarget(behaviour.restockerPromises, null));
					}
				}
			}

			if (AllBlocks.STOCK_LINK.has(adjacentState)
				&& PackagerLinkBlock.getConnectedDirection(adjacentState) == direction
				&& level.getBlockEntity(adjacentPos) instanceof PackagerLinkBlockEntity link) {
				UUID frequencyId = link.behaviour.freqId;
				RequestPromiseQueue queue = Create.LOGISTICS.getQueuedPromises(frequencyId);
				if (queue != null) {
					promiseTargets.add(new PromiseTarget(queue, frequencyId));
				}
			}
		}
		return promiseTargets;
	}

	private static void invalidateNetworkSummaries(UUID networkId) {
		LogisticsManager.SUMMARIES.invalidate(networkId);
		LogisticsManager.ACCURATE_SUMMARIES.invalidate(networkId);
	}

	@Nullable
	private static synchronized InventorySummary updateAndGetPrevious(
		RequestPromiseQueue queue,
		ResourcePackagerInventoryIdentifier inventory,
		@Nullable InventorySummary fallback,
		long fallbackObservation,
		InventorySummary current,
		long currentObservation) {
		Cache<RequestPromiseQueue, ObservedSummary> summariesByQueue = SUMMARIES_BY_STORAGE.getIfPresent(inventory);
		if (summariesByQueue == null) {
			summariesByQueue = CacheBuilder.newBuilder().weakKeys().build();
			SUMMARIES_BY_STORAGE.put(inventory, summariesByQueue);
		}
		ObservedSummary previous = summariesByQueue.getIfPresent(queue);
		if (previous != null && previous.observation() >= currentObservation) {
			return current;
		}
		if (fallback == null && previous != null) {
			return null;
		}
		summariesByQueue.put(queue, new ObservedSummary(current, currentObservation));
		if (fallback == null
			|| previous == null
			|| fallbackObservation >= previous.observation()
			|| (fallbackObservation == 0 && sameSummary(fallback, current))) {
			return fallback;
		}
		return previous.summary();
	}

	static boolean sameSummary(InventorySummary first, InventorySummary second) {
		if (first == second)
			return true;
		int entries = 0;
		for (var group : first.getItemMap().values()) {
			entries += group.size();
			for (BigItemStack entry : group) {
				if (entry.count != second.getCountOf(entry.stack))
					return false;
			}
		}
		for (var group : second.getItemMap().values())
			entries -= group.size();
		return entries == 0;
	}

	private record ObservedSummary(InventorySummary summary, long observation) {
	}

	private record PromiseTarget(RequestPromiseQueue queue, @Nullable UUID networkId) {
	}
}

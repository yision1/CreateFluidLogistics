package com.yision.fluidlogistics.api.packager;

import java.util.Objects;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public interface ResourcePackager {
	record Snapshot(@Nullable Object storageIdentity, @Nullable Object accessRange, InventorySummary resources,
		boolean canSupply) {
		public Snapshot(@Nullable Object storageIdentity, @Nullable Object accessRange, InventorySummary resources) {
			this(storageIdentity, accessRange, resources, true);
		}

		public Snapshot(@Nullable Object storageIdentity, InventorySummary resources) {
			this(storageIdentity, null, resources);
		}

		public Snapshot {
			resources = Objects.requireNonNull(resources, "resources").copy();
		}

		@Override
		public InventorySummary resources() {
			return resources.copy();
		}

		public static Snapshot empty(@Nullable Object storageIdentity) {
			return new Snapshot(storageIdentity, InventorySummary.EMPTY);
		}
	}

	PackagerBlockEntity owner();

	ResourceLocation resourceTypeId();

	Snapshot scan();

	@Nullable
	default Object scanRevision() {
		return null;
	}

	default boolean isScanRevisionCurrent(Object revision) {
		return false;
	}

	default boolean hasTarget() {
		return true;
	}

	default boolean requiresStorageSettling() {
		return true;
	}

	default boolean isInfiniteSource(ItemStack normalizedKey) {
		return false;
	}

	int extract(ItemStack normalizedKey, int maxAmount, boolean simulate);

	int insert(ItemStack normalizedKey, int maxAmount, boolean simulate);
}

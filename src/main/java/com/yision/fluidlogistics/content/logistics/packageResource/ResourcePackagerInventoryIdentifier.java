package com.yision.fluidlogistics.content.logistics.packageResource;

import java.util.Objects;

import org.jetbrains.annotations.Nullable;

import com.google.common.collect.Interner;
import com.google.common.collect.Interners;
import com.simibubi.create.api.packager.InventoryIdentifier;

import net.createmod.catnip.math.BlockFace;
import net.minecraft.resources.ResourceLocation;

public final class ResourcePackagerInventoryIdentifier implements InventoryIdentifier {
	private static final Interner<ResourcePackagerInventoryIdentifier> IDENTIFIERS = Interners.newWeakInterner();
	private final Object storageIdentity;
	@Nullable
	private final Object accessRange;
	@Nullable
	private final ResourceLocation resourceType;

	public ResourcePackagerInventoryIdentifier(Object storageIdentity) {
		this(storageIdentity, null, null);
	}

	private ResourcePackagerInventoryIdentifier(Object storageIdentity, @Nullable Object accessRange,
		@Nullable ResourceLocation resourceType) {
		this.storageIdentity = Objects.requireNonNull(storageIdentity, "storageIdentity");
		this.accessRange = accessRange;
		this.resourceType = resourceType;
	}

	public static ResourcePackagerInventoryIdentifier of(Object storageIdentity,
		@Nullable Object accessRange, ResourceLocation resourceType) {
		return IDENTIFIERS.intern(new ResourcePackagerInventoryIdentifier(storageIdentity, accessRange, resourceType));
	}

	Object storageIdentity() {
		return storageIdentity;
	}

	@Override
	public boolean contains(BlockFace face) {
		return false;
	}

	public boolean matches(Object storageIdentity) {
		return this.storageIdentity == storageIdentity;
	}

	@Override
	public boolean equals(Object obj) {
		return obj == this
			|| obj instanceof ResourcePackagerInventoryIdentifier other
				&& storageIdentity == other.storageIdentity
				&& accessRange == other.accessRange
				&& Objects.equals(resourceType, other.resourceType);
	}

	@Override
	public int hashCode() {
		int rangeHash = 31 * System.identityHashCode(storageIdentity) + System.identityHashCode(accessRange);
		return 31 * rangeHash + Objects.hashCode(resourceType);
	}
}

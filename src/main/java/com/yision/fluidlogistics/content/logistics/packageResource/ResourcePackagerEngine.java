package com.yision.fluidlogistics.content.logistics.packageResource;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packager.PackagingRequest;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour;
import com.simibubi.create.content.logistics.packagerLink.PackagerLinkBlock;
import com.simibubi.create.content.logistics.packagerLink.PackagerLinkBlockEntity;
import com.yision.fluidlogistics.api.packager.PackageInspection;
import com.yision.fluidlogistics.api.packager.PackageResourceType;
import com.yision.fluidlogistics.api.packager.PackageResources;
import com.yision.fluidlogistics.api.packager.ResourcePackager;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

@ApiStatus.Internal
public final class ResourcePackagerEngine {
	private ResourcePackagerEngine() {
		throw new AssertionError("This class should not be instantiated");
	}

	public interface StockScanner extends ResourcePackager {
		@Nullable
		StockScan scanStock();

		@Override
		default Snapshot scan() {
			StockScan scan = scanStock();
			return scan == null ? Snapshot.empty(null)
				: new Snapshot(scan.storageIdentity(), scan.accessRange(), scan.resources(), scan.canSupply());
		}
	}

	public record StockScan(Object storageIdentity, @Nullable Object accessRange, InventorySummary resources,
		boolean canSupply, @Nullable Object revision) {
	}

	public static Optional<ResourcePackager> of(@Nullable BlockEntity blockEntity) {
		if (blockEntity instanceof ResourcePackager resourcePackager) {
			return Optional.of(remember(resourcePackager));
		}
		return Optional.empty();
	}

	public static Optional<ResourcePackager> ownerOf(@Nullable PackagerBlockEntity owner) {
		if (owner == null) {
			return Optional.empty();
		}
		if (owner instanceof ResourcePackager direct) {
			return Optional.of(remember(direct));
		}
		ResourcePackagerRuntime runtime = ((ResourcePackagerRuntimeAccess) owner).fluidlogistics$getResourceRuntime();
		return runtime != null && runtime.packager.owner() == owner ? Optional.of(runtime.packager) : Optional.empty();
	}

	public static Optional<ResourcePackager> fromLink(LogisticallyLinkedBehaviour link) {
		Objects.requireNonNull(link, "link");
		if (link.redstonePower == 15 || !(link.blockEntity instanceof PackagerLinkBlockEntity linkBlockEntity)) {
			return Optional.empty();
		}
		Level level = linkBlockEntity.getLevel();
		if (level == null) {
			return Optional.empty();
		}
		BlockPos source = linkBlockEntity.getBlockPos().relative(
			PackagerLinkBlock.getConnectedDirection(linkBlockEntity.getBlockState()).getOpposite());
		if (!level.isLoaded(source)) {
			return Optional.empty();
		}
		return of(level.getBlockEntity(source));
	}

	public static Optional<ResourcePackager> fromLink(
		LogisticallyLinkedBehaviour link,
		PackageResourceType type,
		ItemStack normalizedKey) {
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(normalizedKey, "normalizedKey");
		return fromLink(link).filter(packager -> supports(packager, type, normalizedKey));
	}

	public static boolean supports(
		ResourcePackager packager, PackageResourceType type, ItemStack normalizedKey) {
		Objects.requireNonNull(packager, "packager");
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(normalizedKey, "normalizedKey");
		return packager.resourceTypeId().equals(type.id()) && type.isValidCarrier(normalizedKey);
	}

	public static InventorySummary getAvailableResources(ResourcePackager packager) {
		return currentResources(packager, true);
	}

	public static InventorySummary currentResources(ResourcePackager packager, boolean supplyOnly) {
		return ResourcePackagerStock.currentResources(packager, supplyOnly);
	}

	public static int currentCount(ResourcePackager packager, ItemStack key, boolean supplyOnly) {
		return ResourcePackagerStock.currentCount(packager, key, supplyOnly);
	}

	public static InventorySummary getLastKnownResources(ResourcePackager packager) {
		return getLastKnownResources(packager, null);
	}

	public static InventorySummary getLastKnownResources(
		ResourcePackager packager, @Nullable InventorySummary lastKnown) {
		return ResourcePackagerStock.getLastKnownResources(packager, lastKnown);
	}

	public static void restoreAvailableResources(
		ResourcePackager packager, @Nullable InventorySummary lastKnown) {
		ResourcePackagerStock.restoreAvailableResources(packager, lastKnown);
	}

	@Nullable
	public static InventorySummary cachedSummary(ResourcePackager packager) {
		return ResourcePackagerStock.cachedSummary(packager);
	}

	@Nullable
	public static Object storageIdentity(ResourcePackager packager) {
		return ResourcePackagerStock.storageIdentity(packager);
	}

	@Nullable
	public static ResourcePackagerInventoryIdentifier inventoryIdentifier(ResourcePackager packager) {
		return ResourcePackagerStock.inventoryIdentity(packager);
	}

	public static void triggerStockCheck(ResourcePackager packager) {
		ResourcePackagerStock.triggerStockCheck(packager);
	}

	public static void attemptToSend(
		ResourcePackager packager, @Nullable List<PackagingRequest> queuedRequests) {
		ResourcePackagerTransfer.attemptToSend(packager, queuedRequests);
	}

	public static boolean unpack(ResourcePackager packager, ItemStack packageStack, boolean simulate) {
		return PackageResources.isBootstrapped() && ResourcePackagerTransfer.unpack(packager, packageStack,
			simulate, PackageResources.inspectPackage(packageStack), false);
	}

	public static boolean unpackFromCreate(ResourcePackager packager, ItemStack packageStack, boolean simulate,
		PackageInspection inspection) {
		return ResourcePackagerTransfer.unpack(packager, packageStack, simulate, inspection, true);
	}

	private static ResourcePackager remember(ResourcePackager packager) {
		state(packager);
		return packager;
	}

	static ResourcePackagerRuntime state(ResourcePackager packager) {
		PackagerBlockEntity owner = Objects.requireNonNull(packager.owner(), "resource packager owner");
		Objects.requireNonNull(packager.resourceTypeId(), "resource packager type id");
		return ((ResourcePackagerRuntimeAccess) owner).fluidlogistics$bindResourceRuntime(packager);
	}
}

package com.yision.fluidlogistics.content.logistics.packageResource;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.compat.computercraft.events.PackageEvent;
import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packager.PackagingRequest;
import com.simibubi.create.foundation.advancement.AdvancementBehaviour;
import com.simibubi.create.foundation.advancement.AllAdvancements;
import com.yision.fluidlogistics.api.packager.PackageInspection;
import com.yision.fluidlogistics.api.packager.PackageResource;
import com.yision.fluidlogistics.api.packager.PackageResourceType;
import com.yision.fluidlogistics.api.packager.PackageResources;
import com.yision.fluidlogistics.api.packager.ResourcePackager;

import net.minecraft.world.item.ItemStack;

final class ResourcePackagerTransfer {
	private ResourcePackagerTransfer() {
	}

	static void attemptToSend(
		ResourcePackager packager, @Nullable List<PackagingRequest> queuedRequests) {
		if (queuedRequests == null) {
			attemptManualPackage(packager);
			return;
		}
		attemptQueuedPackage(packager, queuedRequests);
	}

	static boolean unpack(ResourcePackager packager, ItemStack packageStack, boolean simulate,
		PackageInspection inspection, boolean returnMissingTargetPackage) {
		PackagerBlockEntity owner = packager.owner();
		if (owner.animationTicks > 0 || packageStack.getCount() != 1) {
			return false;
		}
		if (inspection.hasOrdinaryItems() || inspection.resources().size() != 1) {
			return false;
		}
		PackageResource resource = inspection.resources().getFirst();
		if (!packager.resourceTypeId().equals(resource.typeId())) {
			return false;
		}
		boolean hasTarget = packager.hasTarget();
		if (!hasTarget && (simulate || !returnMissingTargetPackage)) {
			return false;
		}
		ItemStack key = resource.key();
		int amount = resource.amount();
		if (simulate) {
			return checkedTransfer(packager.insert(key.copy(), amount, true), amount, "insert simulation") == amount;
		}
		if (hasTarget)
			ResourcePackagerStock.inventoryIdentity(packager);
		int inserted = hasTarget ? packager.insert(key.copy(), amount, false) : 0;
		ResourcePackagerStock.invalidateStorage(packager);
		inserted = checkedTransfer(inserted, amount, "insert execution");
		if (inserted < amount) {
			ItemStack remainder = inserted == 0 ? packageStack.copyWithCount(1)
				: PackageResources.withPackageAmount(packageStack, key, amount - inserted);
			owner.queuedExitingPackages.add(new BigItemStack(remainder, 1));
		}
		owner.previouslyUnwrapped = packageStack.copyWithCount(1);
		if (owner.computerBehaviour != null) {
			owner.computerBehaviour.prepareComputerEvent(
				new PackageEvent(owner.previouslyUnwrapped, "package_received"));
		}
		owner.animationInward = true;
		owner.animationTicks = PackagerBlockEntity.CYCLE;
		owner.notifyUpdate();
		return true;
	}

	private static void attemptManualPackage(ResourcePackager packager) {
		PackagerBlockEntity owner = packager.owner();
		if (!owner.heldBox.isEmpty() || owner.animationTicks != 0 || owner.buttonCooldown > 0) {
			return;
		}
		for (BigItemStack entry : ResourcePackagerStock.currentResources(packager, true).getStacks()) {
			PackageResourceType type = matchingType(packager, entry.stack);
			if (type == null || entry.count <= 0) {
				continue;
			}
			int requested = Math.min(entry.count, type.maxPerPackage(entry.stack.copy()));
			ItemStack packageStack = extractPackage(packager, entry.stack, requested).stack();
			if (packageStack.isEmpty()) {
				continue;
			}
			if (!owner.signBasedAddress.isBlank()) {
				PackageItem.addAddress(packageStack, owner.signBasedAddress);
			}
			output(owner, packager, packageStack);
			return;
		}
	}

	private static void attemptQueuedPackage(
		ResourcePackager packager, List<PackagingRequest> queuedRequests) {
		if (queuedRequests.isEmpty()) {
			return;
		}
		PackagingRequest request = queuedRequests.getFirst();
		PackageResourceType type = matchingType(packager, request.item());
		if (type == null || request.getCount() <= 0) {
			ResourcePackagingRequestHelper.advanceToNextRequest(queuedRequests);
			return;
		}
		ItemStack key = type.normalizeKey(request.item().copy());
		int requested = Math.min(request.getCount(), type.maxPerPackage(key.copy()));
		ExtractedPackage extractedPackage = extractPackage(packager, key, requested);
		ItemStack packageStack = extractedPackage.stack();
		if (packageStack.isEmpty()) {
			ResourcePackagingRequestHelper.advanceToNextRequest(queuedRequests);
			return;
		}
		ResourcePackagingRequestHelper.consumeFirst(queuedRequests, extractedPackage.amount()).applyTo(packageStack);
		output(packager.owner(), packager, packageStack);
	}

	private static ExtractedPackage extractPackage(
		ResourcePackager packager,
		ItemStack normalizedKey,
		int requested) {
		if (requested <= 0) {
			return ExtractedPackage.EMPTY;
		}
		int simulated = checkedTransfer(
			packager.extract(normalizedKey.copy(), requested, true), requested, "extract simulation");
		if (simulated <= 0) {
			return ExtractedPackage.EMPTY;
		}
		ItemStack prepared = PackageResources.createPackage(normalizedKey.copy(), simulated);
		int extracted = packager.extract(normalizedKey.copy(), simulated, false);
		ResourcePackagerStock.invalidateStorage(packager);
		extracted = checkedTransfer(extracted, simulated, "extract execution");
		if (extracted <= 0) {
			return ExtractedPackage.EMPTY;
		}
		ItemStack packageStack = extracted == simulated
			? prepared
			: PackageResources.createPackage(normalizedKey.copy(), extracted);
		return new ExtractedPackage(packageStack, extracted);
	}

	private record ExtractedPackage(ItemStack stack, int amount) {
		private static final ExtractedPackage EMPTY = new ExtractedPackage(ItemStack.EMPTY, 0);
	}

	private static void output(
		PackagerBlockEntity owner, ResourcePackager packager, ItemStack packageStack) {
		if (owner.computerBehaviour != null) {
			owner.computerBehaviour.prepareComputerEvent(new PackageEvent(packageStack, "package_created"));
		}
		if (owner.getLevel() != null) {
			AdvancementBehaviour.tryAward(
				owner.getLevel(), owner.getBlockPos(), AllAdvancements.PACKAGER);
		}
		if (!owner.heldBox.isEmpty() || owner.animationTicks != 0) {
			owner.queuedExitingPackages.add(new BigItemStack(packageStack, 1));
			return;
		}
		owner.heldBox = packageStack;
		owner.animationInward = false;
		owner.animationTicks = PackagerBlockEntity.CYCLE;
		ResourcePackagerStock.triggerStockCheck(packager);
		owner.notifyUpdate();
	}

	@Nullable
	private static PackageResourceType matchingType(ResourcePackager packager, ItemStack stack) {
		if (!PackageResources.isBootstrapped() || stack == null || stack.isEmpty()) {
			return null;
		}
		PackageResourceType type = PackageResources.findType(stack).orElse(null);
		if (type == null || !packager.resourceTypeId().equals(type.id())) {
			return null;
		}
		return type;
	}

	private static int checkedTransfer(int transferred, int requested, String operation) {
		if (transferred < 0 || transferred > requested) {
			throw new IllegalStateException(operation + " returned " + transferred
				+ " for requested amount " + requested);
		}
		return transferred;
	}
}

package com.yision.fluidlogistics.mixin.logistics;

import java.util.List;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.packager.IdentifiedInventory;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.packager.PackagerBlock;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packager.PackagingRequest;
import com.simibubi.create.content.logistics.packager.repackager.RepackagerBlockEntity;
import com.yision.fluidlogistics.api.handpointer.PackagerAddresses;
import com.yision.fluidlogistics.api.packager.PackageResources;
import com.yision.fluidlogistics.api.packager.ResourcePackager;
import com.yision.fluidlogistics.api.packager.ResourcePackagers;
import com.yision.fluidlogistics.content.logistics.fluidPackager.PackagerGoggleInfo;
import com.yision.fluidlogistics.content.logistics.packageResource.ResourcePackagerEngine;
import com.yision.fluidlogistics.content.logistics.packageResource.ResourcePackagerInventoryIdentifier;
import com.yision.fluidlogistics.content.logistics.packageResource.ResourcePackagerRuntime;
import com.yision.fluidlogistics.content.logistics.packageResource.ResourcePackagerRuntimeAccess;
import com.yision.fluidlogistics.util.IPackagerOverrideData;

import net.createmod.catnip.codecs.CatnipCodecUtils;
import net.createmod.catnip.data.Iterate;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(PackagerBlockEntity.class)
public abstract class PackagerBlockEntityMixin
	implements ResourcePackagerRuntimeAccess, IPackagerOverrideData, IHaveGoggleInformation {
	@Unique
	private static final String fluidlogistics$MANUAL_OVERRIDE_LOCKED = "FluidLogisticsManualOverrideLocked";
	@Unique
	private static final String fluidlogistics$CLIPBOARD_ADDRESS = "FluidLogisticsClipboardAddress";
	@Unique
	private static final String fluidlogistics$QUEUED_PACKAGE_COUNT = "FluidLogisticsQueuedPackageCount";
	@Unique
	private static final String fluidlogistics$LAST_SUMMARY = "LastSummary";

	@Shadow
	private InventorySummary availableItems;

	@Unique
	private boolean fluidlogistics$manualOverrideLocked;
	@Unique
	private String fluidlogistics$clipboardAddress = "";
	@Unique
	private int fluidlogistics$queuedPackageCount;

	@Unique
	private ResourcePackagerRuntime fluidlogistics$resourceRuntime;

	@Override
	@Nullable
	public ResourcePackagerRuntime fluidlogistics$getResourceRuntime() {
		return fluidlogistics$resourceRuntime;
	}

	@Override
	public ResourcePackagerRuntime fluidlogistics$bindResourceRuntime(ResourcePackager packager) {
		if (fluidlogistics$resourceRuntime == null)
			fluidlogistics$resourceRuntime = new ResourcePackagerRuntime(packager);
		else
			fluidlogistics$resourceRuntime.checkBinding(packager);
		return fluidlogistics$resourceRuntime;
	}

	@Override
	public void fluidlogistics$setResourceSummary(@Nullable InventorySummary summary) {
		availableItems = summary;
	}

	@Unique
	@Nullable
	private ResourcePackager fluidlogistics$resourcePackager() {
		return ResourcePackagers.ownerOf((PackagerBlockEntity) (Object) this).orElse(null);
	}

	@Inject(method = "invalidate", at = @At("HEAD"))
	private void fluidlogistics$detachStorage(CallbackInfo ci) {
		if (fluidlogistics$resourceRuntime != null)
			fluidlogistics$resourceRuntime.detach();
	}

	@Inject(method = "unwrapBox", at = @At("HEAD"), cancellable = true)
	private void fluidlogistics$unpackResourcePackage(ItemStack box, boolean simulate,
		CallbackInfoReturnable<Boolean> cir) {
		if (!PackageResources.isBootstrapped())
			return;
		var inspection = PackageResources.inspectPackage(box);
		if (!inspection.hasResources())
			return;
		ResourcePackager packager = fluidlogistics$resourcePackager();
		cir.setReturnValue(packager != null
			&& ResourcePackagerEngine.unpackFromCreate(packager, box, simulate, inspection));
	}

	@Inject(method = "getAvailableItems()Lcom/simibubi/create/content/logistics/packager/InventorySummary;",
		at = @At("HEAD"), cancellable = true)
	private void fluidlogistics$getAvailableResources(CallbackInfoReturnable<InventorySummary> cir) {
		ResourcePackager packager = fluidlogistics$resourcePackager();
		if (packager == null) {
			return;
		}
		cir.setReturnValue(ResourcePackagerEngine.getAvailableResources(packager));
	}

	@Inject(method = "isTargetingSameInventory", at = @At("HEAD"), cancellable = true)
	private void fluidlogistics$isTargetingSameResourceInventory(
		@Nullable IdentifiedInventory inventory, CallbackInfoReturnable<Boolean> cir) {
		if (inventory == null
			|| !(inventory.identifier() instanceof ResourcePackagerInventoryIdentifier identifier)) {
			return;
		}
		ResourcePackager packager = fluidlogistics$resourcePackager();
		if (packager == null) {
			return;
		}
		Object storageIdentity = ResourcePackagers.storageIdentity(packager);
		cir.setReturnValue(storageIdentity != null && identifier.matches(storageIdentity));
	}

	@Inject(method = "triggerStockCheck", at = @At("HEAD"), cancellable = true)
	private void fluidlogistics$refreshResourceStock(CallbackInfo ci) {
		ResourcePackager packager = fluidlogistics$resourcePackager();
		if (packager != null) {
			ResourcePackagers.triggerStockCheck(packager);
			ci.cancel();
		}
	}

	@Inject(method = "attemptToSend", at = @At("HEAD"), cancellable = true)
	private void fluidlogistics$sendResourcePackage(
		List<PackagingRequest> queuedRequests, CallbackInfo ci) {
		ResourcePackager packager = fluidlogistics$resourcePackager();
		if (packager == null) {
			return;
		}
		ResourcePackagers.attemptToSend(packager, queuedRequests);
		ci.cancel();
	}

	@Inject(method = "write", at = @At("HEAD"))
	private void fluidlogistics$writeOverrideData(CompoundTag compound, HolderLookup.Provider registries,
		boolean clientPacket, CallbackInfo ci) {
		compound.putBoolean(fluidlogistics$MANUAL_OVERRIDE_LOCKED, fluidlogistics$manualOverrideLocked);
		compound.putString(fluidlogistics$CLIPBOARD_ADDRESS, fluidlogistics$clipboardAddress);
		compound.putInt(fluidlogistics$QUEUED_PACKAGE_COUNT,
			fluidlogistics$countQueuedPackages((PackagerBlockEntity) (Object) this));
	}

	@Inject(method = "read", at = @At("RETURN"))
	private void fluidlogistics$readOverrideData(CompoundTag compound, HolderLookup.Provider registries,
		boolean clientPacket, CallbackInfo ci) {
		fluidlogistics$manualOverrideLocked = compound.getBoolean(fluidlogistics$MANUAL_OVERRIDE_LOCKED);
		fluidlogistics$clipboardAddress = compound.getString(fluidlogistics$CLIPBOARD_ADDRESS);
		fluidlogistics$queuedPackageCount = compound.getInt(fluidlogistics$QUEUED_PACKAGE_COUNT);
		if (!clientPacket) {
			ResourcePackager packager = fluidlogistics$resourcePackager();
			if (packager != null) {
				InventorySummary summary = compound.contains(fluidlogistics$LAST_SUMMARY)
					? CatnipCodecUtils.decodeOrNull(InventorySummary.CODEC, registries,
						compound.get(fluidlogistics$LAST_SUMMARY)) : null;
				ResourcePackagerEngine.restoreAvailableResources(packager, summary);
			}
		}
	}

	@Inject(method = "updateSignAddress", at = @At("RETURN"))
	private void fluidlogistics$applyClipboardAddressFallback(CallbackInfo ci) {
		PackagerBlockEntity packager = (PackagerBlockEntity) (Object) this;
		Level level = packager.getLevel();
		if (level == null || level.isClientSide) {
			return;
		}
		if (!PackagerAddresses.isTarget(level, packager.getBlockPos())) {
			return;
		}

		if (!packager.signBasedAddress.isBlank() || fluidlogistics$clipboardAddress.isBlank()) {
			return;
		}

		packager.signBasedAddress = fluidlogistics$clipboardAddress;
	}

	@Override
	public boolean fluidlogistics$isManualOverrideLocked() {
		return fluidlogistics$manualOverrideLocked;
	}

	@Override
	public void fluidlogistics$setManualOverrideLocked(boolean locked) {
		fluidlogistics$manualOverrideLocked = locked;
	}

	@Override
	public String clipboardAddress() {
		return fluidlogistics$clipboardAddress;
	}

	@Override
	public void setClipboardAddress(String address) {
		fluidlogistics$clipboardAddress = address == null ? "" : address;
	}

	@Override
	public int fluidlogistics$getQueuedPackageCount() {
		return fluidlogistics$countCachedPackages((PackagerBlockEntity) (Object) this);
	}

	@Override
	public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
		PackagerBlockEntity packager = (PackagerBlockEntity) (Object) this;
		Level level = packager.getLevel();

		BlockState state = packager.getBlockState();
		boolean showsAddress = level != null && PackagerAddresses.isTarget(level, packager.getBlockPos());
		boolean isRepackager = packager instanceof RepackagerBlockEntity;
		boolean isLinkedToNetwork = state.hasProperty(PackagerBlock.LINKED) && state.getValue(PackagerBlock.LINKED);

		if (isRepackager) {
			int cachedPackageCount = fluidlogistics$countCachedPackages(packager);
			if (!fluidlogistics$manualOverrideLocked && cachedPackageCount <= 0) {
				return false;
			}
			PackagerGoggleInfo.addToTooltip(
				tooltip, "", fluidlogistics$manualOverrideLocked, true, false, cachedPackageCount);
			return true;
		}

		if (!showsAddress) {
			if (!fluidlogistics$manualOverrideLocked) {
				return false;
			}
			PackagerGoggleInfo.addPackagerManualOverrideOnlyToTooltip(tooltip);
			return true;
		}

		String address = packager.signBasedAddress;
		if (level != null && level.isClientSide) {
			String scannedAddress = fluidlogistics$findSignAddress(packager);
			if (!scannedAddress.isBlank()) {
				address = scannedAddress;
			} else if (address.isBlank()) {
				address = fluidlogistics$clipboardAddress;
			}
		} else if (address.isBlank()) {
			address = fluidlogistics$clipboardAddress;
		}

		if (address.isBlank() && !fluidlogistics$manualOverrideLocked) {
			return false;
		}

		PackagerGoggleInfo.addToTooltip(tooltip, address, fluidlogistics$manualOverrideLocked, isRepackager,
			isLinkedToNetwork);
		return !isLinkedToNetwork;
	}

	@Unique
	private int fluidlogistics$countCachedPackages(PackagerBlockEntity packager) {
		Level level = packager.getLevel();
		if (level != null && level.isClientSide) {
			return fluidlogistics$queuedPackageCount;
		}
		return fluidlogistics$countQueuedPackages(packager);
	}

	@Unique
	private static int fluidlogistics$countQueuedPackages(PackagerBlockEntity packager) {
		int count = 0;
		for (BigItemStack entry : packager.queuedExitingPackages) {
			count += Math.max(0, entry.count);
		}
		return count;
	}

	@Unique
	private static String fluidlogistics$findSignAddress(PackagerBlockEntity packager) {
		for (Direction side : Iterate.directions) {
			String address = fluidlogistics$readSignAddress(packager, side);
			if (!address.isBlank()) {
				return address;
			}
		}
		return "";
	}

	@Unique
	private static String fluidlogistics$readSignAddress(PackagerBlockEntity packager, Direction side) {
		Level level = packager.getLevel();
		if (level == null) {
			return "";
		}

		BlockEntity blockEntity = level.getBlockEntity(packager.getBlockPos().relative(side));
		if (!(blockEntity instanceof SignBlockEntity sign)) {
			return "";
		}

		for (boolean front : Iterate.trueAndFalse) {
			SignText text = sign.getText(front);
			StringBuilder address = new StringBuilder();
			for (Component component : text.getMessages(false)) {
				String string = component.getString();
				if (!string.isBlank()) {
					address.append(string.trim()).append(' ');
				}
			}
			if (address.length() > 0) {
				return address.toString().trim();
			}
		}

		return "";
	}
}

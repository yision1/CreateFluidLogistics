package com.yision.fluidlogistics.mixin.logistics;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.google.common.collect.Multimap;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.simibubi.create.api.packager.InventoryIdentifier;
import com.simibubi.create.content.logistics.packager.IdentifiedInventory;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packager.PackagingRequest;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour.RequestType;
import com.simibubi.create.content.logistics.packagerLink.LogisticsManager;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.yision.fluidlogistics.api.packager.PackageResources;
import com.yision.fluidlogistics.api.packager.ResourcePackagers;
import com.yision.fluidlogistics.content.logistics.packageResource.ResourceOrder;
import com.yision.fluidlogistics.content.logistics.packageResource.ResourcePackagerEngine;

@Mixin(LogisticsManager.class)
public abstract class LogisticsManagerMixin {
	@Inject(method = "broadcastPackageRequest", at = @At("HEAD"), cancellable = true, remap = false)
	private static void fluidlogistics$broadcastResourceOrder(UUID network, RequestType type,
		PackageOrderWithCrafts order, @Nullable IdentifiedInventory ignored, String address,
		CallbackInfoReturnable<Boolean> cir) {
		if (!PackageResources.isBootstrapped()
			|| order.stacks().stream().noneMatch(entry -> PackageResources.findType(entry.stack).isPresent()))
			return;
		ResourceOrder prepared = ResourceOrder.prepare(network, type, order, ignored, address);
		cir.setReturnValue(prepared != null && prepared.executeFully());
	}

	@Inject(method = "findPackagersForRequest", at = @At("RETURN"), remap = false)
	private static void fluidlogistics$validateResources(
		CallbackInfoReturnable<Multimap<PackagerBlockEntity, PackagingRequest>> cir) {
		var requests = cir.getReturnValue();
		if (!ResourceOrder.canPackage(requests))
			requests.clear();
	}

	@ModifyExpressionValue(method = "findPackagersForRequest", at = @At(value = "NEW", target = "Ljava/util/HashMap;"),
		slice = @Slice(from = @At(value = "INVOKE", target = "Lcom/simibubi/create/content/logistics/packagerLink/"
			+ "LogisticallyLinkedBehaviour;getAllPresent(Ljava/util/UUID;Z)Ljava/util/Collection;"),
			to = @At(value = "INVOKE", target = "Ljava/util/Map;computeIfAbsent("
				+ "Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;")),
		require = 1, allow = 1, remap = false)
	private static HashMap<?, ?> fluidlogistics$preserveLinkPriority(HashMap<?, ?> original) {
		return original.getClass() == HashMap.class && original.isEmpty() ? new LinkedHashMap<>() : original;
	}

	@Inject(method = "getInventoryIdentifierFromLink", at = @At("HEAD"), cancellable = true, remap = false)
	private static void fluidlogistics$identifyResourcePackagerInventory(
		LogisticallyLinkedBehaviour link,
		CallbackInfoReturnable<InventoryIdentifier> cir) {
		ResourcePackagers.fromLink(link).ifPresent(packager ->
			cir.setReturnValue(ResourcePackagerEngine.inventoryIdentifier(packager)));
	}
}

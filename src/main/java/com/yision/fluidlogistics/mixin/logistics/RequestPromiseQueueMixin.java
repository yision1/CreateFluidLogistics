package com.yision.fluidlogistics.mixin.logistics;

import java.util.List;
import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.logistics.packagerLink.RequestPromise;
import com.simibubi.create.content.logistics.packagerLink.RequestPromiseQueue;
import com.yision.fluidlogistics.api.packager.PackageResources;
import com.yision.fluidlogistics.content.logistics.packageResource.PackageOrderNormalizer;
import com.yision.fluidlogistics.content.logistics.packageResource.ResourcePromiseQueue;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

@Mixin(RequestPromiseQueue.class)
public abstract class RequestPromiseQueueMixin {
	@Shadow(remap = false)
	private Map<Item, List<RequestPromise>> promisesByItem;

	@Shadow(remap = false)
	private Runnable onChanged;

	@Inject(method = "add", at = @At("HEAD"), remap = false)
	private void fluidlogistics$normalizeAddedPromise(RequestPromise promise, CallbackInfo ci) {
		if (PackageResources.isBootstrapped()) {
			promise.promisedStack.stack = PackageOrderNormalizer.normalizeKey(promise.promisedStack.stack);
		}
	}

	@Inject(method = "getTotalPromisedAndRemoveExpired", at = @At("HEAD"), cancellable = true, remap = false)
	private void fluidlogistics$getTotalPromisedForResource(ItemStack stack, int expiryTime,
		CallbackInfoReturnable<Integer> cir) {
		if (!PackageResources.isBootstrapped()) {
			return;
		}
		var keyResult = PackageResources.normalizeKey(stack);
		if (keyResult.isEmpty()) {
			return;
		}
		cir.setReturnValue(ResourcePromiseQueue.getTotalPromisedAndRemoveExpired(promisesByItem,
			keyResult.orElseThrow(), expiryTime, onChanged));
	}

	@ModifyVariable(method = "forceClear", at = @At("HEAD"), argsOnly = true, remap = false)
	private ItemStack fluidlogistics$normalizeClearedResource(ItemStack stack) {
		if (!PackageResources.isBootstrapped()) {
			return stack;
		}
		return PackageResources.normalizeKey(stack).orElse(stack);
	}

	@WrapOperation(method = "forceClear", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/item/ItemStack;isSameItemSameComponents("
			+ "Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z"), remap = false)
	private boolean fluidlogistics$matchClearedResource(ItemStack promised, ItemStack stack,
		Operation<Boolean> original) {
		if (PackageResources.isBootstrapped() && PackageResources.findType(stack).isPresent()) {
			return PackageResources.sameResource(promised, stack);
		}
		return original.call(promised, stack);
	}

	@Inject(method = "itemEnteredSystem", at = @At("HEAD"), cancellable = true, remap = false)
	private void fluidlogistics$itemEnteredSystemResource(ItemStack stack, int amount, CallbackInfo ci) {
		if (!PackageResources.isBootstrapped()) {
			return;
		}
		var keyResult = PackageResources.normalizeKey(stack);
		if (keyResult.isEmpty()) {
			return;
		}
		ci.cancel();
		ResourcePromiseQueue.itemEnteredSystem(promisesByItem, keyResult.orElseThrow(), amount, onChanged);
	}
}

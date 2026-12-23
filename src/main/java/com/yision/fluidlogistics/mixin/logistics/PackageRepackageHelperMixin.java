package com.yision.fluidlogistics.mixin.logistics;

import java.util.List;
import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.packager.repackager.PackageRepackageHelper;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.yision.fluidlogistics.content.logistics.packageResource.OrdinaryItemSummary;
import com.yision.fluidlogistics.content.logistics.packageResource.ResourceRepackagingRuntime;

import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.items.ItemStackHandler;

@Mixin(PackageRepackageHelper.class)
public abstract class PackageRepackageHelperMixin {
	@Shadow
	protected Map<Integer, List<ItemStack>> collectedPackages;

	@Shadow
	public abstract List<BigItemStack> repack(int orderId, RandomSource random);

	@Unique
	private ResourceRepackagingRuntime fluidlogistics$runtime;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void fluidlogistics$init(CallbackInfo ci) {
		fluidlogistics$runtime = new ResourceRepackagingRuntime();
	}

	@Inject(method = "clear", at = @At("RETURN"))
	private void fluidlogistics$clear(CallbackInfo ci) {
		fluidlogistics$runtime.clear();
	}

	@Inject(method = "isFragmented", at = @At("HEAD"), cancellable = true)
	private void fluidlogistics$passThroughCompletedRecipe(ItemStack box, CallbackInfoReturnable<Boolean> cir) {
		if (ResourceRepackagingRuntime.isCompletedRecipe(box)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "addPackageFragment", at = @At("RETURN"), cancellable = true)
	private void fluidlogistics$prepareOrder(ItemStack box, CallbackInfoReturnable<Integer> cir) {
		int orderId = cir.getReturnValueI();
		if (orderId != -1 && !fluidlogistics$runtime.prepareOrder(orderId, box, collectedPackages,
			() -> repack(orderId, RandomSource.create()))) {
			cir.setReturnValue(-1);
		}
	}

	@WrapMethod(method = "repack")
	private List<BigItemStack> fluidlogistics$repack(int orderId, RandomSource random,
		Operation<List<BigItemStack>> original) {
		return fluidlogistics$runtime.repack(orderId, collectedPackages, () -> original.call(orderId, random));
	}

	@WrapOperation(method = "repack", at = @At(value = "NEW",
		target = "com/simibubi/create/content/logistics/packager/InventorySummary"))
	private InventorySummary fluidlogistics$countOrdinarySlots(Operation<InventorySummary> original) {
		return new OrdinaryItemSummary();
	}

	@WrapMethod(method = "repackBasedOnRecipes")
	private List<BigItemStack> fluidlogistics$repackResourceRecipes(InventorySummary summary,
		PackageOrderWithCrafts order, String address, RandomSource random, Operation<List<BigItemStack>> original) {
		return fluidlogistics$runtime.repackRecipes(summary, order, random,
			current -> original.call(summary, current, address, random));
	}

	@WrapOperation(method = "repack", at = @At(value = "INVOKE",
		target = "Lcom/simibubi/create/content/logistics/box/PackageItem;containing("
			+ "Lnet/neoforged/neoforge/items/ItemStackHandler;)Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack fluidlogistics$packResources(ItemStackHandler contents, Operation<ItemStack> original) {
		return fluidlogistics$runtime.packRemainingResources(original.call(contents));
	}

	@Inject(method = "repack", slice = @Slice(from = @At(value = "NEW",
		target = "net/neoforged/neoforge/items/ItemStackHandler", ordinal = 0)),
		at = @At(value = "INVOKE", target = "Ljava/util/List;iterator()Ljava/util/Iterator;", ordinal = 1))
	private void fluidlogistics$appendResources(int orderId, RandomSource random,
		CallbackInfoReturnable<List<BigItemStack>> cir,
		@Local(name = "exportingPackages") List<BigItemStack> output) {
		fluidlogistics$runtime.appendRemaining(output);
	}
}

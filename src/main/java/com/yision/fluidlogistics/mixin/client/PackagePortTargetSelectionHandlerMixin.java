package com.yision.fluidlogistics.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.logistics.packagePort.PackagePortTargetSelectionHandler;
import com.yision.fluidlogistics.content.logistics.copperFrogport.CopperFrogportPlacementPreview;
import com.yision.fluidlogistics.registry.AllBlocks;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

@Mixin(PackagePortTargetSelectionHandler.class)
public class PackagePortTargetSelectionHandlerMixin {
	@ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
		target = "Lcom/tterrag/registrate/util/entry/BlockEntry;isIn(Lnet/minecraft/world/item/ItemStack;)Z"))
	private static boolean fluidlogistics$keepCopperFrogportPreview(boolean original,
		@Local LocalPlayer player) {
		return original || AllBlocks.COPPER_FROGPORT.isIn(player.getMainHandItem());
	}

	@ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/phys/Vec3;atBottomCenterOf("
			+ "Lnet/minecraft/core/Vec3i;)Lnet/minecraft/world/phys/Vec3;"))
	private static Vec3 fluidlogistics$orientCopperFrogportConnectionSource(Vec3 original) {
		return CopperFrogportPlacementPreview.connectionSource(original);
	}

	@ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/phys/AABB;deflate(DDD)Lnet/minecraft/world/phys/AABB;"))
	private static AABB fluidlogistics$orientCopperFrogportPlacementPreview(AABB original) {
		return CopperFrogportPlacementPreview.placementBounds(original);
	}

	@Inject(method = "validateDiff", at = @At("HEAD"), cancellable = true)
	private static void fluidlogistics$validateCopperFrogport(Vec3 target, BlockPos placedPos,
		CallbackInfoReturnable<String> cir) {
		Direction direction = CopperFrogportPlacementPreview.attachedDirection(placedPos);
		if (direction != null) {
			cir.setReturnValue(CopperFrogportPlacementPreview.validateDiff(target, placedPos, direction));
		}
	}
}

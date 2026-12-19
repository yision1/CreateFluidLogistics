package com.yision.fluidlogistics.mixin.client.jei;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.simibubi.create.compat.jei.StockKeeperGuiContainerHandler;
import com.yision.fluidlogistics.compat.jei.JeiResourceIngredients;

import net.minecraft.world.item.ItemStack;

@Mixin(value = StockKeeperGuiContainerHandler.class, remap = false)
public abstract class StockKeeperGuiContainerHandlerMixin {
	@ModifyArg(method = "lambda$getClickableIngredientUnderMouse$0("
		+ "Lnet/createmod/catnip/data/Pair;)Ljava/util/Optional;",
		at = @At(value = "INVOKE", target = "Lmezz/jei/api/runtime/IIngredientManager;createClickableIngredient("
			+ "Ljava/lang/Object;Lnet/minecraft/client/renderer/Rect2i;Z)Ljava/util/Optional;"), index = 0)
	private Object fluidlogistics$useResourceIngredient(Object ingredient) {
		return ingredient instanceof ItemStack stack ? JeiResourceIngredients.hoverIngredient(stack) : ingredient;
	}
}

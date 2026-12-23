package com.yision.fluidlogistics.mixin.client.jei;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.simibubi.create.compat.jei.StockKeeperTransferHandler;
import com.simibubi.create.content.logistics.stockTicker.StockKeeperRequestMenu;
import com.yision.fluidlogistics.compat.jei.StockKeeperRecipeTransfer;

import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;

@Mixin(StockKeeperTransferHandler.class)
public abstract class StockKeeperTransferHandlerMixin {
	@Inject(method = "transferRecipeOnClient", at = @At("HEAD"), cancellable = true, remap = false)
	private void fluidlogistics$handleResourceRecipes(StockKeeperRequestMenu container,
		RecipeHolder<Recipe<?>> recipeHolder, IRecipeSlotsView recipeSlots, Player player,
		boolean maxTransfer, boolean doTransfer, CallbackInfoReturnable<@Nullable IRecipeTransferError> cir) {
		if (StockKeeperRecipeTransfer.hasResourceIngredients(recipeSlots)) {
			cir.setReturnValue(StockKeeperRecipeTransfer.transfer(container, recipeHolder.value(), recipeSlots,
				player, maxTransfer, doTransfer));
		}
	}
}

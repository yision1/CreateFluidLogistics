package com.yision.fluidlogistics.mixin.client;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelScreen;
import com.yision.fluidlogistics.api.packager.PackageResourceDisplay;
import com.yision.fluidlogistics.api.packager.PackageResources;
import com.yision.fluidlogistics.content.logistics.factoryGauge.client.FactoryPanelResources;

import net.createmod.catnip.gui.AbstractSimiScreen;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
@Mixin(FactoryPanelScreen.class)
public abstract class FactoryPanelScreenMixin extends AbstractSimiScreen {
	@Shadow(remap = false)
	private boolean restocker;

	protected FactoryPanelScreenMixin(Component title) {
		super(title);
	}

	@WrapOperation(method = { "renderInputItem", "renderWindow" }, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphics;renderItem("
			+ "Lnet/minecraft/world/item/ItemStack;II)V", remap = true), remap = false)
	private void fluidlogistics$renderResourceIcon(
		GuiGraphics graphics, ItemStack stack, int x, int y, Operation<Void> original) {
		original.call(graphics, PackageResources.iconOf(stack).orElse(stack), x, y);
	}

	@WrapOperation(method = "renderInputItem", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphics;renderItemDecorations("
			+ "Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V",
		remap = true), remap = false)
	private void fluidlogistics$renderResourceAmount(
		GuiGraphics graphics, Font font, ItemStack stack, int x, int y, String text,
		Operation<Void> original, @Local(argsOnly = true) BigItemStack itemStack) {
		String amountText = PackageResources.formatAmount(itemStack.stack, itemStack.count,
			PackageResourceDisplay.Format.COMPACT)
			.orElse(text);
		original.call(graphics, font, stack, x, y, amountText);
	}

	@WrapOperation(method = "renderInputItem", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphics;renderComponentTooltip("
			+ "Lnet/minecraft/client/gui/Font;Ljava/util/List;II)V", remap = true), remap = false)
	private void fluidlogistics$renderResourceTooltip(
		GuiGraphics graphics, Font font, List<Component> tooltips,
		int mouseX, int mouseY, Operation<Void> original,
		@Local(argsOnly = true) BigItemStack itemStack) {
		List<Component> lines = FactoryPanelResources.tooltip(itemStack, restocker, tooltips);
		original.call(graphics, font, lines, mouseX, mouseY);
	}

	@WrapOperation(method = "mouseScrolled", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/util/Mth;clamp(III)I", remap = true), remap = false)
	private int fluidlogistics$adjustResourceAmount(
		int value, int min, int max, Operation<Integer> original,
		@Local BigItemStack itemStack) {
		var adjusted = FactoryPanelResources.adjustAmount(itemStack, value);
		return adjusted.isPresent() ? adjusted.getAsInt() : original.call(value, min, max);
	}
}

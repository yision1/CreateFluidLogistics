package com.yision.fluidlogistics.mixin.client;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.logistics.redstoneRequester.RedstoneRequesterMenu;
import com.simibubi.create.content.logistics.redstoneRequester.RedstoneRequesterScreen;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;
import com.yision.fluidlogistics.content.logistics.redstoneRequester.RedstoneRequesterAmountsAccess;
import com.yision.fluidlogistics.content.logistics.redstoneRequester.client.RedstoneRequesterResources;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
@Mixin(RedstoneRequesterScreen.class)
public abstract class RedstoneRequesterScreenMixin extends AbstractSimiContainerScreen<RedstoneRequesterMenu>
	implements RedstoneRequesterAmountsAccess {

	@Shadow(remap = false)
	private List<Integer> amounts;

	@Unique
	private final RedstoneRequesterResources fluidlogistics$resources = new RedstoneRequesterResources();

	public RedstoneRequesterScreenMixin(RedstoneRequesterMenu container, Inventory inv, Component title) {
		super(container, inv, title);
	}

	@Override
	public List<Integer> fluidlogistics$getAmounts() {
		return amounts;
	}

	@WrapOperation(method = "renderForeground", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphics;renderItemDecorations("
			+ "Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V",
		remap = true), remap = false)
	private void fluidlogistics$redirectRenderItemDecorations(
		GuiGraphics graphics, Font font, ItemStack stack, int x, int y, String text,
		Operation<Void> original) {
		String amount = fluidlogistics$resources.amountText(amounts, stack, x, getGuiLeft(), text);
		original.call(graphics, font, stack, x, y, amount);
	}

	@Inject(method = "renderForeground", at = @At("TAIL"), remap = false)
	private void fluidlogistics$renderRequestSelectorHint(GuiGraphics graphics, int mouseX, int mouseY,
		float partialTicks, CallbackInfo ci) {
		fluidlogistics$resources.renderHint(menu, hoveredSlot, graphics, font, mouseX, mouseY);
	}

	@ModifyReturnValue(method = "getTooltipFromContainerItem", at = @At("RETURN"), remap = true)
	private List<Component> fluidlogistics$modifyResourceTooltip(List<Component> tooltip) {
		return fluidlogistics$resources.tooltip(menu, hoveredSlot, amounts, tooltip);
	}

	@Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true, remap = false)
	private void fluidlogistics$handleResourceScroll(double mouseX, double mouseY, double scrollX, double scrollY,
		CallbackInfoReturnable<Boolean> cir) {
		if (fluidlogistics$resources.scroll(menu, amounts, getGuiLeft(), getGuiTop(), mouseX, mouseY, scrollY)) {
			cir.setReturnValue(true);
		}
	}
}

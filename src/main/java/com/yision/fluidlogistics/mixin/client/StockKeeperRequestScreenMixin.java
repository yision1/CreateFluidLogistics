package com.yision.fluidlogistics.mixin.client;

import java.util.List;
import java.util.function.Function;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.stockTicker.CraftableBigItemStack;
import com.simibubi.create.content.logistics.stockTicker.StockKeeperRequestMenu;
import com.simibubi.create.content.logistics.stockTicker.StockKeeperRequestScreen;
import com.simibubi.create.content.logistics.stockTicker.StockTickerBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;
import com.yision.fluidlogistics.api.packager.PackageResourceCrafting;
import com.yision.fluidlogistics.api.packager.PackageResourceDisplay;
import com.yision.fluidlogistics.api.packager.PackageResources;
import com.yision.fluidlogistics.api.packager.client.StockKeeperAmountRenderer;
import com.yision.fluidlogistics.content.logistics.packageResource.client.PackageResourceClientRegistry;
import com.yision.fluidlogistics.content.logistics.stockTicker.StockKeeperOrderItems;
import com.yision.fluidlogistics.content.logistics.stockTicker.StockKeeperOrderItems.Change;
import com.yision.fluidlogistics.content.logistics.stockTicker.StockKeeperRecipeOrders;
import com.yision.fluidlogistics.content.logistics.stockTicker.StockKeeperResourceInput;
import com.yision.fluidlogistics.content.logistics.stockTicker.StockKeeperResourceRenderer;
import com.yision.fluidlogistics.content.processing.snowGolemFreezer.SnowGolemFreezerBlockEntity;
import com.yision.fluidlogistics.content.processing.snowGolemFreezer.SnowGolemFreezerRenderer;
import com.yision.fluidlogistics.registry.AllBlocks;
import com.yision.fluidlogistics.registry.AllPartialModels;

import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.data.Couple;
import net.createmod.catnip.data.Pair;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(StockKeeperRequestScreen.class)
public abstract class StockKeeperRequestScreenMixin extends AbstractSimiContainerScreen<StockKeeperRequestMenu> {
	@Shadow(remap = false)
	public List<BigItemStack> itemsToOrder;

	@Shadow(remap = false)
	public List<CraftableBigItemStack> recipesToOrder;

	@Shadow(remap = false)
	public List<List<BigItemStack>> displayedItems;

	@Shadow(remap = false)
	StockTickerBlockEntity blockEntity;

	@Shadow(remap = false)
	private boolean canRequestCraftingPackage;

	@Shadow(remap = false)
	protected abstract Pair<Integer, List<List<BigItemStack>>> maxCraftable(CraftableBigItemStack cbis,
		InventorySummary summary, Function<ItemStack, Integer> countModifier, int newTypeLimit);

	@Shadow(remap = false)
	protected abstract Couple<Integer> getHoveredSlot(int mouseX, int mouseY);

	@Shadow(remap = false)
	private int getMaxScroll() {
		return 0;
	}

	@Shadow(remap = false)
	private void updateCraftableAmounts() {
	}

	protected StockKeeperRequestScreenMixin(StockKeeperRequestMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
	}

	@WrapOperation(method = "renderBg", at = @At(value = "INVOKE",
		target = "Lnet/createmod/catnip/render/CachedBuffers;partial("
			+ "Ldev/engine_room/flywheel/lib/model/baked/PartialModel;"
			+ "Lnet/minecraft/world/level/block/state/BlockState;)"
			+ "Lnet/createmod/catnip/render/SuperByteBuffer;", remap = false), remap = false)
	private SuperByteBuffer fluidlogistics$useCoolerCageInWarehouse(PartialModel model, BlockState state,
		Operation<SuperByteBuffer> original) {
		if (AllBlocks.SNOW_GOLEM_FREEZER.has(state))
			model = AllPartialModels.SNOW_GOLEM_FREEZER_CAGE;
		return original.call(model, state);
	}

	@WrapOperation(method = "renderBg", at = @At(value = "INVOKE",
		target = "Lcom/simibubi/create/content/processing/burner/BlazeBurnerRenderer;renderShared("
			+ "Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/PoseStack;"
			+ "Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;"
			+ "Lnet/minecraft/world/level/block/state/BlockState;"
			+ "Lcom/simibubi/create/content/processing/burner/BlazeBurnerBlock$HeatLevel;FFZZ"
			+ "Ldev/engine_room/flywheel/lib/model/baked/PartialModel;I)V", remap = false), remap = false)
	private void fluidlogistics$renderCoolerInWarehouse(PoseStack poseStack, PoseStack modelTransform,
		MultiBufferSource bufferSource, Level level, BlockState state, HeatLevel heatLevel, float animation,
		float horizontalAngle, boolean canDrawFlame, boolean drawGoggles, PartialModel drawHat, int hashCode,
		Operation<Void> original, @Local BlazeBurnerBlockEntity keeperBE) {
		if (AllBlocks.SNOW_GOLEM_FREEZER.has(state)) {
			SnowGolemFreezerRenderer.renderShared(poseStack, bufferSource, level, state, heatLevel, animation,
				horizontalAngle, canDrawFlame, drawGoggles, drawHat, hashCode,
				keeperBE instanceof SnowGolemFreezerBlockEntity cooler && cooler.hasPumpkinHead());
			return;
		}
		original.call(poseStack, modelTransform, bufferSource, level, state, heatLevel, animation, horizontalAngle,
			canDrawFlame, drawGoggles, drawHat, hashCode);
	}

	@Inject(method = "renderItemEntry", at = @At("HEAD"), remap = false)
	private void fluidlogistics$onRenderItemEntryHead(GuiGraphics graphics, float scale, BigItemStack entry,
		boolean isStackHovered, boolean isRenderingOrders, CallbackInfo ci,
		@Share("fluidlogistics$amountRenderer") LocalRef<StockKeeperAmountRenderer> renderer) {
		renderer.set(PackageResourceClientRegistry.stockKeeperRendererFor(entry.stack));
	}

	@WrapOperation(method = "renderItemEntry", at = @At(value = "INVOKE",
		target = "Lcom/simibubi/create/content/logistics/stockTicker/StockKeeperRequestScreen;"
			+ "drawItemCount(Lnet/minecraft/client/gui/GuiGraphics;II)V", remap = false), remap = false)
	private void fluidlogistics$redirectDrawItemCount(StockKeeperRequestScreen instance,
		GuiGraphics graphics, int count, int customCount, Operation<Void> original,
		@Share("fluidlogistics$amountRenderer") LocalRef<StockKeeperAmountRenderer> renderer) {
		if (renderer.get() != null) {
			return;
		}
		original.call(instance, graphics, count, customCount);
	}

	@WrapOperation(method = "renderItemEntry", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphics;renderItemDecorations("
			+ "Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V",
		remap = true), remap = false)
	private void fluidlogistics$redirectRenderItemDecorations(GuiGraphics graphics, Font font, ItemStack stack, int x,
		int y, String text, Operation<Void> original, @Local(ordinal = 0) int customCount,
		@Share("fluidlogistics$amountRenderer") LocalRef<StockKeeperAmountRenderer> renderer) {
		if (renderer.get() != null && customCount > 0) {
			renderer.get().render(graphics, customCount);
			return;
		}
		original.call(graphics, font, stack, x, y, text);
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, remap = false)
	private void fluidlogistics$handleDirectResourceClick(double mouseX, double mouseY, int button,
		CallbackInfoReturnable<Boolean> cir) {
		if (button != 0 && button != 1) {
			return;
		}

		Couple<Integer> hoveredSlot = getHoveredSlot((int) mouseX, (int) mouseY);
		if (fluidlogistics$isNoHoveredSlot(hoveredSlot) || hoveredSlot.getFirst() == -2) {
			return;
		}

		boolean orderClicked = hoveredSlot.getFirst() == -1;
		BigItemStack entry = fluidlogistics$directEntry(hoveredSlot);
		if (fluidlogistics$changeDirectResourceOrder(entry, orderClicked, button == 0 && !orderClicked,
			entry.count, 1, false)) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true, remap = false)
	private void fluidlogistics$handleDirectResourceScroll(double mouseX, double mouseY, double scrollX, double scrollY,
		CallbackInfoReturnable<Boolean> cir) {
		Couple<Integer> hoveredSlot = getHoveredSlot((int) mouseX, (int) mouseY);
		if (fluidlogistics$isNoHoveredSlot(hoveredSlot)) {
			return;
		}
		if (hoveredSlot.getFirst() >= 0 && !Screen.hasShiftDown() && getMaxScroll() != 0) {
			return;
		}
		if (hoveredSlot.getFirst() == -2) {
			return;
		}

		boolean orderClicked = hoveredSlot.getFirst() == -1;
		BigItemStack entry = fluidlogistics$directEntry(hoveredSlot);
		int steps = Mth.ceil(Math.abs(scrollY));
		if (steps <= 0) {
			if (PackageResources.findType(entry.stack).isPresent()) {
				cir.setReturnValue(true);
			}
			return;
		}

		boolean forward = scrollY > 0;
		int maxAvailable = blockEntity.getLastClientsideStockSnapshotAsSummary().getCountOf(entry.stack);
		if (fluidlogistics$changeDirectResourceOrder(entry, orderClicked, forward, maxAvailable, steps, true)) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, remap = false)
	private void fluidlogistics$handleCustomResourceRecipeClick(double mouseX, double mouseY, int button,
		CallbackInfoReturnable<Boolean> cir) {
		if (button != 0 && button != 1) {
			return;
		}

		Couple<Integer> hoveredSlot = getHoveredSlot((int) mouseX, (int) mouseY);
		if (hoveredSlot.getFirst() != -2) {
			return;
		}

		Change change = StockKeeperResourceInput.changeRecipe(itemsToOrder, blockEntity, recipesToOrder,
			hoveredSlot.getSecond(), button == 1, 1, false);
		fluidlogistics$applyRecipeChange(change, cir);
	}

	@Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true, remap = false)
	private void fluidlogistics$handleCustomResourceRecipeScroll(double mouseX, double mouseY, double scrollX,
		double scrollY, CallbackInfoReturnable<Boolean> cir) {
		Couple<Integer> hoveredSlot = getHoveredSlot((int) mouseX, (int) mouseY);
		if (hoveredSlot.getFirst() != -2) {
			return;
		}

		Change change = StockKeeperResourceInput.changeRecipe(itemsToOrder, blockEntity, recipesToOrder,
			hoveredSlot.getSecond(), scrollY < 0, Mth.ceil(Math.abs(scrollY)), true);
		fluidlogistics$applyRecipeChange(change, cir);
	}

	@Unique
	private void fluidlogistics$applyRecipeChange(Change change, CallbackInfoReturnable<Boolean> cir) {
		if (change == Change.PASS) {
			return;
		}
		if (change == Change.UPDATED || change == Change.REMOVED) {
			updateCraftableAmounts();
		}
		cir.setReturnValue(true);
	}

	@Inject(method = "requestCraftable", at = @At("HEAD"), cancellable = true, remap = false)
	private void fluidlogistics$requestCustomResourceRecipe(CraftableBigItemStack cbis, int requestedDifference,
		CallbackInfo ci) {
		if (!PackageResourceCrafting.has(cbis)) {
			return;
		}

		if (StockKeeperResourceInput.requestRecipe(itemsToOrder, blockEntity, cbis, requestedDifference)) {
			updateCraftableAmounts();
		}
		ci.cancel();
	}

	@Inject(method = "updateCraftableAmounts", at = @At("HEAD"), cancellable = true, remap = false)
	private void fluidlogistics$handleCustomRecipeAmountUpdates(CallbackInfo ci) {
		if (!StockKeeperRecipeOrders.updateAmounts(itemsToOrder, recipesToOrder, blockEntity,
			(entry, balance) -> maxCraftable(entry, balance, stack -> 0, -1))) {
			return;
		}
		canRequestCraftingPackage = false;
		ci.cancel();
	}

	@WrapOperation(method = "renderForeground", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphics;renderComponentTooltip("
			+ "Lnet/minecraft/client/gui/Font;Ljava/util/List;II)V", ordinal = 0))
	private void fluidlogistics$recipeTooltip(GuiGraphics graphics, Font font, List<Component> tooltipLines,
		int mouseX, int mouseY, Operation<Void> original,
		@Local(name = "entry") BigItemStack entry) {
		List<Component> lines = PackageResources.formatAmount(
			entry.stack, entry.count, PackageResourceDisplay.Format.PRECISE)
			.map(amount -> StockKeeperResourceRenderer.withResourceAmount(tooltipLines, amount))
			.orElse(tooltipLines);
		original.call(graphics, font, lines, mouseX, mouseY);
	}

	@WrapOperation(method = "renderForeground", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphics;renderTooltip("
			+ "Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;II)V", ordinal = 0))
	private void fluidlogistics$itemTooltip(GuiGraphics graphics, Font font, ItemStack stack, int mouseX, int mouseY,
		Operation<Void> original, @Local(name = "entry") BigItemStack entry) {
		if (getHoveredSlot(mouseX, mouseY).getFirst() == -1
			&& StockKeeperResourceRenderer.renderItemTooltip(graphics, font, stack, entry, mouseX, mouseY))
			return;
		original.call(graphics, font, stack, mouseX, mouseY);
	}

	@Unique
	private BigItemStack fluidlogistics$directEntry(Couple<Integer> slot) {
		return slot.getFirst() == -1 ? itemsToOrder.get(slot.getSecond())
			: displayedItems.get(slot.getFirst()).get(slot.getSecond());
	}

	@Unique
	private static boolean fluidlogistics$isNoHoveredSlot(Couple<Integer> hoveredSlot) {
		return hoveredSlot.getFirst() == -1 && hoveredSlot.getSecond() == -1;
	}

	@Unique
	private boolean fluidlogistics$changeDirectResourceOrder(BigItemStack entry, boolean orderClicked, boolean forward,
		int maxAvailable, int steps, boolean scrolling) {
		Change change = StockKeeperOrderItems.changeDirectOrder(itemsToOrder, entry, orderClicked, forward,
			maxAvailable, steps, scrolling);
		if (change == Change.ADDED) {
			playUiSound(SoundEvents.WOOL_STEP, 0.75f, 1.2f);
			playUiSound(SoundEvents.BAMBOO_WOOD_STEP, 0.75f, 0.8f);
		} else if (change == Change.REMOVED) {
			playUiSound(SoundEvents.WOOL_STEP, 0.75f, 1.8f);
			playUiSound(SoundEvents.BAMBOO_WOOD_STEP, 0.75f, 1.8f);
		} else if (scrolling && change == Change.UPDATED) {
			playUiSound(AllSoundEvents.SCROLL_VALUE.getMainEvent(), 0.25f, 1.2f);
		}
		return change != Change.PASS;
	}
}

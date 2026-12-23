package com.yision.fluidlogistics.content.logistics.factoryGauge;

import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.AllBlockEntityTypes;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelBehaviour;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelBlock;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelBlock.PanelSlot;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelBlockEntity;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelBlockItem;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBlockItem;
import com.simibubi.create.foundation.utility.CreateLang;
import com.yision.fluidlogistics.api.factorygauge.FactoryGaugeType;
import com.yision.fluidlogistics.api.factorygauge.FactoryGauges;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;

public final class FactoryGaugeHostHooks {
	private FactoryGaugeHostHooks() {
		throw new AssertionError("This class should not be instantiated");
	}

	public static boolean isSupportedHost(@Nullable BlockEntity host) {
		return host instanceof FactoryPanelBlockEntity && !host.isRemoved()
			&& host.getType() == AllBlockEntityTypes.FACTORY_PANEL.get()
			&& AllBlocks.FACTORY_GAUGE.has(host.getBlockState());
	}

	public static boolean addPanelOfType(FactoryPanelBlockEntity be, PanelSlot slot,
		UUID frequency, ResourceLocation typeId) {
		return addPanelOfType(be, slot, typeId, () -> be.addPanel(slot, frequency));
	}

	public static boolean addPanelOfType(FactoryPanelBlockEntity be, PanelSlot slot,
		ResourceLocation typeId, BooleanSupplier activate) {
		if (!isSupportedHost(be) || FactoryGauges.get(typeId).isEmpty())
			return false;
		FactoryPanelBehaviour previous = be.panels.get(slot);
		var slotType = FactoryPanelBehaviour.getTypeForSlot(slot);
		if (previous == null || previous.isActive() || be.getBehaviour(slotType) != previous)
			return false;

		ResourceFactoryPanelBehaviour panel;
		if (previous instanceof ResourceFactoryPanelBehaviour resource) {
			panel = resource;
		} else {
			if (previous.getClass() != FactoryPanelBehaviour.class)
				return false;
			panel = new ResourceFactoryPanelBehaviour(be, slot);
			attachInitialPanel(be, slot, panel);
		}

		UUID network = panel.network;
		if (!activate.getAsBoolean() || !panel.isActive() || be.panels.get(slot) != panel
			|| be.getBehaviour(slotType) != panel) {
			if (panel.isActive())
				panel.disable();
			panel.setNetwork(network);
			if (panel != previous && be.panels.get(slot) == panel && be.getBehaviour(slotType) == panel)
				attachInitialPanel(be, slot, previous);
			return false;
		}
		panel.setGaugeTypeId(typeId);
		be.notifyUpdate();
		return true;
	}

	private static void attachInitialPanel(FactoryPanelBlockEntity be, PanelSlot slot, FactoryPanelBehaviour panel) {
		be.removeBehaviour(FactoryPanelBehaviour.getTypeForSlot(slot));
		be.panels.put(slot, panel);
		be.attachBehaviourLate(panel);
	}

	public static ItemInteractionResult useRegisteredGaugeOnExistingHost(
		FactoryGaugeType type, ItemStack stack, BlockState state, Level level, BlockPos pos,
		Player player, InteractionHand hand, BlockHitResult hitResult) {
		if (!(level.getBlockEntity(pos) instanceof FactoryPanelBlockEntity be) || !isSupportedHost(be))
			return ItemInteractionResult.FAIL;
		if (level.isClientSide())
			return ItemInteractionResult.SUCCESS;
		if (player == null)
			return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;

		if (!FactoryPanelBlockItem.isTuned(stack)) {
			AllSoundEvents.DENY.playOnServer(level, pos);
			player.displayClientMessage(CreateLang.translate("factory_panel.tune_before_placing")
				.component(), true);
			return ItemInteractionResult.FAIL;
		}

		Vec3 location = hitResult.getLocation();
		if (location == null)
			return ItemInteractionResult.SUCCESS;

		PanelSlot slot = FactoryPanelBlock.getTargetedSlot(pos, state, location);
		FactoryPanelBehaviour existing = be.panels.get(slot);
		if (existing != null && existing.isActive())
			return ItemInteractionResult.SUCCESS;

		UUID network = LogisticallyLinkedBlockItem
			.networkFromStack(FactoryPanelBlockItem.fixCtrlCopiedStack(stack.copy()));
		if (!addPanelOfType(be, slot, network, type.id()))
			return ItemInteractionResult.SUCCESS;

		player.displayClientMessage(CreateLang.translateDirect("logistically_linked.connected"), true);
		level.playSound(null, pos, state.getSoundType()
			.getPlaceSound(), SoundSource.BLOCKS, 1.0f, 1.0f);
		if (!player.isCreative()) {
			stack.shrink(1);
			if (stack.isEmpty())
				player.setItemInHand(hand, ItemStack.EMPTY);
		}

		return ItemInteractionResult.SUCCESS;
	}

	public static ItemInteractionResult useRegisteredGaugeOnExistingHost(
		FactoryGaugeType type, UseOnContext context, BlockPos pos) {
		return useRegisteredGaugeOnExistingHost(type, context.getItemInHand(),
			context.getLevel().getBlockState(pos), context.getLevel(), pos, context.getPlayer(),
			context.getHand(), hitResultForHost(context, pos));
	}

	@Nullable
	public static BlockPos existingHostAfterFailedPlacement(
		InteractionResult placementResult, UseOnContext context) {
		if (placementResult != InteractionResult.FAIL
			|| !FactoryPanelBlockItem.isTuned(context.getItemInHand()))
			return null;

		BlockPos clickedPos = context.getClickedPos();
		Level level = context.getLevel();
		if (isSupportedHost(level.getBlockEntity(clickedPos)))
			return context.isSecondaryUseActive() ? null : clickedPos;

		BlockPos adjacentPos = clickedPos.relative(context.getClickedFace());
		return isSupportedHost(level.getBlockEntity(adjacentPos)) ? adjacentPos : null;
	}

	private static BlockHitResult hitResultForHost(UseOnContext context, BlockPos pos) {
		return new BlockHitResult(context.getClickLocation(), context.getClickedFace(), pos, context.isInside());
	}

	public static InteractionResult removePanel(ServerLevel level, BlockPos pos, PanelSlot slot, Player player) {
		if (!(level.getBlockEntity(pos) instanceof FactoryPanelBlockEntity be))
			return InteractionResult.PASS;
		FactoryPanelBehaviour behaviour = be.panels.get(slot);
		if (!(behaviour instanceof ResourceFactoryPanelBehaviour resource) || !resource.isResourceGauge())
			return InteractionResult.PASS;

		BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(level, pos, level.getBlockState(pos), player);
		NeoForge.EVENT_BUS.post(event);
		if (event.isCanceled())
			return InteractionResult.SUCCESS;

		ItemStack drop = FactoryGaugeDropPolicy.stackFor(resource);

		if (!be.removePanel(slot))
			return InteractionResult.SUCCESS;

		boolean destroyHost = be.activePanels() == 0;

		if (!player.isCreative())
			player.getInventory()
				.placeItemBackInInventory(drop);

		IWrenchable.playRemoveSound(level, pos);
		if (destroyHost)
			level.destroyBlock(pos, false);

		return InteractionResult.SUCCESS;
	}

	public static boolean isRemovableResourceSlot(BlockEntity blockEntity, PanelSlot slot) {
		if (!(blockEntity instanceof FactoryPanelBlockEntity be))
			return false;
		FactoryPanelBehaviour behaviour = be.panels.get(slot);
		return behaviour instanceof ResourceFactoryPanelBehaviour resource && resource.isResourceGauge()
			&& behaviour.isActive();
	}

	public static ItemStack pickStackFor(BlockState state, HitResult target,
		net.minecraft.world.level.BlockGetter level, BlockPos pos) {
		if (target == null || target.getLocation() == null || level == null)
			return ItemStack.EMPTY;
		if (!(level.getBlockEntity(pos) instanceof FactoryPanelBlockEntity be))
			return ItemStack.EMPTY;

		PanelSlot slot = FactoryPanelBlock.getTargetedSlot(pos, state, target.getLocation());
		FactoryPanelBehaviour behaviour = be.panels.get(slot);
		if (behaviour == null || !behaviour.isActive())
			return ItemStack.EMPTY;

		return FactoryGaugeDropPolicy.stackFor(behaviour);
	}
}

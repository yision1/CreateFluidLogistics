package com.yision.fluidlogistics.content.logistics.factoryGauge;

import com.simibubi.create.AllBlockEntityTypes;
import com.simibubi.create.api.event.BlockEntityBehaviourEvent;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelBehaviour;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelBlock.PanelSlot;

import net.minecraft.nbt.CompoundTag;

public final class FactoryGaugeBehaviourAttachment {
	private FactoryGaugeBehaviourAttachment() {
		throw new AssertionError("This class should not be instantiated");
	}

	public static void onAttachBehaviours(BlockEntityBehaviourEvent event) {
		event.forType(AllBlockEntityTypes.FACTORY_PANEL.get(), be -> {
			if (!FactoryGaugeHostHooks.isSupportedHost(be))
				return;
			for (PanelSlot slot : PanelSlot.values()) {
				FactoryPanelBehaviour old = be.panels.get(slot);
				if (old == null || old.getClass() != FactoryPanelBehaviour.class
					|| be.getBehaviour(FactoryPanelBehaviour.getTypeForSlot(slot)) != old)
					continue;

				ResourceFactoryPanelBehaviour replacement = new ResourceFactoryPanelBehaviour(be, slot);
				if (old.active && be.getLevel() != null) {
					CompoundTag carried = new CompoundTag();
					old.write(carried, be.getLevel().registryAccess(), false);
					replacement.read(carried, be.getLevel().registryAccess(), false);
				}
				be.panels.put(slot, replacement);
				event.attach(replacement);
			}
		});
	}
}

package com.yision.fluidlogistics.compat.emi;

import com.simibubi.create.content.logistics.stockTicker.StockKeeperRequestScreen;
import com.yision.fluidlogistics.content.logistics.fluidPackage.FluidPackageResourceType;

import dev.emi.emi.api.neoforge.NeoForgeEmiStack;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.EmiStackInteraction;
import net.createmod.catnip.data.Pair;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.fluids.FluidStack;

public final class EmiFluidStackProvider {
	private EmiFluidStackProvider() {
	}

	public static EmiStackInteraction forGhostSlotScreen(AbstractContainerScreen<?> gui, int x, int y) {
		for (int i = 36; i < gui.getMenu().slots.size(); i++) {
			Slot slot = gui.getMenu().slots.get(i);
			if (!slot.isActive()) {
				continue;
			}
			Rect2i area = new Rect2i(gui.getGuiLeft() + slot.x, gui.getGuiTop() + slot.y, 16, 16);
			if (!area.contains(x, y)) {
				continue;
			}
			ItemStack ghost = slot.getItem();
			FluidStack fluid = FluidPackageResourceType.getFluid(ghost);
			if (!fluid.isEmpty()) {
				return new EmiStackInteraction(NeoForgeEmiStack.of(fluid), null, false);
			}
		}
		return EmiStackInteraction.EMPTY;
	}

	static EmiStackInteraction forStockKeeper(StockKeeperRequestScreen screen, int x, int y) {
		ItemStack stack = screen.getHoveredIngredient(x, y)
			.map(Pair::getFirst)
			.orElse(ItemStack.EMPTY);
		if (stack.isEmpty()) {
			return EmiStackInteraction.EMPTY;
		}
		FluidStack fluid = FluidPackageResourceType.getFluid(stack);
		EmiStack ingredient = fluid.isEmpty() ? EmiStack.of(stack) : NeoForgeEmiStack.of(fluid);
		return new EmiStackInteraction(ingredient, null, false);
	}
}

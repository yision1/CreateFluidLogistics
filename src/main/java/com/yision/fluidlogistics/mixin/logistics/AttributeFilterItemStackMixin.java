package com.yision.fluidlogistics.mixin.logistics;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.logistics.filter.AttributeFilterWhitelistMode;
import com.simibubi.create.content.logistics.filter.FilterItemStack;
import com.simibubi.create.content.logistics.item.filter.attribute.ItemAttribute;
import com.yision.fluidlogistics.content.logistics.filter.attribute.FluidAttributeHelper;

import net.createmod.catnip.data.Pair;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import net.neoforged.neoforge.fluids.FluidStack;

@Mixin(FilterItemStack.AttributeFilterItemStack.class)
public abstract class AttributeFilterItemStackMixin extends FilterItemStack {
	@Shadow
	public AttributeFilterWhitelistMode whitelistMode;

	@Shadow
	public List<Pair<ItemAttribute, Boolean>> attributeTests;

	protected AttributeFilterItemStackMixin(ItemStack filter) {
		super(filter);
	}

	@WrapMethod(method = "test(Lnet/minecraft/world/level/Level;Lnet/neoforged/neoforge/fluids/FluidStack;Z)Z",
		remap = false)
	private boolean fluidlogistics$testFluidAttributes(Level world, FluidStack stack, boolean matchNBT,
		Operation<Boolean> original) {
		Boolean result = FluidAttributeHelper.testAttributes(world, stack, whitelistMode, attributeTests);
		return result != null ? result : original.call(world, stack, matchNBT);
	}
}

package com.yision.fluidlogistics.compat.jei;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

import com.yision.fluidlogistics.api.packager.PackageResources;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public final class JeiResourceIngredients {
	private static final Map<ResourceLocation, Function<ItemStack, ?>> HOVER_INGREDIENTS = new LinkedHashMap<>();

	private JeiResourceIngredients() {
	}

	public static <T> void registerHoverIngredient(ResourceLocation resourceType, Function<ItemStack, T> reader) {
		HOVER_INGREDIENTS.put(resourceType, reader);
	}

	public static Object hoverIngredient(ItemStack stack) {
		return PackageResources.findType(stack)
			.<Object>map(type -> {
				var reader = HOVER_INGREDIENTS.get(type.id());
				return reader == null ? stack : reader.apply(type.normalizeKey(stack.copy()));
			}).orElse(stack);
	}
}

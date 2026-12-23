package com.yision.fluidlogistics.compat.jei;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;

import com.simibubi.create.content.logistics.BigItemStack;
import com.yision.fluidlogistics.api.packager.PackageResources;

import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.ingredients.IIngredientType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public final class JeiResourceIngredients {
	private static final Map<IIngredientType<?>, Function<IRecipeSlotView, Stream<BigItemStack>>> ADAPTERS =
		new LinkedHashMap<>();

	private static final Map<ResourceLocation, Function<ItemStack, ?>> HOVER_INGREDIENTS = new LinkedHashMap<>();

	private JeiResourceIngredients() {
	}

	public static <T> void register(IIngredientType<T> type, Function<T, BigItemStack> reader) {
		ADAPTERS.put(type, slot -> slot.getIngredients(type).map(reader));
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

	public static Stream<BigItemStack> resources(IRecipeSlotView slot) {
		return ADAPTERS.values().stream().flatMap(adapter -> adapter.apply(slot))
			.filter(entry -> entry.count > 0)
			.flatMap(entry -> PackageResources.normalizeKey(entry.stack).stream()
				.map(key -> new BigItemStack(key, entry.count)));
	}
}

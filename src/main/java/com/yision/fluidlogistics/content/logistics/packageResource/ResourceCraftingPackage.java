package com.yision.fluidlogistics.content.logistics.packageResource;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.stockTicker.PackageOrder;
import com.yision.fluidlogistics.api.packager.PackageResource;
import com.yision.fluidlogistics.api.packager.PackageResourceType;
import com.yision.fluidlogistics.api.packager.PackageResources;

import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

public final class ResourceCraftingPackage {
	private ResourceCraftingPackage() {
	}

	public static boolean usesResourceAmounts(PackageOrder pattern) {
		return pattern.stacks().stream().anyMatch(ingredient -> !ingredient.stack.isEmpty()
			&& (ingredient.count != 1 || PackageResources.findType(ingredient.stack).isPresent()));
	}

	public static ItemStack tryCreate(List<BigItemStack> ingredients) {
		ItemStackHandler slots = new ItemStackHandler(PackageItem.SLOTS);
		List<PackageResource> resources = new ArrayList<>();
		boolean hasItems = false;
		for (BigItemStack ingredient : ingredients) {
			if (ingredient.stack.isEmpty()) {
				continue;
			}
			if (ingredient.count <= 0) {
				return ItemStack.EMPTY;
			}
			PackageResourceType type = PackageResources.findType(ingredient.stack).orElse(null);
			if (type == null) {
				ItemStack remainder = ItemHandlerHelper.insertItemStacked(
					slots, ingredient.stack.copyWithCount(ingredient.count), false);
				if (!remainder.isEmpty()) {
					return ItemStack.EMPTY;
				}
				hasItems = true;
			} else {
				ItemStack key = type.normalizeKey(ingredient.stack);
				resources.add(new PackageResource(type.id(), key, ingredient.count));
			}
		}
		if (!hasItems && resources.isEmpty()) {
			return ItemStack.EMPTY;
		}

		try {
			if (!hasItems && resources.size() == 1) {
				PackageResource resource = resources.getFirst();
				return PackageResources.createPackage(resource.key(), resource.amount());
			}
			ItemStack box = PackageItem.containing(slots);
			writeResources(box, resources);
			return box;
		} catch (IllegalArgumentException | UnsupportedOperationException exception) {
			return ItemStack.EMPTY;
		}
	}

	static void writeResources(ItemStack box, List<PackageResource> resources) {
		Map<PackageResourceType, List<PackageResource>> byType = new LinkedHashMap<>();
		for (PackageResource resource : resources) {
			PackageResourceType type = PackageResources.get(resource.typeId()).orElseThrow();
			byType.computeIfAbsent(type, ignored -> new ArrayList<>()).add(resource);
		}
		byType.forEach((type, contents) -> type.setPackageResources(box, List.copyOf(contents)));
	}
}

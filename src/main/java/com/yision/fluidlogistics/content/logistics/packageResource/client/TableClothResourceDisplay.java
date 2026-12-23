package com.yision.fluidlogistics.content.logistics.packageResource.client;

import java.util.Optional;

import org.jetbrains.annotations.ApiStatus;

import com.yision.fluidlogistics.api.packager.PackageResourceDisplay;
import com.yision.fluidlogistics.api.packager.PackageResources;

import net.minecraft.world.item.ItemStack;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
@ApiStatus.Internal
public final class TableClothResourceDisplay {
	private TableClothResourceDisplay() {
		throw new AssertionError("This class should not be instantiated");
	}

	public static Optional<ItemStack> createPackage(ItemStack carrierOrKey, int amount) {
		if (!PackageResources.isBootstrapped() || carrierOrKey == null || carrierOrKey.isEmpty() || amount <= 0) {
			return Optional.empty();
		}

		return PackageResources.findType(carrierOrKey).map(type -> {
			ItemStack key = type.normalizeKey(carrierOrKey.copy());
			ItemStack box = PackageResources.createPackage(key, Math.min(amount, type.maxPerPackage(key)));
			return type.display().packagePreview(box);
		});
	}

	public static Optional<String> formatAmount(
		ItemStack carrierOrKey, int amount, PackageResourceDisplay.Format format) {
		if (!PackageResources.isBootstrapped() || carrierOrKey == null || carrierOrKey.isEmpty() || amount <= 0) {
			return Optional.empty();
		}
		return PackageResources.formatAmount(carrierOrKey, amount, format);
	}
}

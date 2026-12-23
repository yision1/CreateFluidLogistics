package com.yision.fluidlogistics.content.logistics.factoryGauge;

import java.util.Optional;
import java.util.function.BiPredicate;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.Create;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelBehaviour;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelPosition;
import com.yision.fluidlogistics.FluidLogistics;
import com.yision.fluidlogistics.api.factorygauge.FactoryGaugeType;
import com.yision.fluidlogistics.api.packager.PackageResourceDisplay;
import com.yision.fluidlogistics.api.packager.PackageResources;
import com.yision.fluidlogistics.content.logistics.packageResource.ResourceRestockSettings;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class ResourceGaugeHelper {
	public static final int DEFAULT_RESTOCK_THRESHOLD = 0;
	public static final int DEFAULT_PROMISE_LIMIT = -1;
	public static final int DEFAULT_ADDITIONAL_STOCK = 0;

	private ResourceGaugeHelper() {
	}

	@Nullable
	static Optional<ItemStack> resolveFilter(FactoryGaugeType type, Level level, ItemStack candidate) {
		try {
			return type.filterResolver()
				.resolve(level, candidate.copyWithCount(1));
		} catch (RuntimeException e) {
			FluidLogistics.LOGGER
				.error("factory gauge filter resolver {} threw for candidate {}", type.id(),
					candidate.getItem(), e);
			return null;
		}
	}

	public static PackageResourceDisplay.FactoryPanelRestockPolicy policy(FactoryPanelBehaviour behaviour) {
		ItemStack filter = behaviour.getFilter();
		return PackageResources.displayOf(filter)
			.map(display -> display.factoryPanelRestockPolicy(filter))
			.orElseGet(PackageResourceDisplay.FactoryPanelRestockPolicy::standard);
	}

	public static boolean hasConfigurableSettings(FactoryPanelBehaviour behaviour) {
		return policy(behaviour).hasConfigurableSettings();
	}

	public static void applyPanelSetting(
		ServerPlayer player,
		FactoryPanelPosition panelPosition,
		BiPredicate<PackageResourceDisplay.FactoryPanelRestockPolicy, ResourceRestockSettings> updater) {
		FactoryPanelBehaviour behaviour = FactoryPanelBehaviour.at(player.level(), panelPosition);
		if (behaviour == null || !Create.LOGISTICS.mayInteract(behaviour.network, player)
			|| !(behaviour instanceof ResourceRestockSettings settings)) {
			return;
		}
		if (!updater.test(policy(behaviour), settings)) {
			return;
		}
		behaviour.resetTimerSlightly();
		behaviour.panelBE().notifyUpdate();
	}
}

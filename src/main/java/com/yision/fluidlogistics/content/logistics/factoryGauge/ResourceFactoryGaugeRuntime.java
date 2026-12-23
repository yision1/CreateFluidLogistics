package com.yision.fluidlogistics.content.logistics.factoryGauge;

import org.jetbrains.annotations.ApiStatus;

import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;

@ApiStatus.Internal
public final class ResourceFactoryGaugeRuntime {
	int lazyTickCounter = 40;
	boolean promisePrimed;
	int lastStored;
	int lastPromised;
	int lastUnloadedLinks;
	int remainingAdditionalStock;
	int requestTimer;
	ItemStack configFilter = ItemStack.EMPTY;
	ResourceFactoryGaugeConfig config;
	int configTargetAmount;
	int configRestockThreshold;
	int configPromiseLimit;
	int configAdditionalStock;

	public void reset() {
		lastStored = 0;
		lastPromised = 0;
		lastUnloadedLinks = 0;
		remainingAdditionalStock = 0;
		requestTimer = 0;
		configFilter = ItemStack.EMPTY;
		config = null;
	}

	void write(CompoundTag tag) {
		tag.putInt("LastStored", lastStored);
		tag.putInt("LastPromised", lastPromised);
		tag.putInt("LastUnloadedLinks", lastUnloadedLinks);
		tag.putInt("RemainingAdditionalStock", remainingAdditionalStock);
		tag.putInt("RequestTimer", requestTimer);
	}
}

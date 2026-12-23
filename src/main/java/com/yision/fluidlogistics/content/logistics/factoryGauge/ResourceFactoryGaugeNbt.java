package com.yision.fluidlogistics.content.logistics.factoryGauge;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelBlock.PanelSlot;
import com.simibubi.create.foundation.utility.CreateLang;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

@ApiStatus.Internal
public final class ResourceFactoryGaugeNbt {
	public static final String TYPE_KEY = "CFLGaugeType";
	public static final String STATE_KEY = "CFLResourceGauge";
	public static final String ENHANCEMENTS_VISIBLE_KEY = "EnhancementsVisible";

	private ResourceFactoryGaugeNbt() {
		throw new AssertionError("This class should not be instantiated");
	}

	public static String slotTagName(PanelSlot slot) {
		return CreateLang.asId(slot.name());
	}

	@Nullable
	public static ResourceLocation determineTypeId(CompoundTag rawSlotTag) {
		String id = rawSlotTag.getString(TYPE_KEY);
		return id.isEmpty() ? null : ResourceLocation.tryParse(id);
	}

	public static void writeTypeAndSettings(CompoundTag panelTag, ResourceLocation typeId,
		int restockThreshold, int promiseLimit, int additionalStock, boolean enhancementsVisible) {
		panelTag.putString(TYPE_KEY, typeId.toString());
		CompoundTag stateTag = new CompoundTag();
		stateTag.putInt("RestockThreshold", restockThreshold);
		stateTag.putInt("PromiseLimit", promiseLimit);
		stateTag.putInt("AdditionalStock", additionalStock);
		stateTag.putBoolean(ENHANCEMENTS_VISIBLE_KEY, enhancementsVisible);
		panelTag.put(STATE_KEY, stateTag);
	}

	static void readResourceState(CompoundTag rawSlotTag, ResourceFactoryPanelBehaviour panel) {
		CompoundTag stateTag = rawSlotTag.getCompound(STATE_KEY);

		int threshold = stateTag.contains("RestockThreshold", Tag.TAG_INT) ? stateTag.getInt("RestockThreshold")
			: ResourceGaugeHelper.DEFAULT_RESTOCK_THRESHOLD;
		int promiseLimit = stateTag.contains("PromiseLimit", Tag.TAG_INT) ? stateTag.getInt("PromiseLimit")
			: ResourceGaugeHelper.DEFAULT_PROMISE_LIMIT;
		int additionalStock = stateTag.contains("AdditionalStock", Tag.TAG_INT) ? stateTag.getInt("AdditionalStock")
			: ResourceGaugeHelper.DEFAULT_ADDITIONAL_STOCK;

		panel.fluidlogistics$setRestockThreshold(threshold);
		panel.fluidlogistics$setPromiseLimit(promiseLimit);
		panel.fluidlogistics$setAdditionalStock(additionalStock);
		panel.fluidlogistics$setEnhancementsVisible(stateTag.getBoolean(ENHANCEMENTS_VISIBLE_KEY));

		int remainingAdditionalStock = stateTag.contains("RemainingAdditionalStock", Tag.TAG_INT)
			? stateTag.getInt("RemainingAdditionalStock")
			: ResourceGaugeHelper.DEFAULT_ADDITIONAL_STOCK;
		panel.resourceRuntime.remainingAdditionalStock = ResourceGaugeHelper.policy(panel)
			.clampAdditionalStock(remainingAdditionalStock);
		panel.resourceRuntime.lastStored = stateTag.getInt("LastStored");
		panel.resourceRuntime.lastPromised = stateTag.getInt("LastPromised");
		panel.resourceRuntime.lastUnloadedLinks = stateTag.getInt("LastUnloadedLinks");
		panel.resourceRuntime.requestTimer = stateTag.getInt("RequestTimer");
	}

	public static void writeRuntimeState(CompoundTag panelTag, ResourceFactoryGaugeRuntime runtime) {
		CompoundTag stateTag = panelTag.getCompound(STATE_KEY);
		runtime.write(stateTag);
		panelTag.put(STATE_KEY, stateTag);
	}
}

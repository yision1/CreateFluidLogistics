package com.yision.fluidlogistics.mixin.logistics;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelBehaviour;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelConnection;
import com.yision.fluidlogistics.content.logistics.factoryGauge.ResourceFactoryGaugeEnvironment;
import com.yision.fluidlogistics.content.logistics.factoryGauge.ResourceFactoryPanelBehaviour;

@Mixin(FactoryPanelBehaviour.class)
public abstract class FactoryPanelBehaviourMixin {
	@Inject(method = "tickRequests", at = @At(value = "NEW", target = "Ljava/util/HashMap;"),
		cancellable = true, remap = false)
	private void fluidlogistics$requestResourceIngredients(CallbackInfo ci) {
		if (!((Object) this instanceof ResourceFactoryPanelBehaviour panel))
			return;
		for (FactoryPanelConnection connection : panel.targetedBy.values()) {
			FactoryPanelBehaviour source = FactoryPanelBehaviour.at(panel.getWorld(), connection);
			if (source instanceof ResourceFactoryPanelBehaviour resource && resource.isResourceGauge()) {
				ResourceFactoryGaugeEnvironment.INSTANCE.executeRecipeRequest(panel);
				ci.cancel();
				return;
			}
		}
	}
}

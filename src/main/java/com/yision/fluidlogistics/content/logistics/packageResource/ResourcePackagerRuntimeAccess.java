package com.yision.fluidlogistics.content.logistics.packageResource;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.yision.fluidlogistics.api.packager.ResourcePackager;

@ApiStatus.Internal
public interface ResourcePackagerRuntimeAccess {
	@Nullable
	ResourcePackagerRuntime fluidlogistics$getResourceRuntime();

	ResourcePackagerRuntime fluidlogistics$bindResourceRuntime(ResourcePackager packager);

	void fluidlogistics$setResourceSummary(@Nullable InventorySummary summary);
}

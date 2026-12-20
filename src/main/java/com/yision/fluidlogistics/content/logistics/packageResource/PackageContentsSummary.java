package com.yision.fluidlogistics.content.logistics.packageResource;

import java.util.HashMap;
import java.util.Map;

import com.simibubi.create.content.logistics.BigItemStack;
import com.yision.fluidlogistics.api.packager.PackageInspection;
import com.yision.fluidlogistics.api.packager.PackageResource;
import com.yision.fluidlogistics.api.packager.PackageResources;

final class PackageContentsSummary {
	private final Map<PackageResourceKey, Long> resources = new HashMap<>();
	private final OrdinaryItemSummary items = new OrdinaryItemSummary();

	void add(PackageInspection inspection) {
		add(inspection, 1);
	}

	void add(PackageInspection inspection, int packageCount) {
		for (PackageResource resource : inspection.resources()) {
			add(resource, packageCount);
		}
		inspection.ordinaryItems().forEach(item ->
			items.add(item, Math.multiplyExact(item.getCount(), packageCount)));
	}

	void add(PackageResource resource, int packageCount) {
		PackageResourceKey key = PackageResources.keyOf(resource.key()).orElseThrow();
		resources.merge(key, Math.multiplyExact((long) resource.amount(), packageCount), Math::addExact);
	}

	boolean matches(PackageContentsSummary other) {
		if (!resources.equals(other.resources) || items.getStacks().size() != other.items.getStacks().size()) {
			return false;
		}
		for (BigItemStack stack : items.getStacks()) {
			if (other.items.getCountOf(stack.stack) != stack.count) {
				return false;
			}
		}
		return true;
	}
}

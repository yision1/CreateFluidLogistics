package com.yision.fluidlogistics.content.logistics.packageResource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.box.PackageItem.PackageOrderData;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.stockTicker.PackageOrder;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts.CraftingEntry;
import com.yision.fluidlogistics.api.packager.PackageInspection;
import com.yision.fluidlogistics.api.packager.PackageResource;
import com.yision.fluidlogistics.api.packager.PackageResourceType;
import com.yision.fluidlogistics.api.packager.PackageResources;
import com.yision.fluidlogistics.datacomponent.PackageFluidContents;
import com.yision.fluidlogistics.migration.item.LegacyFluidKeyMigration;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.items.ItemStackHandler;

public final class ResourceRepackagingPlan {
	private final List<Group> groups = new ArrayList<>();
	private final Contents expected = new Contents();
	private final List<CraftingEntry> unfinishedCrafts = new ArrayList<>();
	private PackageOrderWithCrafts context;

	public ResourceRepackagingPlan(int orderId, List<PackageInspection> inspections) {
		List<PackageInspection> sorted = new ArrayList<>(inspections);
		sorted.sort(Comparator
			.comparingInt((PackageInspection inspection) -> orderData(inspection).linkIndex())
			.thenComparingInt(inspection -> orderData(inspection).fragmentIndex()));
		Map<DataComponentPatch, List<PackageInspection>> inputs = new LinkedHashMap<>();
		for (PackageInspection inspection : sorted) {
			expected.add(inspection);
			ItemStack source = inspection.packageStack();
			PackageOrderWithCrafts sourceContext = LegacyFluidKeyMigration.normalizeOrderContext(
				PackageItem.getOrderContext(source));
			if (sourceContext != null) {
				if (context != null && !context.equals(sourceContext)) {
					throw new IllegalArgumentException("conflicting resource order contexts");
				}
				context = sourceContext;
			}
			List<ItemStack> split = PackageResources.splitPackage(source);
			if (split.isEmpty()) {
				throw new IllegalStateException("resource package split produced no output");
			}
			Contents before = new Contents();
			before.add(inspection);
			Contents after = new Contents();
			for (ItemStack box : split) {
				if (!PackageItem.isPackage(box) || box.getCount() != 1) {
					throw new IllegalStateException("resource package split produced an invalid package");
				}
				PackageInspection result = PackageResources.inspectPackage(box);
				if (result.hasResources() && (!result.canonical() || result.hasOrdinaryItems())) {
					throw new IllegalStateException("resource package split left a noncanonical payload");
				}
				after.add(result);
				PackageResourceType type = result.hasResources()
					? PackageResources.get(result.resources().getFirst().typeId()).orElseThrow() : null;
				inputs.computeIfAbsent(metadataOf(box, type), ignored -> new ArrayList<>()).add(result);
			}
			if (!before.matches(after)) {
				throw new IllegalStateException("resource package split changed its contents");
			}
		}

		List<CraftingEntry> crafts = context == null ? List.of() : context.orderedCrafts();
		List<InventorySummary> ingredients = new ArrayList<>();
		Map<PackageOrder, ItemStack> recipeBoxes = new IdentityHashMap<>();
		int[] remainingCrafts = new int[crafts.size()];
		for (int index = 0; index < crafts.size(); index++) {
			CraftingEntry craft = crafts.get(index);
			if (craft.count() < 0) {
				throw new IllegalArgumentException("negative crafting count");
			}
			InventorySummary required = new InventorySummary();
			for (BigItemStack item : craft.pattern().stacks()) {
				if (item.stack.isEmpty()) {
					continue;
				}
				if (item.count <= 0) {
					throw new IllegalArgumentException("non-positive crafting ingredient count");
				}
				required.add(item);
			}
			if (required.getStacks().isEmpty()) {
				throw new IllegalArgumentException("empty crafting pattern");
			}
			ingredients.add(required);
			if (ResourceCraftingPackage.usesResourceAmounts(craft.pattern())) {
				ItemStack box = ResourceCraftingPackage.tryCreate(craft.pattern().stacks());
				if (box.isEmpty()) {
					continue;
				}
				recipeBoxes.put(craft.pattern(), box);
			}
			remainingCrafts[index] = craft.count();
		}

		for (var input : inputs.entrySet()) {
			InventorySummary available = new InventorySummary();
			Map<PackageResourceKey, ResourceTotal> totals = new LinkedHashMap<>();
			for (PackageInspection inspection : input.getValue()) {
				inspection.ordinaryItems().forEach(available::add);
				for (PackageResource resource : inspection.resources()) {
					PackageResourceKey key = PackageResources.keyOf(resource.key()).orElseThrow();
					totals.merge(key, new ResourceTotal(resource, resource.amount()), (first, second) ->
						new ResourceTotal(first.resource(), Math.addExact(first.amount(), second.amount())));
				}
			}
			List<BigItemStack> ordered = context == null ? List.of() : context.stacks().stream()
				.filter(item -> PackageResources.findType(item.stack).isEmpty()
					&& available.getCountOf(item.stack) > 0)
				.map(item -> new BigItemStack(item.stack.copy(), item.count))
				.toList();
			if (ordered.isEmpty()) {
				ordered = available.getStacks().stream()
					.map(item -> new BigItemStack(item.stack.copy(), item.count))
					.toList();
			}
			List<CraftingEntry> groupCrafts = new ArrayList<>();
			Map<PackageOrder, ItemStack> groupBoxes = new IdentityHashMap<>();
			for (int index = 0; index < crafts.size(); index++) {
				int count = remainingCrafts[index];
				for (BigItemStack ingredient : ingredients.get(index).getStacks()) {
					PackageResourceKey key = PackageResources.keyOf(ingredient.stack).orElse(null);
					ResourceTotal resource = totals.get(key);
					long amount = key == null ? available.getCountOf(ingredient.stack)
						: resource == null ? 0 : resource.amount();
					count = (int) Math.min(count, amount / ingredient.count);
				}
				if (count == 0) {
					continue;
				}
				PackageOrder pattern = crafts.get(index).pattern();
				groupCrafts.add(new CraftingEntry(pattern, count));
				if (recipeBoxes.containsKey(pattern)) {
					groupBoxes.put(pattern, recipeBoxes.get(pattern));
				}
				remainingCrafts[index] -= count;
				for (BigItemStack item : ingredients.get(index).getStacks()) {
					PackageResourceKey key = PackageResources.keyOf(item.stack).orElse(null);
					if (key == null) {
						available.add(item.stack, -Math.multiplyExact(item.count, count));
					} else {
						ResourceTotal resource = totals.get(key);
						long remaining = resource.amount() - (long) item.count * count;
						totals.put(key, new ResourceTotal(resource.resource(), remaining));
					}
				}
			}
			if (ordered.isEmpty() && !groupCrafts.isEmpty()) {
				ordered = groupCrafts.getFirst().pattern().stacks();
			}
			groups.add(new Group(orderId, input.getKey(), input.getValue(), totals, groupBoxes,
				new PackageOrderWithCrafts(new PackageOrder(ordered), groupCrafts)));
		}
		for (int index = 0; index < crafts.size(); index++) {
			if (remainingCrafts[index] > 0) {
				unfinishedCrafts.add(new CraftingEntry(crafts.get(index).pattern(), remainingCrafts[index]));
			}
		}
	}

	public List<Group> groups() {
		return groups;
	}

	public List<BigItemStack> finish(int orderId, List<BigItemStack> recipes, List<BigItemStack> remainder) {
		PackageOrderWithCrafts remainderContext = context;
		if (context != null && !context.orderedCrafts().isEmpty() && !remainder.isEmpty()) {
			InventorySummary contents = new InventorySummary();
			for (BigItemStack entry : remainder) {
				PackageInspection inspection = PackageResources.inspectPackage(entry.stack);
				inspection.ordinaryItems().forEach(contents::add);
				inspection.resources().forEach(resource -> contents.add(resource.key(), resource.amount()));
			}
			remainderContext = new PackageOrderWithCrafts(new PackageOrder(contents.getStacks()), unfinishedCrafts);
		}
		for (int index = 0; index < remainder.size(); index++) {
			boolean last = index == remainder.size() - 1;
			PackageItem.setOrder(remainder.get(index).stack, orderId, 0, true, index, last,
				last ? remainderContext : null);
		}
		List<BigItemStack> result = new ArrayList<>(recipes);
		result.addAll(remainder);
		Contents actual = new Contents();
		for (BigItemStack entry : result) {
			if (entry.count <= 0 || !PackageItem.isPackage(entry.stack) || entry.stack.getCount() != 1) {
				throw new IllegalStateException("resource repack produced an invalid package");
			}
			actual.add(PackageResources.inspectPackage(entry.stack), entry.count);
		}
		if (!expected.matches(actual)) {
			throw new IllegalStateException("resource repack changed its contents");
		}
		return List.copyOf(result);
	}

	public static final class Group {
		private final DataComponentPatch metadata;
		private final List<ItemStack> packages = new ArrayList<>();
		private final List<List<PackageResource>> resourcePackages = new ArrayList<>();
		private final Set<ItemStack> recipes = Collections.newSetFromMap(new IdentityHashMap<>());
		private final Map<PackageOrder, ItemStack> recipeBoxes;
		private int resourceIndex;

		private Group(int orderId, DataComponentPatch metadata, List<PackageInspection> inputs,
			Map<PackageResourceKey, ResourceTotal> totals, Map<PackageOrder, ItemStack> recipeBoxes,
			PackageOrderWithCrafts context) {
			this.metadata = metadata;
			this.recipeBoxes = recipeBoxes;
			for (PackageInspection input : inputs) {
				ItemStack box = input.packageStack();
				box.remove(AllDataComponents.PACKAGE_ORDER_DATA);
				packages.add(box);
			}
			PackageItem.setOrder(packages.getLast(), orderId, 0, true, 0, true, context);
			List<PackageResource> target = null;
			int amount = 0;
			int capacity = Integer.MAX_VALUE;
			for (ResourceTotal total : totals.values()) {
				PackageResource resource = total.resource();
				int maximum = PackageResources.get(resource.typeId()).orElseThrow().maxPerPackage(resource.key());
				if (maximum <= 0) {
					throw new IllegalArgumentException("non-positive resource package capacity");
				}
				long remaining = total.amount();
				while (remaining > 0) {
					if (target == null || amount >= Math.min(capacity, maximum)
						|| target.size() >= PackageFluidContents.MAX_FLUIDS) {
						target = new ArrayList<>();
						resourcePackages.add(target);
						amount = 0;
						capacity = maximum;
					}
					capacity = Math.min(capacity, maximum);
					int transferred = (int) Math.min(remaining, capacity - amount);
					target.add(new PackageResource(resource.typeId(), resource.key(), transferred));
					amount += transferred;
					remaining -= transferred;
				}
			}
		}

		public List<ItemStack> packages() {
			return packages;
		}

		public boolean hasResourceRecipes() {
			return !recipeBoxes.isEmpty();
		}

		@Nullable
		public BigItemStack createResourceRecipe(CraftingEntry craft, InventorySummary summary, RandomSource random) {
			ItemStack recipeBox = recipeBoxes.get(craft.pattern());
			if (recipeBox == null) {
				return null;
			}
			for (BigItemStack item : craft.pattern().stacks()) {
				if (!item.stack.isEmpty() && PackageResources.findType(item.stack).isEmpty()) {
					summary.add(item.stack, -Math.multiplyExact(item.count, craft.count()));
				}
			}
			ItemStack box = recipeBox.copy();
			int orderId;
			do {
				orderId = random.nextInt();
			} while (orderId == -1);
			PackageItem.setOrder(box, orderId, 0, true, 0, true,
				PackageOrderWithCrafts.singleRecipe(craft.pattern().stacks()));
			return new BigItemStack(box, craft.count());
		}

		public void decorateRecipes(List<BigItemStack> output) {
			for (BigItemStack entry : output) {
				entry.stack.applyComponents(metadata);
				recipes.add(entry.stack);
			}
		}

		public ItemStack packRemainingResources(ItemStack box) {
			box.applyComponents(metadata);
			if (resourceIndex < resourcePackages.size()) {
				ResourceCraftingPackage.writeResources(box, resourcePackages.get(resourceIndex++));
			}
			return box;
		}

		public void appendRemaining(List<BigItemStack> output) {
			while (resourceIndex < resourcePackages.size()) {
				ItemStack box = PackageItem.containing(new ItemStackHandler(PackageItem.SLOTS));
				output.add(new BigItemStack(packRemainingResources(box), 1));
			}
		}

		public void collect(List<BigItemStack> output, List<BigItemStack> recipeOutput, List<BigItemStack> remainder) {
			for (BigItemStack entry : output) {
				if (recipes.contains(entry.stack)) {
					recipeOutput.add(entry);
				} else {
					if (entry.count != 1) {
						throw new IllegalStateException("ordinary remainder has multiple packages");
					}
					remainder.add(entry);
				}
			}
		}
	}

	private record ResourceTotal(PackageResource resource, long amount) {
	}

	private static DataComponentPatch metadataOf(ItemStack packageStack, PackageResourceType type) {
		boolean emptyAddress = PackageItem.getAddress(packageStack).isEmpty();
		return packageStack.getComponentsPatch().forget(component ->
			component == AllDataComponents.PACKAGE_CONTENTS || component == AllDataComponents.PACKAGE_ORDER_DATA
				|| component == AllDataComponents.PACKAGE_ADDRESS && emptyAddress
				|| type != null && type.packageComponents().contains(component));
	}

	private static PackageOrderData orderData(PackageInspection inspection) {
		return inspection.packageStack().get(AllDataComponents.PACKAGE_ORDER_DATA);
	}

	private static final class Contents {
		private final Map<PackageResourceKey, Long> resources = new HashMap<>();
		private final InventorySummary items = new InventorySummary();

		private void add(PackageInspection inspection) {
			add(inspection, 1);
		}

		private void add(PackageInspection inspection, int packageCount) {
			for (PackageResource resource : inspection.resources()) {
				PackageResourceKey key = PackageResources.keyOf(resource.key()).orElseThrow();
				resources.merge(key, Math.multiplyExact((long) resource.amount(), packageCount), Math::addExact);
			}
			inspection.ordinaryItems().forEach(item ->
				items.add(item, Math.multiplyExact(item.getCount(), packageCount)));
		}

		private boolean matches(Contents other) {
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
}

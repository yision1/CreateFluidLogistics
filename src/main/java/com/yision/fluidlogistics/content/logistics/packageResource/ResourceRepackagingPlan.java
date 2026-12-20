package com.yision.fluidlogistics.content.logistics.packageResource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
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

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.items.ItemStackHandler;

public final class ResourceRepackagingPlan {
	private final int orderId;
	private final List<Group> groups = new ArrayList<>();
	private final PackageContentsSummary expected = new PackageContentsSummary();
	private final List<CraftingEntry> unfinishedCrafts = new ArrayList<>();
	private PackageOrderWithCrafts context;

	@Nullable
	public static ResourceRepackagingPlan prepare(int orderId, List<ItemStack> packages) {
		List<Input> inputs = new ArrayList<>(packages.size());
		boolean requiresRepack = false;
		for (ItemStack stack : packages) {
			PackageInspection inspection = PackageResources.inspectPackage(stack);
			inputs.add(new Input(inspection, stack.get(AllDataComponents.PACKAGE_ORDER_DATA)));
			if (!requiresRepack)
				requiresRepack = inspection.hasResources() || hasResourceRecipe(stack);
		}
		return requiresRepack ? new ResourceRepackagingPlan(orderId, inputs) : null;
	}

	private static boolean hasResourceRecipe(ItemStack stack) {
		PackageOrderWithCrafts context = PackageItem.getOrderContext(stack);
		return context != null && context.orderedCrafts().stream()
			.anyMatch(craft -> ResourceCraftingPackage.usesResourceAmounts(craft.pattern()));
	}

	private ResourceRepackagingPlan(int orderId, List<Input> sorted) {
		this.orderId = orderId;
		sorted.sort(Comparator.comparingInt((Input input) -> input.order().linkIndex())
			.thenComparingInt(input -> input.order().fragmentIndex()));
		Map<DataComponentPatch, List<PackageInspection>> inputs = new LinkedHashMap<>();
		for (Input input : sorted) {
			PackageInspection inspection = input.inspection();
			expected.add(inspection);
			ItemStack source = inspection.packageStack();
			PackageOrderWithCrafts sourceContext = PackageOrderNormalizer.normalizeOrderContext(
				PackageItem.getOrderContext(source));
			if (sourceContext != null) {
				if (context != null && !context.equals(sourceContext)) {
					throw new IllegalArgumentException("conflicting resource order contexts");
				}
				context = sourceContext;
			}
			var split = PackageResourceRegistry.INSTANCE.splitForProcessing(source, inspection);
			if (split.unchanged() == inspection) {
				addInput(inputs, split.parts().getFirst(), inspection);
				continue;
			}
			if (split.parts().isEmpty()) {
				throw new IllegalStateException("resource package split produced no output");
			}
			PackageContentsSummary before = new PackageContentsSummary();
			before.add(inspection);
			PackageContentsSummary after = new PackageContentsSummary();
			for (ItemStack box : split.parts()) {
				if (!PackageItem.isPackage(box) || box.getCount() != 1) {
					throw new IllegalStateException("resource package split produced an invalid package");
				}
				PackageInspection result = PackageResources.inspectPackage(box);
				if (result.hasResources() && (!result.canonical() || result.hasOrdinaryItems())) {
					throw new IllegalStateException("resource package split left a noncanonical payload");
				}
				after.add(result);
				addInput(inputs, box, result);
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
			remainingCrafts[index] = craft.count();
			if (ResourceCraftingPackage.usesResourceAmounts(craft.pattern())) {
				ItemStack box = ResourceCraftingPackage.tryCreate(craft.pattern().stacks());
				recipeBoxes.put(craft.pattern(), box);
			}
		}

		for (var input : inputs.entrySet()) {
			InventorySummary available = new OrdinaryItemSummary();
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
				PackageOrder pattern = crafts.get(index).pattern();
				ItemStack recipeBox = recipeBoxes.get(pattern);
				if (recipeBox != null && recipeBox.isEmpty()) {
					continue;
				}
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
				groupCrafts.add(new CraftingEntry(pattern, count));
				if (recipeBox != null) {
					groupBoxes.put(pattern, recipeBox);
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

	public int orderId() {
		return orderId;
	}

	public List<Group> groups() {
		return groups;
	}

	public List<BigItemStack> finish(List<BigItemStack> recipes, List<BigItemStack> remainder) {
		if (!unfinishedCrafts.isEmpty() && remainder.isEmpty()) {
			throw new IllegalStateException("unfinished crafts have no remainder package");
		}
		PackageOrderWithCrafts remainderContext = context;
		if (context != null && !context.orderedCrafts().isEmpty() && !remainder.isEmpty()) {
			InventorySummary contents = new OrdinaryItemSummary();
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
		PackageContentsSummary actual = new PackageContentsSummary();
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
		private final List<ResourceTotal> remainingResources;
		private final Set<ItemStack> recipes = Collections.newSetFromMap(new IdentityHashMap<>());
		private final Map<PackageOrder, ItemStack> recipeBoxes;
		private final List<CraftingEntry> allocatedCrafts;

		private Group(int orderId, DataComponentPatch metadata, List<PackageInspection> inputs,
			Map<PackageResourceKey, ResourceTotal> totals, Map<PackageOrder, ItemStack> recipeBoxes,
			PackageOrderWithCrafts context) {
			allocatedCrafts = context.orderedCrafts();
			this.metadata = metadata;
			this.recipeBoxes = recipeBoxes;
			for (PackageInspection input : inputs) {
				if (input.hasResources() && !input.hasOrdinaryItems() && input != inputs.getLast())
					continue;
				ItemStack box = input.packageStack();
				box.remove(AllDataComponents.PACKAGE_ORDER_DATA);
				packages.add(box);
			}
			PackageItem.setOrder(packages.getLast(), orderId, 0, true, 0, true, context);
			remainingResources = new ArrayList<>(totals.values());
			remainingResources.removeIf(total -> total.amount() == 0);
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
			return addRemainingResources(box, false);
		}

		private ItemStack addRemainingResources(ItemStack box, boolean emptyBox) {
			PackageResource singleResource = null;
			int added = 0;
			var iterator = remainingResources.listIterator();
			while (iterator.hasNext()) {
				ResourceTotal total = iterator.next();
				PackageResource resource = total.resource();
				PackageResourceType type = PackageResources.get(resource.typeId()).orElseThrow();
				int maximum = type.maxPerPackage(resource.key());
				if (maximum <= 0) {
					throw new IllegalArgumentException("non-positive package capacity for " + type.id());
				}
				int amount = (int) Math.min(total.amount(), Math.min(maximum, BigItemStack.INF));
				int combined = Math.min(amount, type.remainingCombinedCapacity(box.copy(), resource.key()));
				ItemStack candidate = ItemStack.EMPTY;
				if (combined > 0 && !(emptyBox && added == 0 && !iterator.hasNext())) {
					candidate = ResourceCraftingPackage.tryWrite(box,
						List.of(new PackageResource(type.id(), resource.key(), combined)));
				}
				if (candidate.isEmpty()) {
					if (!emptyBox || added != 0) {
						continue;
					}
					box = PackageResources.createPackage(resource.key(), amount);
					box.applyComponents(metadata);
				} else {
					box = candidate;
					amount = combined;
				}
				if (total.amount() == amount) {
					iterator.remove();
				} else {
					iterator.set(new ResourceTotal(resource, total.amount() - amount));
				}
				if (candidate.isEmpty()) {
					return box;
				}
				added++;
				if (emptyBox && added == 1) {
					singleResource = new PackageResource(type.id(), resource.key(), amount);
				}
			}
			if (emptyBox && added == 1) {
				box = PackageResources.createPackage(singleResource.key(), singleResource.amount());
				box.applyComponents(metadata);
			}
			return box;
		}

		public void appendRemaining(List<BigItemStack> output) {
			while (!remainingResources.isEmpty()) {
				ItemStack box = PackageItem.containing(new ItemStackHandler(PackageItem.SLOTS));
				box.applyComponents(metadata);
				output.add(new BigItemStack(addRemainingResources(box, true), 1));
			}
		}

		public void collect(List<BigItemStack> output, List<BigItemStack> recipeOutput, List<BigItemStack> remainder) {
			int completed = 0;
			for (BigItemStack entry : output) {
				if (recipes.contains(entry.stack)) {
					CraftingEntry expectedCraft = allocatedCrafts.get(completed++);
					PackageOrderWithCrafts actual = PackageItem.getOrderContext(entry.stack);
					if (entry.count != expectedCraft.count() || !PackageOrderWithCrafts.hasCraftingInformation(actual)
						|| actual.orderedCrafts().getFirst().count() != 1
						|| !actual.getCraftingInformation().equals(expectedCraft.pattern().stacks())) {
						throw new IllegalStateException("generated package does not match its allocated recipe");
					}
					recipeOutput.add(entry);
				} else {
					if (entry.count != 1) {
						throw new IllegalStateException("ordinary remainder has multiple packages");
					}
					remainder.add(entry);
				}
			}
			if (completed != allocatedCrafts.size()) {
				throw new IllegalStateException("missing allocated recipe package");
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

	private record Input(PackageInspection inspection, PackageOrderData order) {
	}

	private static void addInput(Map<DataComponentPatch, List<PackageInspection>> inputs, ItemStack box,
		PackageInspection inspection) {
		PackageResourceType type = inspection.hasResources()
			? PackageResources.get(inspection.resources().getFirst().typeId()).orElseThrow() : null;
		inputs.computeIfAbsent(metadataOf(box, type), ignored -> new ArrayList<>()).add(inspection);
	}
}

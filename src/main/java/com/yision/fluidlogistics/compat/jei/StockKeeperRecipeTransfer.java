package com.yision.fluidlogistics.compat.jei;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.stockTicker.CraftableBigItemStack;
import com.simibubi.create.content.logistics.stockTicker.StockKeeperRequestMenu;
import com.simibubi.create.content.logistics.stockTicker.StockKeeperRequestScreen;
import com.simibubi.create.foundation.utility.CreateLang;
import com.yision.fluidlogistics.api.packager.PackageResourceCrafting;
import com.yision.fluidlogistics.api.packager.PackageResourceCraftingData;
import com.yision.fluidlogistics.api.packager.PackageResources;
import com.yision.fluidlogistics.content.logistics.stockTicker.ResourceCraftableBigItemStack;
import com.yision.fluidlogistics.content.logistics.stockTicker.StockKeeperOrderItems;
import com.yision.fluidlogistics.content.logistics.stockTicker.StockKeeperResourceInput;

import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.common.transfer.RecipeTransferErrorInternal;
import mezz.jei.library.transfer.RecipeTransferErrorTooltip;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;

public final class StockKeeperRecipeTransfer {
	private StockKeeperRecipeTransfer() {
	}

	@Nullable
	public static IRecipeTransferError transfer(StockKeeperRequestMenu container, Recipe<?> recipe,
		IRecipeSlotsView recipeSlots, Player player, boolean maxTransfer, boolean doTransfer) {
		if (!(container.screenReference instanceof StockKeeperRequestScreen screen)) {
			return RecipeTransferErrorInternal.INSTANCE;
		}

		InventorySummary summary = screen.getMenu().contentHolder.getLastClientsideStockSnapshotAsSummary();
		if (summary == null) {
			return RecipeTransferErrorInternal.INSTANCE;
		}

		List<BigItemStack> selectedRequirements = selectRequirements(recipeSlots, summary, screen.itemsToOrder);
		if (selectedRequirements.isEmpty()) {
			return new RecipeTransferErrorTooltip(CreateLang.translate("gui.stock_keeper.not_in_stock").component());
		}

		OutputTarget outputTarget = getOutputTarget(recipeSlots, player, recipe);
		if (outputTarget == null) {
			return new RecipeTransferErrorTooltip(
				CreateLang.translate("gui.stock_keeper.recipe_result_empty").component());
		}

		if (hasRecipeEntry(screen, recipe)) {
			return new RecipeTransferErrorTooltip(
				CreateLang.translate("gui.stock_keeper.already_ordering_recipe").component());
		}

		if (!StockKeeperOrderItems.canFit(screen.itemsToOrder, selectedRequirements)) {
			return new RecipeTransferErrorTooltip(CreateLang.translate("gui.stock_keeper.slots_full").component());
		}

		int requestedSets = maxTransfer
			? Math.max(1, Mth.ceil(outputTarget.transferLimit() / (float) outputTarget.outputCount()))
			: 1;
		int craftableSets = StockKeeperResourceInput.availableSets(selectedRequirements, summary,
			screen.itemsToOrder, Integer.MAX_VALUE);
		int setsToAdd = Math.min(requestedSets, craftableSets);
		if (craftableSets == Integer.MAX_VALUE || setsToAdd <= 0) {
			return new RecipeTransferErrorTooltip(CreateLang.translate("gui.stock_keeper.not_in_stock").component());
		}

		if (!doTransfer) {
			return null;
		}

		CraftableBigItemStack craftableEntry = new ResourceCraftableBigItemStack(outputTarget.displayStack().copy(),
			recipe);
		PackageResourceCrafting.set(craftableEntry, new PackageResourceCraftingData(
			outputTarget.outputCount(), outputTarget.transferLimit(), selectedRequirements));
		screen.recipesToOrder.add(craftableEntry);
		screen.requestCraftable(craftableEntry, outputTarget.outputCount() * setsToAdd);

		screen.searchBox.setValue("");
		screen.refreshSearchNextTick = true;
		return null;
	}

	public static boolean hasResourceIngredients(IRecipeSlotsView recipeSlots) {
		return hasResourceIngredients(recipeSlots, RecipeIngredientRole.INPUT)
			|| hasResourceIngredients(recipeSlots, RecipeIngredientRole.OUTPUT);
	}

	private static boolean hasResourceIngredients(IRecipeSlotsView recipeSlots,
		RecipeIngredientRole role) {
		for (IRecipeSlotView slotView : recipeSlots.getSlotViews(role)) {
			if (JeiResourceIngredients.resources(slotView).findAny().isPresent()) {
				return true;
			}
		}
		return false;
	}

	@Nullable
	private static OutputTarget getOutputTarget(IRecipeSlotsView recipeSlots, Player player,
		Recipe<?> recipe) {
		for (IRecipeSlotView slotView : recipeSlots.getSlotViews(RecipeIngredientRole.OUTPUT)) {
			Optional<ItemStack> itemOutput = slotView.getItemStacks()
				.filter(stack -> !stack.isEmpty())
				.findFirst();
			if (itemOutput.isPresent()) {
				return OutputTarget.forItem(itemOutput.get());
			}

			Optional<BigItemStack> resource = JeiResourceIngredients.resources(slotView).findFirst();
			if (resource.isPresent()) {
				BigItemStack entry = resource.get();
				return new OutputTarget(entry.stack, entry.count,
					PackageResources.findType(entry.stack).orElseThrow().maxPerPackage(entry.stack));
			}
		}

		ItemStack result = recipe.getResultItem(player.level().registryAccess());
		if (result.isEmpty()) {
			return null;
		}

		return OutputTarget.forItem(result);
	}

	private static List<BigItemStack> selectRequirements(IRecipeSlotsView recipeSlots,
		InventorySummary summary, List<BigItemStack> existingOrders) {
		List<BigItemStack> selectedRequirements = new ArrayList<>();

		for (IRecipeSlotView slotView : recipeSlots.getSlotViews(RecipeIngredientRole.INPUT)) {
			List<BigItemStack> candidates = getCandidates(slotView);
			if (candidates.isEmpty()) {
				continue;
			}

			BigItemStack chosen = chooseBestCandidate(candidates, summary, selectedRequirements, existingOrders);
			if (chosen == null) {
				return List.of();
			}

			mergeRequirement(selectedRequirements, chosen);
		}

		return selectedRequirements;
	}

	private static List<BigItemStack> getCandidates(IRecipeSlotView slotView) {
		List<BigItemStack> candidates = new ArrayList<>();

		slotView.getItemStacks().forEach(stack -> {
			if (!stack.isEmpty()) {
				candidates.add(new BigItemStack(stack.copyWithCount(1), stack.getCount()));
			}
		});

		JeiResourceIngredients.resources(slotView).forEach(candidates::add);

		return candidates;
	}

	@Nullable
	private static BigItemStack chooseBestCandidate(List<BigItemStack> candidates,
		InventorySummary summary, List<BigItemStack> selectedRequirements, List<BigItemStack> existingOrders) {
		BigItemStack best = null;
		int bestAvailable = -1;
		boolean bestPrefersExisting = false;

		for (BigItemStack candidate : candidates) {
			BigItemStack selected = StockKeeperOrderItems.find(selectedRequirements, candidate.stack);
			int alreadySelected = selected == null ? 0 : selected.count;
			int available = summary.getCountOf(candidate.stack) - alreadySelected
				- StockKeeperOrderItems.count(existingOrders, candidate.stack);
			if (available < candidate.count) {
				continue;
			}

			boolean prefersExisting = selected != null
				|| StockKeeperOrderItems.find(existingOrders, candidate.stack) != null;

			if (best != null && prefersExisting == bestPrefersExisting && available <= bestAvailable) {
				continue;
			}

			if (best != null && !prefersExisting && bestPrefersExisting) {
				continue;
			}

			best = candidate;
			bestAvailable = available;
			bestPrefersExisting = prefersExisting;
		}

		return best;
	}

	private static void mergeRequirement(List<BigItemStack> requirements, BigItemStack candidate) {
		BigItemStack existing = StockKeeperOrderItems.find(requirements, candidate.stack);
		if (existing == null) {
			requirements.add(new BigItemStack(candidate.stack.copyWithCount(1), candidate.count));
			return;
		}
		existing.count += candidate.count;
	}

	private static boolean hasRecipeEntry(StockKeeperRequestScreen screen, Recipe<?> recipe) {
		for (CraftableBigItemStack entry : screen.recipesToOrder) {
			if (entry.recipe == recipe) {
				return true;
			}
		}
		return false;
	}

	private record OutputTarget(ItemStack displayStack, int outputCount, int transferLimit) {
		private static OutputTarget forItem(ItemStack stack) {
			return new OutputTarget(stack.copyWithCount(1), Math.max(1, stack.getCount()), stack.getMaxStackSize());
		}
	}
}

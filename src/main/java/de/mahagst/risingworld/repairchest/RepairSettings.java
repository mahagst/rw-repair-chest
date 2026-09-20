package de.mahagst.risingworld.repairchest;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * Operator knobs. {@code settings.json} is the live source; {@link #defaults()} seeds a missing file
 * and unit tests. Startup/reload replaces the SQLite whitelist from {@link #whitelist()}.
 */
public record RepairSettings(
		float debounceSeconds,
		float postTakeScanSeconds,
		float repairSeconds,
		/** LOS focus and identity distance (blocks). */
		float interactDistance,
		int fullPriceRemainingPercent,
		int goldFee,
		String goldItemName,
		/**
		 * Recipe ingredients only charged in the full-price band (&lt;= fullPriceRemainingPercent remaining)
		 * and only for the listed repair targets.
		 */
		List<FullPriceOnlyIngredient> fullPriceOnlyIngredients,
		/**
		 * RepairChest overrides for a target. When present, repair pricing uses this instead of
		 * the game crafting recipe. In-game crafting is unchanged.
		 */
		List<ManualRecipe> manualRecipes,
		Set<String> allowedChestTypes,
		List<String> whitelist) {

	/** e.g. circuitboard only for miningdrill/chainsaw/trimmer when nearly broken. */
	public record FullPriceOnlyIngredient(String ingredientName, Set<String> forTargets) {
		public FullPriceOnlyIngredient {
			forTargets = Set.copyOf(forTargets);
		}
	}

	/** Settings-defined repair recipe for a target item name. */
	public record ManualRecipe(String targetName, int craftAmount, List<ManualIngredient> ingredients) {
		public ManualRecipe {
			ingredients = List.copyOf(ingredients);
		}

		public ManualRecipe(String targetName, List<ManualIngredient> ingredients) {
			this(targetName, 1, ingredients);
		}
	}

	/**
	 * One ingredient line; {@code itemName} is resolved via {@code Definitions.getItemDefinition}.
	 *
	 * @param fullPriceOnly charged only in the full-price durability band (like circuitboard)
	 */
	public record ManualIngredient(String itemName, int count, boolean consume, boolean fullPriceOnly) {
		public ManualIngredient(String itemName, int count) {
			this(itemName, count, true, false);
		}

		public ManualIngredient(String itemName, int count, boolean consume) {
			this(itemName, count, consume, false);
		}
	}

	public RepairSettings {
		fullPriceOnlyIngredients = List.copyOf(fullPriceOnlyIngredients);
		manualRecipes = List.copyOf(manualRecipes);
		allowedChestTypes = Set.copyOf(allowedChestTypes);
		whitelist = List.copyOf(whitelist);
	}

	public RepairSettings withWhitelist(List<String> names) {
		return copy(fullPriceOnlyIngredients, manualRecipes, names);
	}

	/** Flat gold fee charged on every repair (0 = none). */
	public RepairSettings withGoldFee(int fee) {
		if (fee == goldFee) {
			return this;
		}
		return new RepairSettings(
				debounceSeconds,
				postTakeScanSeconds,
				repairSeconds,
				interactDistance,
				fullPriceRemainingPercent,
				fee,
				goldItemName,
				fullPriceOnlyIngredients,
				manualRecipes,
				allowedChestTypes,
				whitelist);
	}

	/** Replace or append a manual recipe for {@code recipe.targetName()}. */
	public RepairSettings withManualRecipe(ManualRecipe recipe) {
		if (recipe == null || recipe.targetName() == null || recipe.targetName().isBlank()) {
			return this;
		}
		String target = recipe.targetName();
		var next = new ArrayList<ManualRecipe>();
		boolean replaced = false;
		for (ManualRecipe existing : manualRecipes) {
			if (!replaced && existing.targetName().equals(target)) {
				next.add(recipe);
				replaced = true;
			} else {
				next.add(existing);
			}
		}
		if (!replaced) {
			next.add(recipe);
		}
		return copy(fullPriceOnlyIngredients, next, whitelist);
	}

	public ManualRecipe manualRecipe(String targetName) {
		if (targetName == null) {
			return null;
		}
		for (ManualRecipe recipe : manualRecipes) {
			if (recipe.targetName().equals(targetName)) {
				return recipe;
			}
		}
		return null;
	}

	public RepairSettings withIngredientCount(String targetName, String itemName, int count) {
		return mapIngredient(targetName, itemName,
				old -> new ManualIngredient(old.itemName(), count, old.consume(), old.fullPriceOnly()));
	}

	public RepairSettings withIngredientFullPriceOnly(String targetName, String itemName, boolean fullPriceOnly) {
		return mapIngredient(targetName, itemName,
				old -> new ManualIngredient(old.itemName(), old.count(), old.consume(), fullPriceOnly));
	}

	public RepairSettings addingIngredient(String targetName, ManualIngredient ingredient) {
		ManualRecipe current = manualRecipe(targetName);
		if (current == null || ingredient == null || ingredient.itemName() == null || ingredient.itemName().isBlank()) {
			return this;
		}
		String name = ingredient.itemName();
		for (ManualIngredient existing : current.ingredients()) {
			if (existing.itemName().equals(name)) {
				return this;
			}
		}
		var ings = new ArrayList<>(current.ingredients());
		ings.add(ingredient);
		return withManualRecipe(new ManualRecipe(current.targetName(), current.craftAmount(), ings));
	}

	public RepairSettings removingIngredient(String targetName, String itemName) {
		ManualRecipe current = manualRecipe(targetName);
		if (current == null || itemName == null) {
			return this;
		}
		var ings = new ArrayList<ManualIngredient>();
		boolean removed = false;
		for (ManualIngredient existing : current.ingredients()) {
			if (!removed && existing.itemName().equals(itemName)) {
				removed = true;
			} else {
				ings.add(existing);
			}
		}
		if (!removed) {
			return this;
		}
		return withManualRecipe(new ManualRecipe(current.targetName(), current.craftAmount(), ings));
	}

	private RepairSettings mapIngredient(String targetName, String itemName,
			Function<ManualIngredient, ManualIngredient> mapper) {
		ManualRecipe current = manualRecipe(targetName);
		if (current == null || itemName == null) {
			return this;
		}
		var ings = new ArrayList<ManualIngredient>();
		boolean found = false;
		for (ManualIngredient existing : current.ingredients()) {
			if (!found && existing.itemName().equals(itemName)) {
				ings.add(mapper.apply(existing));
				found = true;
			} else {
				ings.add(existing);
			}
		}
		if (!found) {
			return this;
		}
		return withManualRecipe(new ManualRecipe(current.targetName(), current.craftAmount(), ings));
	}

	private RepairSettings copy(List<FullPriceOnlyIngredient> fullPriceOnly, List<ManualRecipe> recipes,
			List<String> names) {
		return new RepairSettings(
				debounceSeconds,
				postTakeScanSeconds,
				repairSeconds,
				interactDistance,
				fullPriceRemainingPercent,
				goldFee,
				goldItemName,
				fullPriceOnly,
				recipes,
				allowedChestTypes,
				names);
	}

	public RepairSettings addingRepairable(String name) {
		if (name == null || name.isBlank()) {
			return this;
		}
		String trimmed = name.trim();
		if (whitelist.contains(trimmed)) {
			return this;
		}
		var next = new ArrayList<>(whitelist);
		next.add(trimmed);
		return withWhitelist(next);
	}

	public RepairSettings removingRepairable(String name) {
		if (name == null || name.isBlank()) {
			return this;
		}
		String trimmed = name.trim();
		if (!whitelist.contains(trimmed)) {
			return this;
		}
		var next = new ArrayList<>(whitelist);
		next.remove(trimmed);
		return withWhitelist(next);
	}

	public static RepairSettings defaults() {
		return new RepairSettings(
				0.5f,
				0.25f,
				2f,
				5f,
				15,
				5,
				"goldingot",
				List.of(new FullPriceOnlyIngredient(
						"circuitboard",
						Set.of("miningdrill", "chainsaw", "trimmer"))),
				List.of(new ManualRecipe("morningstar1", List.of(
						new ManualIngredient("ironplate", 12),
						new ManualIngredient("tungstenplate", 6)))),
				Set.of("skullchest", "goldchest", "silverchest", "armoredchest"),
				List.of("miningdrill", "chainsaw", "trimmer", "bow1", "crossbow", "repeater", "morningstar1"));
	}
}

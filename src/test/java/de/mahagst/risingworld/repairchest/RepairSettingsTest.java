package de.mahagst.risingworld.repairchest;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RepairSettingsTest {
	@Test
	void withGoldFeeReplacesFeeAndKeepsOtherKnobs() {
		var original = RepairSettings.defaults();
		var updated = original.withGoldFee(9);
		assertEquals(9, updated.goldFee());
		assertEquals(original.goldItemName(), updated.goldItemName());
		assertEquals(original.whitelist(), updated.whitelist());
		assertEquals(original.manualRecipes(), updated.manualRecipes());
		assertSame(original, original.withGoldFee(original.goldFee()));
	}

	@Test
	void withWhitelistReplacesNamesAndKeepsOtherKnobs() {
		var original = RepairSettings.defaults();
		var names = List.of("pickaxe");
		var updated = original.withWhitelist(names);
		assertEquals(names, updated.whitelist());
		assertEquals(original.goldFee(), updated.goldFee());
		assertEquals(original.goldItemName(), updated.goldItemName());
		assertEquals(original.allowedChestTypes(), updated.allowedChestTypes());
		assertEquals(original.manualRecipes(), updated.manualRecipes());
		assertNotSame(original, updated);
	}

	@Test
	void addingRepairableAppendsUntilNameExists() {
		var original = RepairSettings.defaults();
		var added = original.addingRepairable("pickaxe");
		assertEquals(original.whitelist().size() + 1, added.whitelist().size());
		assertEquals("pickaxe", added.whitelist().get(added.whitelist().size() - 1));
		assertSame(added, added.addingRepairable("pickaxe"));
		assertSame(original, original.addingRepairable("  "));
		assertSame(original, original.addingRepairable(null));
	}

	@Test
	void removingRepairableDropsByName() {
		var original = RepairSettings.defaults();
		var without = original.removingRepairable("chainsaw");
		assertEquals(original.whitelist().size() - 1, without.whitelist().size());
		assertTrue(without.whitelist().stream().noneMatch(name -> name.equals("chainsaw")));
		assertSame(without, without.removingRepairable("chainsaw"));
		assertSame(original, original.removingRepairable("  "));
		assertSame(original, original.removingRepairable(null));
	}

	@Test
	void whitelistMutationRoundtripsThroughSettingsFile(@TempDir Path dir) throws Exception {
		Path file = dir.resolve("settings.json");
		var store = new RepairSettingsStore(file.toString());
		var updated = RepairSettings.defaults()
				.addingRepairable("pickaxe")
				.removingRepairable("repeater");
		store.save(updated);
		assertTrue(Files.isRegularFile(file));
		assertEquals(updated.whitelist(), store.load().orElseThrow().whitelist());
	}

	@Test
	void recipeEditsReplaceCountAndFullPriceOnlyAndAllowEmpty() {
		var original = RepairSettings.defaults();
		var edited = original.withIngredientCount("morningstar1", "ironplate", 20)
				.withIngredientFullPriceOnly("morningstar1", "tungstenplate", true)
				.addingIngredient("morningstar1", new RepairSettings.ManualIngredient("stick", 4))
				.removingIngredient("morningstar1", "ironplate");
		var star = edited.manualRecipe("morningstar1");
		assertEquals(2, star.ingredients().size());
		assertEquals("tungstenplate", star.ingredients().get(0).itemName());
		assertTrue(star.ingredients().get(0).fullPriceOnly());
		assertEquals("stick", star.ingredients().get(1).itemName());
		assertEquals(4, star.ingredients().get(1).count());
		assertSame(original, original.withIngredientCount("missing", "ironplate", 1));
		var emptied = original.removingIngredient("morningstar1", "ironplate")
				.removingIngredient("morningstar1", "tungstenplate");
		assertTrue(emptied.manualRecipe("morningstar1").ingredients().isEmpty());
	}

	@Test
	void withManualRecipeInsertsThenReplacesByTarget() {
		var original = RepairSettings.defaults();
		var inserted = original.withManualRecipe(new RepairSettings.ManualRecipe("bow1", List.of(
				new RepairSettings.ManualIngredient("stick", 4))));
		assertEquals(original.manualRecipes().size() + 1, inserted.manualRecipes().size());
		assertEquals(4, inserted.manualRecipe("bow1").ingredients().get(0).count());
		var replaced = inserted.withManualRecipe(new RepairSettings.ManualRecipe("bow1", List.of(
				new RepairSettings.ManualIngredient("stick", 9))));
		assertEquals(inserted.manualRecipes().size(), replaced.manualRecipes().size());
		assertEquals(9, replaced.manualRecipe("bow1").ingredients().get(0).count());
	}
}

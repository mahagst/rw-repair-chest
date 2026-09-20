package de.mahagst.risingworld.repairchest;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RepairSettingsStoreTest {
	@Test
	void roundtripsDefaultsThroughJson() {
		var original = RepairSettings.defaults();
		var parsed = RepairSettingsStore.parse(toJson(original)).orElseThrow();
		assertEquals(original, parsed);
	}

	@Test
	void corruptJsonIsRejected() {
		assertTrue(RepairSettingsStore.parse("{").isEmpty());
		assertTrue(RepairSettingsStore.parse("not json").isEmpty());
	}

	@Test
	void savesBatchRecipesAndReusableIngredientsWithoutChangingTheJsonFormat(@TempDir Path dir) throws Exception {
		var settings = RepairSettings.defaults().withManualRecipe(new RepairSettings.ManualRecipe("bow1", 2, List.of(
				new RepairSettings.ManualIngredient("ironplate", 3, true, true),
				new RepairSettings.ManualIngredient("knife", 1, false, false))));
		var store = new RepairSettingsStore(dir.resolve("settings.json").toString());
		store.save(settings);
		assertEquals(settings, store.load().orElseThrow());
	}

	@Test
	void objectWhitelistIsRejected() {
		assertTrue(RepairSettingsStore.parse("""
				{
				  "whitelist": [
				    { "name": "chainsaw", "fallbackTypeId": 132 }
				  ]
				}
				""").isEmpty());
	}

	@Test
	void missingConsumeDefaultsToTrue() {
		var parsed = RepairSettingsStore.parse("""
				{
				  "manualRecipes": [
				    {
				      "targetName": "morningstar1",
				      "ingredients": [
				        { "itemName": "ironplate", "count": 12 }
				      ]
				    }
				  ]
				}
				""").orElseThrow();
		assertEquals(1, parsed.manualRecipes().size());
		assertTrue(parsed.manualRecipes().get(0).ingredients().get(0).consume());
		assertFalse(parsed.manualRecipes().get(0).ingredients().get(0).fullPriceOnly());
	}

	@Test
	void fullPriceOnlyRoundtripsAndMissingDefaultsToFalse() {
		var original = RepairSettings.defaults().withManualRecipe(new RepairSettings.ManualRecipe("bow1", List.of(
				new RepairSettings.ManualIngredient("ironplate", 8, true, true))));
		var parsed = RepairSettingsStore.parse(toJson(original)).orElseThrow();
		assertTrue(parsed.manualRecipe("bow1").ingredients().get(0).fullPriceOnly());
		assertEquals(8, parsed.manualRecipe("bow1").ingredients().get(0).count());
	}

	@Test
	void negativeValuesRejectTheFile() {
		assertTrue(RepairSettingsStore.parse("{\"debounceSeconds\": -1}").isEmpty());
		assertTrue(RepairSettingsStore.parse("{\"interactDistance\": -5}").isEmpty());
		assertTrue(RepairSettingsStore.parse("{\"goldFee\": -1}").isEmpty());
		assertTrue(RepairSettingsStore.parse("{\"fullPriceRemainingPercent\": 101}").isEmpty());
		assertTrue(RepairSettingsStore.parse("{\"goldItemName\": \"   \"}").isEmpty());
	}

	@Test
	void missingFieldsKeepDefaultsAndSkipBlankWhitelistRows() {
		var parsed = RepairSettingsStore.parse("""
				{
				  "debounceSeconds": 3.5,
				  "whitelist": [
				    "chainsaw",
				    "  ",
				    ""
				  ]
				}
				""").orElseThrow();
		var defaults = RepairSettings.defaults();
		assertEquals(3.5f, parsed.debounceSeconds());
		assertEquals(defaults.goldFee(), parsed.goldFee());
		assertEquals(defaults.goldItemName(), parsed.goldItemName());
		assertEquals(defaults.allowedChestTypes(), parsed.allowedChestTypes());
		assertEquals(List.of("chainsaw"), parsed.whitelist());
	}

	@Test
	void createsDefaultsFileThenLoadsIt(@TempDir Path dir) throws Exception {
		Path file = dir.resolve("settings.json");
		var store = new RepairSettingsStore(file.toString());
		assertEquals(RepairSettings.defaults(), store.loadOrCreate(List.of()));
		assertTrue(Files.isRegularFile(file));
		assertFalse(Files.exists(file.resolveSibling("settings.json.tmp")));
		String written = Files.readString(file);
		assertFalse(written.contains("fallbackTypeId"));
		assertTrue(written.contains("\"miningdrill\""));
		assertFalse(written.contains("\"name\": \"miningdrill\""));
		assertEquals(RepairSettings.defaults(), store.load().orElseThrow());
	}

	@Test
	void invalidFileIsRewrittenFromDatabaseWhitelist(@TempDir Path dir) throws Exception {
		Path file = dir.resolve("settings.json");
		Files.writeString(file, """
				{
				  "whitelist": [ { "name": "chainsaw" } ]
				}
				""");
		var store = new RepairSettingsStore(file.toString());
		var rebuilt = store.loadOrCreate(List.of("chainsaw", "bow1"));
		assertEquals(List.of("chainsaw", "bow1"), rebuilt.whitelist());
		assertEquals(RepairSettings.defaults().goldFee(), rebuilt.goldFee());
		String written = Files.readString(file);
		assertTrue(written.contains("\"chainsaw\""));
		assertTrue(written.contains("\"bow1\""));
		assertFalse(written.contains("\"name\""));
	}

	@Test
	void loadKeepsGoingWhenFileIsCorrupt(@TempDir Path dir) throws Exception {
		Path file = dir.resolve("settings.json");
		Files.writeString(file, "{");
		var store = new RepairSettingsStore(file.toString());
		assertTrue(store.load().isEmpty());
		assertEquals("{", Files.readString(file));
	}

	@Test
	void allowedUidsInJsonAreIgnoredAndNotWrittenBack(@TempDir Path dir) throws Exception {
		Path file = dir.resolve("settings.json");
		Files.writeString(file, """
				{
				  "debounceSeconds": 2.0,
				  "allowedUids": [ "should-not-appear" ]
				}
				""");
		var store = new RepairSettingsStore(file.toString());
		var loaded = store.load().orElseThrow();
		store.save(loaded);
		String written = Files.readString(file);
		assertFalse(written.contains("allowedUids"));
		assertFalse(written.contains("should-not-appear"));
	}

	private static String toJson(RepairSettings settings) {
		return new com.google.gson.Gson().toJson(settings);
	}
}

package de.mahagst.risingworld.repairchest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import net.risingworld.api.Plugin;
import net.risingworld.api.World;
import net.risingworld.api.database.Database;

/** Opens SQLite, wires service + listener, owns plugin lifecycle. */
public class RepairChestPlugin extends Plugin {
	private static final String OZ_PLUGIN_NAME = "OZ - Tools";
	private static final String OZ_UI_CLASS = "de.mahagst.risingworld.repairchest.oz.OzWhitelistUi";

	private Database database;
	private RepairService repairService;
	private RepairCommands commands;
	private Class<?> ozWhitelistUi;

	@Override
	public void onEnable() {
		String dbFile = worldDbFileName();
		migrateLegacyDatabase(dbFile);
		database = getSQLiteConnection(getPath() + "/" + dbFile);
		if (database == null) {
			System.out.println("[RepairChest] Failed to open SQLite database: " + dbFile);
			return;
		}
		RepairRepository repository = new RepairRepository(database);
		repository.createSchema();
		RepairSettingsStore store = new RepairSettingsStore(getPath() + "/settings.json");
		RepairSettings settings = store.loadOrCreate(repository.whitelistLabels());
		repairService = new RepairService(repository, settings, store, this::enqueue);
		repairService.start();
		commands = new RepairCommands(repairService);
		registerEventListener(commands);
		tryRegisterOzUi();
		System.out.println("[RepairChest] enabled");
	}

	@Override
	public void onDisable() {
		unregisterOzUi();
		if (commands != null) {
			unregisterEventListener(commands);
		}
		if (repairService != null) {
			repairService.stop();
		}
		if (database != null) {
			// Flush WAL into the main file so a copied world db alone is complete.
			database.execute("PRAGMA wal_checkpoint(TRUNCATE)");
			database.close();
		}
		System.out.println("[RepairChest] disabled");
	}

	private void tryRegisterOzUi() {
		try {
			if (getPluginByName(OZ_PLUGIN_NAME) == null) {
				System.out.println("[RepairChest] OZ Tools not found, settings UI skipped");
				return;
			}
			Class<?> type = Class.forName(OZ_UI_CLASS);
			type.getMethod("register", String.class, String.class, RepairService.class)
					.invoke(null, getName(), getDescription("version"), repairService);
			ozWhitelistUi = type;
		} catch (ClassNotFoundException | NoClassDefFoundError e) {
			System.out.println("[RepairChest] OZ Tools API missing, settings UI skipped");
		} catch (ReflectiveOperationException e) {
			System.out.println("[RepairChest] Could not register OZ settings UI: " + e.getMessage());
		}
	}

	private void unregisterOzUi() {
		if (ozWhitelistUi == null) {
			return;
		}
		try {
			ozWhitelistUi.getMethod("unregister").invoke(null);
		} catch (NoClassDefFoundError e) {
			System.out.println("[RepairChest] OZ Tools API missing during settings UI unregister");
		} catch (ReflectiveOperationException e) {
			System.out.println("[RepairChest] Could not unregister OZ settings UI: " + e.getMessage());
		}
		ozWhitelistUi = null;
	}

	/** One-time upgrade from repair.db, including SQLite sidecars. Existing world DBs win. */
	private void migrateLegacyDatabase(String dbFile) {
		Path dir = Path.of(getPath());
		Path legacy = dir.resolve("repair.db");
		if (dbFile.equals("repair.db") || !Files.isRegularFile(legacy)) {
			return;
		}
		Path target = dir.resolve(dbFile);
		if (Files.exists(target)) {
			System.out.println("[RepairChest] Legacy repair.db present, but " + dbFile
					+ " already exists -- skip migrate, leave legacy file.");
			return;
		}
		try {
			Files.move(legacy, target);
			for (String suffix : new String[] { "-wal", "-shm" }) {
				Path sidecar = dir.resolve("repair.db" + suffix);
				if (Files.isRegularFile(sidecar)) {
					Files.move(sidecar, dir.resolve(dbFile + suffix), StandardCopyOption.REPLACE_EXISTING);
				}
			}
			System.out.println("[RepairChest] Migrated repair.db -> " + dbFile);
		} catch (IOException e) {
			System.out.println("[RepairChest] Failed to migrate repair.db -> " + dbFile + ": " + e.getMessage());
			e.printStackTrace();
		}
	}

	/**
	 * One SQLite file per world: {@code <World.getName()>.db}.
	 * Path-unsafe characters become {@code _}.
	 */
	private static String worldDbFileName() {
		String name = World.getName();
		if (name == null || name.isBlank()) {
			return "world.db";
		}
		String safe = name.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
		if (safe.isBlank()) {
			return "world.db";
		}
		return safe + ".db";
	}
}

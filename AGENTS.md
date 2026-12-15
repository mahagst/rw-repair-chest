# AGENTS.md -- rw-repair-chest

Rising World server plugin (Unity API **0.9.4**): named repair stations (chest + optional sign). Player puts one damaged whitelisted item in; after debounce the plugin quotes materials (sign, or chat if no sign). When mats are complete: lock briefly, restore durability, consume only needed stacks, unlock. Leftovers stay.

Chat with the user in German. Code, identifiers, and commits in English. ASCII punctuation in files (`--`, `...`, `->`); German umlauts in prose are fine.

Javadoc: local `RisingWorld/Data/SDK`, online <https://javadoc.rising-world.net/latest/>. Compile pin for OZ Tools: see `pom.xml` `<oz.tools.version>` (bootstrap refreshes to latest release).

## Flow

```text
Admin: place chest + sign -> /make-repair-chest <NAME> -> /make-repair-sign <NAME>
Player: put damaged whitelist item -> debounce -> quote on sign
       -> add mats -> debounce -> lock repairSeconds -> durability THEN consume -> done
       -> take repaired item -> idle
```

No continuous poll. Pairing key: station `NAME` (case-sensitive). One chest + one sign per name. Anyone may use a station; only `RepairService.isAllowed` (`Player.isAdmin()`) may run commands or edit the OZ panel (silent ignore otherwise; do not cancel the command event).

| Command                     | Effect                                                              |
| --------------------------- | ------------------------------------------------------------------- |
| `/make-repair-chest <NAME>` | Register focused Storage chest (allowed types in settings)          |
| `/make-repair-sign <NAME>`  | Link focused sign to existing chest name                            |
| `/remove-repair-chest`      | Focus chest; drop DB + timers + RAM; blank sign; world objects stay |
| `/repair-info`              | Focus chest; name, state, debounce, whitelist summary               |
| `/reload-repair-chest`      | Reload `settings.json`; resync whitelist; stations stay             |

Focus: `getObjectElementInLineOfSight(settings.interactDistance(), ...)`.

## States

`idle` | `quoted` | `repairing` | `done` -- persisted, but **startup always forces `idle`**, unlocks, sets READY on sign; never resume mid-repair.

- Idle scan: silent unless exactly one damaged whitelist item **or** more than one whitelist item (`ONE_AT_A_TIME`).
- `done` + take whitelist item: immediate `idle` (no same-frame rescan).
- Repairable leaves before repair finishes -> `idle`.

## Events / timers

Hot path: RAM map of registered `storage_id` first (no SQLite on miss).

- Put / take / drop on registered storage: restart debounce (`settings.debounceSeconds`, default **0.5**), except `repairing` (cancel). `done` take of whitelist item: idle now; other `done` takes: `settings.postTakeScanSeconds` (default **0.25**).
- Soft lock while `repairing`: cancel `PlayerStorageAccessEvent`; force `setNewInfoID(1)` on `PlayerChangeObjectInfoEvent`; cancel sign edits / F-key editor on station signs.
- Repair timer (`settings.repairSeconds`, default **2**, one-shot): identity -> `recipeFor` while damaged -> `setDurability(max)` **then** `removeItem` planned slots -> unlock -> `done`.

`/remove-repair-chest` and `onDisable` kill all timers.

## Pricing / settings

Operator knobs live in `Plugins/RepairChest/settings.json` (must be named `.json`, not `.json.txt`). Missing file is created from `RepairSettings.defaults()`. Unreadable file is rewritten (defaults + whitelist labels from DB). `/reload-repair-chest` reloads it the same way. Formulas live in `RepairPricing` + tests.

Defaults (also the seed for a new `settings.json`):

| Knob                        | Default                                                     | Role                                                          |
| --------------------------- | ----------------------------------------------------------- | ------------------------------------------------------------- |
| `debounceSeconds`           | `0.5`                                                       | Scan delay after put/take/drop                                |
| `postTakeScanSeconds`       | `0.25`                                                      | Fast rescan after non-target take in `done`                   |
| `repairSeconds`             | `2`                                                         | Soft-lock duration while repairing                            |
| `interactDistance`          | `5`                                                         | LOS focus + identity radius (blocks)                          |
| `fullPriceRemainingPercent` | `15`                                                        | At/below this remaining % -> full recipe                      |
| `goldFee` / `goldItemName`  | `5` / `goldingot`                                           | Flat fee on every repair (`0` = none)                         |
| `fullPriceOnlyIngredients`  | circuitboard for drill/saw/trimmer                          | API-recipe ingredients charged only in the full-price band    |
| `manualRecipes`             | morningstar1 (iron/tungsten plates)                         | Per-target override; replaces API recipe for RepairChest only |
| `allowedChestTypes`         | skull/gold/silver/armored                                   | Register filter                                               |
| `whitelist`                 | drill, saw, trimmer, bow1, crossbow, repeater, morningstar1 | Repairable item names                                         |

```text
settings.manualRecipes for target else API getRecipe(name, variant) else variant 0
  -> scale by missing durability (full recipe at <= fullPriceRemainingPercent)
  -> skip full-price-only ingredients outside that band
     (manual: per-ingredient flag; API: settings.fullPriceOnlyIngredients)
  -> + goldFee of goldItemName
  -> plan() allocates chest slots (no double-count; never consume repair target / durable tools)
```

Whitelist (SQLite mirror, replaced on start/reload and on whitelist mutate from JSON `whitelist`) gates repairability -- a recipe alone is not enough. No free / gold-only repair if recipe missing. Edit whitelist, recipes, and gold fee in the OZ Einstellungen UI or in `settings.json`. JSON stays the source of truth. A `manualRecipes` entry for a target **overrides the game crafting recipe for RepairChest only**; in-game crafting is unchanged. First recipe edit from the UI snapshots the current API/manual lines into `manualRecipes`, then applies the change and saves once. Changing whitelist/settings never clears chest contents; the only world mutation that removes items is repair consume via `Storage.removeItem(slot, amount)` after durability restore, and only for non-durable planned mats.

### OZ Einstellungen UI (soft-dep)

If plugin `"OZ - Tools"` is present, `oz.OzWhitelistUi` registers under the **Einstellungen** tab (not PluginSettings). Layout:

- **Repair fee** -- gold item icon + name + clickable amount chip (`showInputMessageBox`) -> `setGoldFee`
- **Repairable items** -- accordion list; expand shows recipe grid (amount chip, Full toggle, Remove / Add ingredient)

Colors go through OZ `UITheme.color` / `applyBackground` (shared roles such as `settings.groupBackground`, `button.positive.*`, `text.muted`). Theme changes apply after reopen of the settings overlay. Requires OZ Tools with UI themes (**0.34+**); older OZ fails class load and the panel is skipped.

Whitelist add uses `Player.showItemSelectionMenu`. Recipe-only and gold-fee edits save `settings.json` once and do **not** rewrite the SQLite whitelist. Whitelist add/remove does. Item list and edit buttons only for `isAllowed`; others see "Admins only". List Remove/Add use the same styled chips as the recipe grid (`ButtonFactory` breaks flex layout here -- do not use it in these rows). Without OZ the plugin runs as before (JSON + commands). Core classes must not `import de.omegazirkel...`; load the UI via `Class.forName` + invoke. OZ has no `unregisterPlayerPluginSettings` -- disable only clears a flag (overlay entry may remain until restart).

## Lock / API pitfalls

- Lock = `ObjectElement.setInfo(0|1)`, **not** `setStatus` / `setAttribute`.
- Chest: LOS -> `World.getStorage(globalID)`; reject null/transient. Sign: `World.getSign(...)`.
- Durability before consume (crash-safety).

## Persistence

`settings.json` = operator knobs. One SQLite file per world: `getPath() + "/" + World.getName() + ".db"` (path-unsafe chars become `_`). Stations and a whitelist mirror live there. `foreign_keys=ON`, `journal_mode=DELETE` in `createSchema`, WAL checkpoint on disable. Reload does not touch station rows.

One-shot file migrate on enable: if `repair.db` exists and the world db does not, `RepairChestPlugin.migrateLegacyDatabase` moves it (plus `-wal`/`-shm`). Drop that method once old installs are gone.

RAM mirrors registered storage/sign ids; SQLite is source of truth (add after insert, remove only in `drop`). Identity: storage + `creation_date`; object type + position within `interactDistance` when loaded; bad sign -> unlink + blank, chest stays. No blind repair onto a replaced chest.

Schema: `repair_stations` (name PK, storage/sign identity + state), `repair_whitelist` (kind + type_id, variant NULL = any). Whitelist writes always use kind `item` and NULL variant; runtime uses an item-ID map and excludes object, construction and clothing items.

## Layout

Package `de.mahagst.risingworld.repairchest` -- one JAR. OZ-only code lives in subpackage `oz`. Prefer deleting wrappers over new layers.

```text
RepairChestPlugin   -- lifecycle + legacy DB migration; OZ UI via reflection
RepairCommands      -- commands + storage/sign events
RepairService       -- put/take/scan/repair + timers; whitelist / recipe / goldFee edits
StationRegistry     -- RAM index, identity, lock/sign
RepairPricing       -- quote / plan / gold
RepairRepository    -- SQLite
RepairSettings      -- record + defaults() + withWhitelist / withGoldFee / recipe mutators
RepairSettingsStore -- settings.json load/save
oz/OzWhitelistUi    -- optional Einstellungen panel (OZ imports only here)
Messages, RepairStation
```

**Not in scope:** YAML price tables, multi-sign, multi-item repair, client mods, OZ UI for timers / `fullPriceRemainingPercent` / `goldItemName`. OZ stays `provided` (not shaded). Runtime stays standalone without `Plugins/OZTools/`.

## Build

Java 25. JAR `RepairChest` -> `plugins/RepairChest/`. `plugin.yml` must be at `resources/plugin.yml` inside the JAR (`src/main/resources/resources/plugin.yml`). Current version: see `pom.xml` / `plugin.yml` (**1.3.2**). Plugin API **0.9.4**.
`plugin-api` and `rw-plugin-oz-tools` are `provided` -- install once into local `.m2` via workspace bootstrap (not on every Maven run).

```powershell
.\_tools\bootstrap-libs.ps1 -P rw-repair-chest
cd rw-repair-chest; mvn -B package
```

Quote `-D...` args in PowerShell. After pricing or settings changes: `mvn -B clean verify`.

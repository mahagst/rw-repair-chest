# RepairChest

Server-side Rising World plugin that turns a registered chest and a linked sign into a repair station.

Players put a damaged whitelisted tool and the materials into the chest. After a short pause the sign shows what is still missing. When everything is present, the chest locks briefly, restores durability, removes only the required stacks, and unlocks. Players do not need to install anything.

## How it works

1. Place an allowed storage chest (skull / gold / silver / armored) and a sign nearby.
2. Look at the chest and run `/make-repair-chest <NAME>`.
3. Look at the sign and run `/make-repair-sign <NAME>` (same name).
4. A player puts a damaged whitelisted item into the chest.
5. After the debounce (default **0.5 s**) without further changes, the contents are scanned.
6. The sign shows the missing materials -- or an error (two items, already at 100%, no recipe). Without a sign, the same text goes to chat.
7. Further puts restart the same timer.
8. When all materials are present: the chest locks for the repair duration (default **~2 s**), durability is set to max, then only the required mats are removed.
9. Take the repaired item out -> station returns to idle. Leftover materials stay.

Notes:

- While idle, nothing happens unless exactly **one damaged** whitelist item is in the chest (junk, full tools, coal alone: silent).
- If two tools are put in and one is taken out again, the station wakes after the debounce.
- Materials come from a `manualRecipes` override in `settings.json` when present for that item; otherwise from the live Rising World crafting recipe (`Definitions.getRecipe`). In-game crafting is never changed by RepairChest.
- Durability share uses exact values (no floor-to-percent first). Above the full-price threshold (default **15%** remaining), each consumed material costs
  `ceil(ingredient.count * missingDurability / (maxDurability * recipe.amount))`.
- At **15% remaining or below** (including 0%), the full per-item recipe price applies:
  `ceil(ingredient.count / recipe.amount)`. Exactly 15.0% counts as full price.
- Some ingredients (default: circuit boards for drill / saw / trimmer) are charged only in that full-price band.
- Every repair also costs a flat gold fee (default **5 gold ingots**), on top of any gold already in the recipe. Set `goldFee` to `0` to disable. Full-durability items are not repaired or charged.
- Recipe tools marked reusable (`consume = false`) must be present in the full recipe quantity and are not consumed (sign shows `(tool)`). Crafting stations are not material requirements.
- The whitelist from `settings.json` is resolved to an item-ID index in RAM; SQLite keeps a recovery copy. Missing, empty or unusable crafting recipes block repair (`No usable crafting recipe`); there is no gold-only fallback.
- Default whitelist: mining drill, chainsaw, lawn trimmer, bow, crossbow, repeater, morning star. Morning star ships with a built-in manual recipe (iron + tungsten plates).
- Pressing F on a registered sign (idle only) shows chat `Put your damaged Item into the Chest`. Sign text cannot be edited.
- Only the admin who runs a command gets command feedback. Station messages go to the linked sign; chat is used only if the station has no sign.

## Commands

Admin only.

Look at the chest or sign first, then use chat or the `^` console **with** a leading `/`.

| Command                     | Effect                                                                        |
| --------------------------- | ----------------------------------------------------------------------------- |
| `/make-repair-chest <NAME>` | Register the focused chest under `NAME`. Name is case-sensitive.              |
| `/make-repair-sign <NAME>`  | Link the focused sign to the existing chest `NAME`. One sign per station.     |
| `/remove-repair-chest`      | Unregister (chest in focus). Clears the linked sign text. World objects stay. |
| `/repair-info`              | Show name, type, state, debounce, sign yes/no, whitelist.                     |
| `/reload-repair-chest`      | Reload `settings.json` without restarting. Stations stay.                     |

### Rules

- Allowed chests: `skullchest`, `goldchest`, `silverchest`, `armoredchest` (configurable via `allowedChestTypes`).
- Transient storage and non-storage objects are rejected.
- One name, one chest, one sign. A second sign for the same station is not allowed.
- Empty chests may be registered (players fill them later).
- On repair only the recipe amounts are removed; leftovers stay.
- After server start every station is `idle` and unlocked. Mid-repair work is not resumed.

## Install

Put the jar here and restart the server:

```text
Plugins/RepairChest/RepairChest.jar
Plugins/RepairChest/settings.json    -- operator knobs (created on first start)
Plugins/RepairChest/<WorldName>.db   -- registered stations + whitelist mirror
```

Older installs used `repair.db`. On first start the plugin moves that file to the world db if the world file does not exist yet.

The settings file must be named `settings.json` (not `settings.json.txt`). Edit it, then `/reload-repair-chest`. Invalid JSON keeps the previous in-memory settings. Stations are not touched by reload. `settings.json` is the source of truth for operator knobs (timers, gold fee, whitelist, manual recipes, full-price-only rules, allowed chest types).

If **OZ Tools** is installed, RepairChest adds an editor under the OZ **Einstellungen** tab:

- gold fee (click the amount chip)
- whitelist add/remove (item picker / Remove)
- per-item recipe accordion (amount, Full-price-only, add/remove ingredients)

Edits write the same `settings.json`. Without OZ, commands and the JSON file still work.

On startup, missing or replaced chests are cleaned out of the database so dead entries do not stick around.

## Source structure

Package `de.mahagst.risingworld.repairchest` -- one Maven project, one plugin JAR. OZ-only UI lives in `oz/`.

```text
RepairChestPlugin.java   -- lifecycle; optional OZ UI via reflection; legacy repair.db migrate
RepairCommands.java      -- commands + storage/sign events
RepairService.java       -- put/take/scan/repair + timers; whitelist / recipe / goldFee edits
StationRegistry.java     -- RAM index, identity, lock/sign
RepairPricing.java       -- recipe quote, gold fee, allocation
RepairRepository.java    -- SQLite
RepairSettings.java      -- record + defaults() + mutators
RepairSettingsStore.java -- settings.json load/save
oz/OzWhitelistUi.java    -- optional Einstellungen panel (fee + whitelist + recipes)
Messages.java
RepairStation.java
```

Pricing uses `manualRecipes` when set, otherwise live API recipes, plus a flat gold fee. Startup/reload and whitelist UI edits replace the SQLite whitelist from `settings.json`. OZ Tools is compile-only (`provided`, not shaded); runtime stays standalone. The Einstellungen UI is registered only when the `"OZ - Tools"` plugin is present.

## Verify

```powershell
.\_tools\bootstrap-libs.ps1 -P rw-repair-chest
cd rw-repair-chest; mvn -B clean verify
```

Tests cover rounding, the 15% boundary, gold fee, manual recipes, variants/batches, missing recipes, allocation, repair-before-consume, and settings persistence. In-game smoke test still needed.

## License

MIT -- see [LICENSE](LICENSE).

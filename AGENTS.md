# rw-repair-chest - chest + sign repair station
Rising World server plugin (Unity API **0.9.4.5**): named repair stations  
(chest + optional sign). One damaged whitelisted item -> debounce -> quote on  
sign (or chat). Mats complete -> lock -> restore durability -> consume -> unlock.

See root [`AGENTS.md`](../AGENTS.md) for chat language, Javadoc, and disable rules.  
OZ Tools compile pin: `pom.xml` `<oz.tools.version>` (bootstrap refreshes).

## Flow
```text
Admin: chest + sign -> /make-repair-chest <NAME> -> /make-repair-sign <NAME>
Player: damaged whitelist item -> debounce -> quote
       -> mats -> debounce -> lock repairSeconds -> durability THEN consume -> done
       -> take repaired item -> idle
```

No continuous poll. Pairing key: station `NAME` (case-sensitive). One chest +  
one sign. Anyone may use; only `Player.isAdmin()` for commands / OZ edits  
(silent ignore; do not cancel the command event).

| Command                     | Effect                                       |
| --------------------------- | -------------------------------------------- |
| `/make-repair-chest <NAME>` | Register focused allowed Storage             |
| `/make-repair-sign <NAME>`  | Link focused sign to that name               |
| `/remove-repair-chest`      | Drop DB + timers + RAM; blank sign           |
| `/repair-info`              | Name, state, debounce, whitelist summary     |
| `/reload-repair-chest`      | Reload JSON; resync whitelist; stations stay |

Focus: `getObjectElementInLineOfSight(settings.interactDistance(), ...)`.

## States
`idle` | `quoted` | `repairing` | `done` -- persisted, but **startup always  
forces `idle`**, unlocks, READY on sign; never resume mid-repair.

- Idle silent unless one damaged whitelist item **or** more than one  
  whitelist item (`ONE_AT_A_TIME`).
- `done` + take whitelist item: immediate `idle` (no same-frame rescan).
- Repairable leaves before repair finishes -> `idle`.

## Events / timers
Hot path: RAM map of registered `storage_id` first (no SQLite on miss).

- Put/take/drop on registered storage: restart debounce (default **0.5 s**),  
  except `repairing` (cancel). `done` take of whitelist item: idle now; other  
  `done` takes: `postTakeScanSeconds` (default **0.25**).
- Soft lock while `repairing`: cancel storage access; force `setNewInfoID(1)`;  
  cancel sign edits / F-key editor on station signs.
- Repair timer (default **2 s**): identity -> `recipeFor` while damaged ->  
  `setDurability(max)` **then** `removeItem` planned slots -> unlock -> `done`.

`/remove-repair-chest` and `onDisable` kill all timers.

## Pricing / settings
`Plugins/RepairChest/settings.json` (must be `.json`, not `.json.txt`).  
Missing -> `RepairSettings.defaults()`. Unreadable -> rewritten. Formulas in  
`RepairPricing` + tests.

Defaults:
| Knob                        | Default                                 | Role                                        |
| --------------------------- | --------------------------------------- | ------------------------------------------- |
| `debounceSeconds`           | `0.5`                                   | Scan delay after put/take/drop              |
| `postTakeScanSeconds`       | `0.25`                                  | Fast rescan after non-target take in `done` |
| `repairSeconds`             | `2`                                     | Soft-lock while repairing                   |
| `interactDistance`          | `5`                                     | LOS focus + identity radius                 |
| `fullPriceRemainingPercent` | `15`                                    | At/below -> full recipe                     |
| `goldFee` / `goldItemName`  | `5` / `goldingot`                       | Flat fee (`0` = none)                       |
| `fullPriceOnlyIngredients`  | circuitboard (drill/saw/trimmer)        | Full-price band only                        |
| `manualRecipes`             | morningstar1                            | Overrides API recipe for RepairChest only   |
| `allowedChestTypes`         | skull/gold/silver/armored               | Register filter                             |
| `whitelist`                 | drill, saw, trimmer, bows, morningstar1 | Repairable names                            |

```text
manualRecipes[target] else API getRecipe(name, variant) else variant 0
  -> scale by missing durability (full at <= fullPriceRemainingPercent)
  -> skip full-price-only ingredients outside that band
  -> + goldFee of goldItemName
  -> plan() allocates slots (never consume repair target / durable tools)
```

Whitelist (SQLite mirror, replaced on start/reload/mutate) gates repairability.  
JSON is source of truth. First UI recipe edit snapshots current lines into  
`manualRecipes`, then saves once. Only repair consume removes world items  
(`Storage.removeItem` after durability restore).

### OZ Einstellungen UI (soft-dep)
If `"OZ - Tools"` is present, `oz.OzWhitelistUi` under **Einstellungen**:
- **Repair fee** -- amount chip -> `setGoldFee`
- **Repairable items** -- accordion: amount, Full toggle, add/remove ingredients

Needs OZ Tools **0.34+** (UI themes + scoped settings registration). Older OZ  
fails class load and skips the panel. Register via  
`registerScopedPlayerPluginSettings`; `onDisable` runs the returned cleanup  
`Runnable` so the Einstellungen entry is removed. Core must not  
`import de.omegazirkel...`; load via `Class.forName`. Without OZ: JSON + commands.

## Lock / API pitfalls
- Lock = `ObjectElement.setInfo(0|1)`, **not** `setStatus` / `setAttribute`.
- Chest: LOS -> `World.getStorage(globalID)`; reject null/transient.  
  Sign: `World.getSign(...)`.
- Durability before consume (crash-safety).

## Persistence
One SQLite per world: `getPath() + "/" + World.getName() + ".db"`.  
`foreign_keys=ON`, `journal_mode=DELETE`, WAL checkpoint on disable.  
Legacy `repair.db` one-shot migrate on enable.

RAM mirrors storage/sign ids; SQLite is source of truth. Identity: storage +  
`creation_date`; type + position within `interactDistance` when loaded; bad  
sign -> unlink + blank, chest stays.

Schema: `repair_stations` (name PK, storage/sign + state),  
`repair_whitelist` (kind + type_id; variant NULL = any). Writes use kind  
`item` and NULL variant; runtime is an item-ID map.

## Layout
Package `de.mahagst.risingworld.repairchest`. OZ-only code in `oz/`.

```text
RepairChestPlugin   -- lifecycle + legacy DB migrate; OZ via reflection
RepairCommands      -- commands + storage/sign events
RepairService       -- put/take/scan/repair + timers; settings edits
StationRegistry     -- RAM index, identity, lock/sign
RepairPricing       -- quote / plan / gold
RepairRepository    -- SQLite
RepairSettings      -- record + defaults + mutators
RepairSettingsStore -- settings.json load/save
oz/OzWhitelistUi    -- optional Einstellungen panel
Messages, RepairStation
```

**Not in scope:** YAML price tables, multi-sign, multi-item repair, client mods,  
OZ UI for timers / `fullPriceRemainingPercent` / `goldItemName`. OZ is  
`provided` (not shaded).

## Build
Java 25. JAR `RepairChest` -> `plugins/RepairChest/`.  
`plugin.yml` at `resources/plugin.yml` in the JAR  
(`src/main/resources/resources/plugin.yml`). Version in `pom.xml` / `plugin.yml`.

```powershell
.\_tools\bootstrap-libs.ps1 -P rw-repair-chest
cd rw-repair-chest; mvn -B package
```

After pricing/settings changes: `mvn -B clean verify`. Quote `-D...` in PowerShell.

# RepairChest - chest + sign repair station
Server-side Rising World plugin: register a chest and a linked sign as a repair  
station. Put one damaged whitelisted tool and the materials in; after a short  
pause the sign shows what is missing. When complete, the chest locks briefly,  
restores durability, removes only required stacks, and unlocks. Players install  
nothing.

| Item     | Value                               |
| -------- | ----------------------------------- |
| API      | Rising World Plugin API **0.9.4.5** |
| Settings | `Plugins/RepairChest/settings.json` |
| License  | MIT -- [LICENSE](LICENSE)           |

## How it works
1. Place an allowed chest (skull / gold / silver / armored) and a nearby sign.
2. Look at the chest -> `/make-repair-chest <NAME>`.
3. Look at the sign -> `/make-repair-sign <NAME>` (same name).
4. Player puts one damaged whitelisted item in the chest.
5. After debounce (default **0.5 s**) without further changes, contents are scanned.
6. Sign shows missing materials (or an error). Without a sign, same text goes to chat.
7. Further puts restart the debounce.
8. When mats are complete: lock for repair duration (default **~2 s**),  
   durability to max, then remove only required mats.
9. Take the repaired item out -> idle. Leftovers stay.

Notes:
- Idle stays silent unless exactly **one damaged** whitelist item is present.
- Materials: `manualRecipes` override in `settings.json` if set, else live  
  crafting recipe (`Definitions.getRecipe`). In-game crafting is unchanged.
- Above the full-price threshold (default **15%** remaining):  
  `ceil(ingredient.count * missingDurability / (maxDurability * recipe.amount))`.
- At/below **15%** (incl. 0%): full recipe  
  `ceil(ingredient.count / recipe.amount)`. Exactly 15.0% = full price.
- Some ingredients (default: circuit boards for drill/saw/trimmer) only in that  
  full-price band.
- Flat gold fee every repair (default **5** gold ingots); `goldFee: 0` disables.
- Reusable recipe tools (`consume = false`) must be present, not consumed  
  (sign shows `(tool)`).
- Whitelist from `settings.json` (RAM index; SQLite recovery copy). Missing  
  recipe blocks repair -- no gold-only fallback.
- Default whitelist: mining drill, chainsaw, lawn trimmer, bow, crossbow,  
  repeater, morning star (manual recipe: iron + tungsten plates).
- F on registered sign (idle): chat hint. Sign text not editable by players.
- Command feedback only to the admin; station text on the sign (chat if no sign).

## Commands
Admin only. Look at chest or sign first; chat or `^` console **with** `/`.

| Command                     | Effect                                       |
| --------------------------- | -------------------------------------------- |
| `/make-repair-chest <NAME>` | Register focused chest (case-sensitive)      |
| `/make-repair-sign <NAME>`  | Link focused sign to that chest              |
| `/remove-repair-chest`      | Unregister; blank sign; world objects stay   |
| `/repair-info`              | Name, type, state, debounce, sign, whitelist |
| `/reload-repair-chest`      | Reload `settings.json`; stations stay        |

Rules:
- Allowed chests: `skullchest`, `goldchest`, `silverchest`, `armoredchest`  
  (`allowedChestTypes`).
- One name, one chest, one sign. Empty chests may be registered.
- After start every station is `idle` unlocked; mid-repair is not resumed.

## Install
```text
Plugins/RepairChest/RepairChest.jar
Plugins/RepairChest/settings.json    -- created on first start
Plugins/RepairChest/<WorldName>.db
```

Legacy `repair.db` moves to the world db on first start if the world file is  
missing. Edit `settings.json` (not `.json.txt`), then `/reload-repair-chest`.  
Invalid JSON keeps previous in-memory settings. JSON is source of truth for  
timers, gold fee, whitelist, manual recipes, full-price-only rules, chest types.

If **OZ Tools** is installed, an **Einstellungen** panel edits gold fee,  
whitelist, and per-item recipes (writes the same JSON). Without OZ, commands +  
JSON still work. Startup drops stations whose chest no longer exists.

## Development
```powershell
.\_tools\bootstrap-libs.ps1 -P rw-repair-chest
cd rw-repair-chest; mvn -B clean verify
```

Agent/spec details: [AGENTS.md](AGENTS.md).

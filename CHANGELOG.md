# Changelog
All notable changes to RepairChest are documented here.  
Format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/);  
versioning follows [SemVer](https://semver.org/).

## [1.3.4] - 2026-12-16
### Changed
- Target Plugin API raised to **0.9.4.5**.

## [1.3.3] - 2026-12-16
### Changed
- OZ Einstellungen UI uses shared UITheme roles (needs OZ Tools **0.34+**).
- Scoped player plugin settings registration with cleanup hook on disable.
- Target Plugin API raised to **0.9.4**; OZ Tools compile pin to **0.36.1**.
- README / AGENTS docs cleaned up; repo links use `mahagst`.

## [1.3.2] - 2026-09-20
### Added
- Configurable flat gold fee (`goldFee` / `goldItemName` in `settings.json`).
- `manualRecipes` overrides and `fullPriceOnlyIngredients` flags in settings.

### Changed
- Settings / whitelist handling refactored (map-based entries, leaner OZ UI path).
- Legacy DB migrate path simplified into the plugin enable flow.

## [1.2.8] - 2026-09-17
### Added
- One-shot migration from legacy `repair.db` to per-world SQLite files.

## [1.2.7] - 2026-09-13
### Changed
- Release zip / packaging layout adjusted.

## [1.2.6] - 2026-09-13
### Fixed
- Pricing / settings unit tests updated to match current behavior.

## [1.2.5] - 2026-09-13
### Changed
- Deployment scripts for the plugin refined.

## [1.2.4] - 2026-09-13
### Changed
- `plugin.yml` website URL points at the GitHub API latest-release endpoint.

## [1.2.3] - 2026-09-13
### Changed
- Whitelist management in settings refactored for a clearer load/mutate path.

## [1.2.1] - 2026-09-12
### Changed
- Minor fixes and polish after the 1.2.0 refactor.

## [1.2.0] - 2026-09-12
### Added
- Optional OZ Tools Einstellungen UI (soft-dep; core stays free of OZ imports).
- `settings.json` via Gson (defaults, reload, whitelist mirror in SQLite).

### Changed
- Large codebase refactor: clearer pricing, recipe, and service boundaries.
- Repair pricing supports better item-type tracking and durability checks.
- Manual recipes and full-price ingredient rules introduced in pricing logic.

## [1.1.2] - 2026-09-11
### Added
- Whitelist support for repeater and morning star.

### Changed
- Sign vs chat feedback clarified when no sign is linked.

## [1.1.0] - 2026-09-09
### Added
- Whitelist / recipes for bows and crossbows.

### Changed
- Repair pricing and material consumption refined.

## [1.0.0] - 2026-09-09
### Added
- First public release: named repair stations (chest + optional sign).
- Debounced scan, quote on sign/chat, soft-lock repair, durability then consume.
- Admin commands: make/remove chest and sign, info, reload.
- Default whitelist for drill, chainsaw, and lawn trimmer; SQLite persistence.

[1.3.4]: https://github.com/mahagst/rw-repair-chest/compare/v1.3.3...HEAD
[1.3.3]: https://github.com/mahagst/rw-repair-chest/compare/v1.3.2...v1.3.3
[1.3.2]: https://github.com/mahagst/rw-repair-chest/compare/v1.2.8...v1.3.2
[1.2.8]: https://github.com/mahagst/rw-repair-chest/compare/v1.2.7...v1.2.8
[1.2.7]: https://github.com/mahagst/rw-repair-chest/compare/v1.2.6...v1.2.7
[1.2.6]: https://github.com/mahagst/rw-repair-chest/compare/v1.2.5...v1.2.6
[1.2.5]: https://github.com/mahagst/rw-repair-chest/compare/v1.2.4...v1.2.5
[1.2.4]: https://github.com/mahagst/rw-repair-chest/compare/v1.2.3...v1.2.4
[1.2.3]: https://github.com/mahagst/rw-repair-chest/compare/v1.2.1...v1.2.3
[1.2.1]: https://github.com/mahagst/rw-repair-chest/compare/v1.2.0...v1.2.1
[1.2.0]: https://github.com/mahagst/rw-repair-chest/compare/v1.1.2...v1.2.0
[1.1.2]: https://github.com/mahagst/rw-repair-chest/compare/v1.1.0...v1.1.2
[1.1.0]: https://github.com/mahagst/rw-repair-chest/compare/v1.0.0...v1.1.0
[1.0.0]: https://github.com/mahagst/rw-repair-chest/releases/tag/v1.0.0

# PlayerDex maintainer guide

Rarity edits are enabled by the top-level boolean `"editorMode": true` in `config/playerdex/dex.json`. The default is false. Close Minecraft before changing that field, then relaunch. The ordinary build reads rarity rules only from its bundled resource and never touches `config/playerdex/rarity_list.json`.

With editing enabled, open **Book → Settings → Rarity list**. **Open rarity list file** opens the local file. Save your changes and use **Reload list**. A failed reload preserves the previous working rules and copies the invalid document aside. **Set rarity** on a player page cycles Auto, Common, Uncommon, Rare, Epic, Legendary, and back to Auto. **Remove from list** removes the selected local pin.

Each `players` item supports `uuid`, `name`, `tier`, `note`, `tags`, and `disabled`. Supply a UUID or username. Use your own values in place of the disabled example. The UUID form survives renames. A user-file name-only pin locks to the first observed matching name, ignoring case, and writes the UUID. If the UUID already has a pin, that pin takes precedence and the pending entry is disabled. A reused name can bind to the wrong player. The exported list should use UUIDs for permanent pins. A built-in name-only pin is a static name match and cannot lock itself.

Edit `tiers.nameLength` to tune the `1-2`, `3`, `4`, and `5+` defaults. A matching pin always wins, including a lower tier. The optional note explains the pin. Only the `tags` list becomes chips. Keep the values brief.

**Export for release** writes the merged rules to `config/playerdex/rarity_list_export.json` and shows the path. Review the file, then copy it to `src/main/resources/assets/playerdex/rarity_defaults.json` and rebuild. This includes the local tier and pin choices in everyone's JAR. The bundled file ships with a disabled example and zero real players. The export action never modifies the resource in the installed JAR.

## Local screenshot tour

In a world with `editorMode` enabled, run `/playerdex_tour` (or `/playerdex_tour quick`) at the current GUI scale.
Use `/playerdex_tour full` for GUI scales 1–4 that fit the window, or press Escape to abort.
Find the numbered Minecraft screenshots and `manifest.md` under
`<game directory>/playerdex/tour/<yyyy-MM-dd_HH-mm-ss>/`. The tour uses your existing
entries and photos. The manifest records states it could not display and what to review in each image.

The isolated developer test runs the same client command with `-PplayerdexClientTest -PplayerdexTourTest`.
Enable the maintainer tools in that disposable profile before launching. The development test sets
a larger window so all four scales fit, exercises the real screenshot path, and checks state restoration.

# PlayerDex maintainer guide

With Minecraft closed, set the top-level `"editorMode": true` in `config/playerdex/dex.json`. Relaunch and open the Book's **Editor** tab. **Set rarity** on a Dex entry also opens that player's card. The flag is off by default.

## Players and tags

Search the Players list by name or tag, or use tier and tag bookmarks. The editor lists bundled and local entries. A UUID-only entry uses the Dex's last known name when available. The rest are shown as **Unknown player** with a short ID in the tooltip. **Copy UUID** places the full value on the clipboard.

The player card cycles Auto through Legendary, shows the computed tier and reason, and supports four tags and a 200-character note. A looked-up profile enters the rarity list only after its card changes. The **Tags** page creates, renames, recolors, reorders, and removes definitions. Deleting a definition removes all its assignments after confirmation. Existing text tags migrate into named neutral definitions.

Changes write atomically to `config/playerdex/rarity_list.json`. The previous five files are kept as `rarity_list.backup.1.json` through `rarity_list.backup.5.json`. **Undo last change** restores the first backup. **Reload list** validates changed JSON and retains the live rules after a failed reload. **Export for release** writes `rarity_list_export.json` with the bundled format, including `tagDefinitions` and entries referencing their IDs. Review it before replacing the bundled list. Profile lookup cache values are omitted from the export.

## Profile lookup

**Look up** sends the entered username to Mojang's `api.minecraftservices.com` profile-by-name endpoint after a click. The current UUID and exact name are cached locally for seven days. When needed, the associated skin uses the existing Mojang UUID and texture lookup. **Resolve names** uses the local Dex first, then queries Mojang's UUID profile service for the remaining names, one at a time. It can be cancelled. Neither action creates an encounter.

## Local screenshot tour

In a world with `editorMode` enabled, run `/playerdex_tour` (or `/playerdex_tour quick`) at the current GUI scale.
Use `/playerdex_tour full` for GUI scales 1–4 that fit the window, or press Escape to abort.
Find the numbered Minecraft screenshots and `manifest.md` under
`<game directory>/playerdex/tour/<yyyy-MM-dd_HH-mm-ss>/`. The tour uses your existing
entries and photos for collection states. It also opens empty Dex and Gallery spreads, the welcome
spread, the Profile and photo picker, a temporary customized card, the Editor player list, a
fake looked-up profile, the tag manager, and each restyled Camera Menu tab. The fake lookup
uses a local record. The manifest records each file's review points and any skipped views.

The isolated developer test runs the same client command with `-PplayerdexClientTest -PplayerdexTourTest`.
Enable the maintainer tools in that disposable profile before launching. The development test sets
a larger window so all four scales fit, exercises the real screenshot path, and checks state restoration.

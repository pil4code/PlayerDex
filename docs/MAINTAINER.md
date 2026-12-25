# PlayerDex maintainer guide

With Minecraft closed, set the top-level `"editorMode": true` in `config/playerdex/dex.json`. Relaunch and open the Book's **Editor** tab. **Set rarity** on a Dex entry also opens that player's card. The flag is off by default.

## Players and tags

Search the Players list by name or tag, or use tier and tag bookmarks. The editor lists bundled and local entries. A UUID-only entry uses the Dex's last known name when available. The rest are shown as **Unknown player** with a short ID in the tooltip. **Copy UUID** places the full value on the clipboard.

The player card cycles Auto through Legendary, shows the computed tier and reason, and supports four tags and a 200-character note. A looked-up profile enters the rarity list only after its card changes. The **Tags** page creates, renames, recolors, reorders, and removes definitions. Deleting a definition removes all its assignments after confirmation. Existing text tags migrate into named neutral definitions.

Changes write atomically to `config/playerdex/rarity_list.json`. The previous five files are kept as `rarity_list.backup.1.json` through `rarity_list.backup.5.json`. **Undo** goes back one change at a time, up to five. Automatic name locks and lookup cache updates use no undo step, and a note counts as one change after a short pause in typing. **Reload list** validates changed JSON and retains the live rules after a failed reload. **Export for release** writes `rarity_list_export.json` with the bundled format, including `tagDefinitions` and entries referencing their IDs. Review it before replacing the bundled list. Profile lookup cache values are omitted from the export.

The shipped list is stored in the mod as the default rarity roster. The
Editor can layer local changes on top. Here is a disabled example of the
local format.

```json
{
  "tagDefinitions": [{"id": "example", "label": "Example tag", "color": "neutral", "icon": "none"}],
  "players": [{"name": "ExampleOnly", "tier": "COMMON", "disabled": true, "tags": ["example"]}]
}
```

## Profile lookup

**Look up** sends the entered username to Mojang's `api.minecraftservices.com` profile-by-name endpoint after a click. The current UUID and exact name are cached locally for seven days. When needed, the associated skin uses the existing Mojang UUID and texture lookup. **Resolve names** uses the local Dex first, then queries Mojang's UUID profile service for the remaining names, one at a time. It can be cancelled. Neither action creates an encounter.

## Local screenshot tour

In a world with the maintainer tools enabled, run `/playerdex_tour` or
`/playerdex_tour quick` at GUI scales 2 and 3. Add `full` for scales 1–4. A
scale is skipped when the window is too small. The tour saves quality-92 JPEGs
by default. Add `png` for lossless output.

The default dataset is a temporary snapshot of the current collection. Add
`empty` for a fresh collection or `stress` for 5,000 synthetic entries and
600 photos. Examples include `/playerdex_tour full` and
`/playerdex_tour quick stress png`. The previews write only to an isolated
temporary directory. Press Escape to abort and restore the original screen,
GUI scale, perspective, and mouse-grab state.

Find the screenshots and `manifest.md` under
`<game directory>/playerdex/tour/<date>-<dataset>-<id>/`. The manifest records
the Minecraft and mod versions, window and framebuffer dimensions, GUI
scales, intended review points, and any skipped states. A full real-data
tour in a window also captures Auto at 1280 × 720 and 1920 × 1080, then restores
the starting size. Real-dataset screenshots can
contain names and photographs from your local collection.

The isolated developer test runs the same client command with
`-PplayerdexClientTest -PplayerdexTourTest`. Enable maintainer tools in that
disposable profile before launching. The larger test window fits all four
scales and the test checks client state after the run.

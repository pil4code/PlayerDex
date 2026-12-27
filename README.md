# PlayerDex

PlayerDex is a client-side encounter book and camera for Hypixel SkyBlock. Press **J** or enter **`/playerdex`** in-game to open the book. The command runs on the client. Open **Settings** from the book to edit PlayerDex controls, or use **Mods → PlayerDex → Configure** if [Mod Menu](https://modrinth.com/mod/modmenu/version/iRo7AZXf) is installed. The **Issues** button on the same page opens the [PlayerDex issue tracker](https://github.com/pil4code/PlayerDex/issues).

In the keybind editor, select a binding and press a key or mouse button. **Backspace** clears it, **Esc** cancels the edit, and **Reset** restores the default. Changes also appear in Minecraft's regular Key Binds menu.

Minecraft keeps existing bindings when you upgrade. The reset icon restores a control’s default. **More keys in Minecraft Controls** opens the full PlayerDex category.

## Encounter book

- On Hypixel, PlayerDex checks for nearby, visible players about once a second. It requires a loaded player entity and a matching client player-list entry, skips the local player, and uses the UUID version to filter typical NPCs.
- The book lists players by most recently seen. Search by username, an old name or note text, page through the results, and select an entry to see their portrait, first and last sightings, and encounter count.
- A return counts as a new encounter after at least 30 seconds out of view. Each record is keyed by UUID so it follows the player through username changes. The Book remembers up to 20 old names per player and shows them on the entry, or when you hover over the name. Location is stored as `unknown`.
- Use **Settings → Notifications** to control first-encounter and achievement toasts. Notifications never show rarity or tags.
- Page turns and book sounds can be switched off with **Settings → UI effects**.

## Collection

- Name length sets the default rarity. Five or more characters are Common, four Uncommon, three Rare, and one or two Epic. A built-in list can pin a different tier. Sightings are a separate count and sort option.
- Rarity has a shape and color. **High contrast rarity** adds a dark-on-light badge option. Short names and built-in labels appear as neutral tags in the details. Hover over a row to see the rarity reason and all tags.
- Pull the bookmarks along the Book's left edge to filter by favorites, photos, notes, rarity, tags, name length, or recency. Different ribbons combine with AND. Picks within a ribbon combine with OR. **Clear (N)** appears when at least one filter is active. Filters reset when a new Book opens.
- Sort by recent sighting, first sighting, encounters, rarity, name, name length, or photo count. Rarest sorts by highest tier, shortest name, fewest encounters, then name.
- **Achievements** displays earned patches in two pages, with empty slots for locked achievements. Hover for requirements or the date earned. A few achievements are secret and stay hidden until you earn them. The Earned, Locked, Category, and Recently earned bookmarks can be combined, and the sort button switches between default order and newest earned first.
- Notes and favorites follow the player's UUID. The **Gallery** tab shows all captures, including selfies, and the **Photos** button on an entry opens that player's gallery.

## Your profile

Select your head on the Book’s top edge to open **Profile**. Your card uses the local skin and the same name-length rarity rules and built-in list as the collection. Choose a frame and backdrop, write a 40-character motto, and pick a featured photo from pictures you appear in, with selfies first. Until you choose one, the card shows your newest selfie or photo. **Clear photo** or removing the chosen photo leaves an empty polaroid.

The other page shows collection totals, rarity distribution, the five most seen and five newest players, progress toward achievements, and recent photo statistics. Click a player to open their entry. Scroll the right page to see more.

## Share cards

**Share** on an entry, or **Share card** on your Profile, draws a picture card with the skin, rarity, tags and a few statistics. If there is a photo, you can include it or leave it out. **Copy image** puts the card on the clipboard for Discord, and **Save PNG** saves it in `screenshots/playerdex/`. Notes, old names and locations are never on a card.

## Global Gallery

Search by any credited subject and sort by date, number of players, or zoom. Bookmarks filter to selfies, groups, aspect ratios, zoom over 1.5×, or a recent date range. Gallery thumbnails show the picture area when its bounds are known. Open a thumbnail for the framed print on the left page and details and actions on the right. Click a credited player to jump to their entry.

Deleting from a player's gallery removes that link. Deleting a capture from the global viewer asks for confirmation and removes all its links. Selfies share the global cap and retain their **Say Cheese** and **Photobomb** achievements. Missing or damaged photos display a placeholder and can be removed with **Delete**.

**Photo display quality** defaults to **Original**. It shows the saved dimensions in the viewer. **Balanced** caps the long edge at 1,080 px, and **Performance** at 512 px. Small previews are smoothly downscaled to fit their on-screen size. **Copy image** and **Save PNG** still use the original file. New photos use paper sized to the actual capture with a larger caption margin. Older photos keep their original borders.

### Skins

PlayerDex uses a live skin, then a saved local skin, then a labeled default. Already-loaded skins can be saved during an encounter without network access. Saved PNGs live under `config/playerdex/skins/` and are removed with the associated entry.

**Fetch missing skins now** in Book Settings starts a one-off background job. Closing the Book or changing tabs leaves it running. Settings shows progress, and the Book footer shows a small activity indicator. **Cancel** stops the job and pauses automatic work for this session. Quit also stops it.

**Auto-fetch missing skins** is off by default. The first enable asks for consent. When enabled, it waits briefly for a world to settle and looks for missing skins, including entries added later. Turn it off in Settings to stop automatic work. A one-off fetch is available in either setting.

Both modes send only UUIDs for entries without saved skins to `sessionserver.mojang.com` and request the returned skin by hash from `textures.minecraft.net`. With auto-fetch off and no manual fetch started, PlayerDex makes no requests. Rate limits and temporary failures reduce parallelism and retry with backoff. An unavailable entry waits seven days before another automatic attempt. A manual fetch can retry it immediately.

## Camera

1. Press **Y** or click the camera shortcut on the Book. **Y**, **Escape**, or opening the Book exits camera mode.
2. Move and aim manually. With **PlayerDex zoom** on, scroll to zoom from **1× to 4×** by default. **Slower aim when zoomed** slows mouse turns while using that zoom. With PlayerDex zoom off, the wheel and any configured zoom keys are available to Minecraft or your zoom mod. Zoomify, Ok Zoomer, and Logical Zoom are detected by their Fabric IDs.
3. Aim with the LCD's corner guides and center focus box. Ticks mark credited players, and the main subject's name appears below the LCD. The smaller status display on the camera body shows effective zoom and the credited count. The exposure counter includes shots later removed from the gallery.
4. Press **left click** or **Enter** to shoot. The shutter can skip the raise animation and has a 750 ms cooldown. The PNG shows the visible scene inside the aperture, including terrain and visible nametags. Camera controls, glare, markers, and the vanilla HUD stay out of the PNG. A successful shot can close and open the shutter blades, flash, freeze the scene, and eject a developing polaroid. With nobody eligible, it shows **No one in frame**.
5. Open the **Gallery** of any credited player to see the shot. One PNG can appear in several galleries. The closest subject to the center is the main subject, and up to three visible players receive credit by default.

**Settings → Display → Camera shortcut** offers **Auto**, **Pocket**, **Mini**, and **Off**. Auto fits the leather pocket below the Book in whole-pixel steps, tries the top edge next, and falls back to the anchored Mini. Hover to see the bound camera key. On a pocket, click to lift the camera into view. With UI effects off the camera opens immediately. Off hides the shortcut and keeps the camera key available.

**Full body** brings a handheld camera close to the viewer. **Compact** uses a thin bezel, a raised shutter, and a slim strip below a smaller window. **Minimal** uses translucent guides. Choose Wide 16:9, Classic 3:2, Square 1:1, or Portrait 3:4 in the Camera Menu or cycle through the format control on the viewfinder. Standard 4:3 and all quality presets are in **Camera Menu → Photo**. Every marker style, including dots, is in **Camera Menu → Subjects**. **UI effects** controls resizing, camera animations, and book motion.

In **Camera Menu → Camera**, **Compact window size** targets 40%, 50% (default), or 65% of the screen height. Wide formats and small windows can constrain the aperture further. At the default size, the whole Compact camera fits within 60% of the screen width and height. The strip drops the film counter first, then shortens the readout, then wraps the controls. A smaller window captures fewer source pixels at 1×. Photo quality settings never upscale the source.

Hold **Right Shift** in camera mode and use the sliders icon to open the Camera Menu. The live preview stays beside it. **Photo** has capture format, quality, film look, self-timer, flash, shutter sound and playback. **Camera** has styles, grid and Compact-only window size. **Scene** has camera-only nametag hiding, selfie mode and built-in zoom. **Subjects** has marker style and names, photo distance, and which players get credit. **More** has the remaining camera options, including sensitivity and dimming. Open the same settings using **Open Camera Menu** in the Book. **Escape** or **Done** closes the menu.

**Photo → View last photo** opens playback. Use its buttons for photo actions. Delete in playback removes the shared exposure. Delete from a player's Book gallery removes just that gallery's link.

**Film look** develops new photos as **Natural**, **Warm**, **Faded** or **Black and white**. The look becomes part of the saved picture and cannot be removed later. The viewfinder keeps its normal colors.

**Self-timer** waits 3 or 10 seconds after you press the shutter, which leaves time to line up a group selfie. A countdown shows in the viewfinder. Press the shutter again or **Escape** to stop it. Both options can also have a key in Minecraft's Key Binds.

Use **Copy image** or **Save PNG** in playback or in a Book gallery. In the viewer, **Use as portrait** pins the open photo to its entry’s detail page. The newest remaining photo becomes the portrait if the pinned one is removed. Gallery dates show relative times with the exact local date and time on hover. Copy puts the full-resolution image on the system clipboard. Save makes a separate PNG in `screenshots/playerdex/` inside the Minecraft profile, with a numbered suffix when a file name is already taken. On Linux, image copy uses `wl-copy` on Wayland or `xclip` on X11.

Press **F5** (Minecraft's perspective key) while the camera is up, or switch **Selfie** in the live Camera Menu's **Scene** tab, to use Minecraft's vanilla front-facing third person. A visible local avatar is credited in the global Gallery. **Say Cheese** unlocks for a selfie and **Photobomb** for a selfie with another eligible subject. **Hide nametags** is in the same tab.

By default, credited subjects get brackets. The main subject gets a name plate when there is room. Existing marker selections are preserved. Enable **Other marker names** for extra name plates. PlayerDex uses plain profile names and skips a plate when that player's Minecraft nametag is already in the viewfinder. The main subject's credit remains on the camera's bottom line. The minimum projected subject height applies to both markers and photo credit. Tiny subjects may still get a marker without a name plate.

| Control | Default |
| --- | --- |
| Open PlayerDex | J |
| Toggle camera | Y |
| Take photo | Enter |
| Zoom in / out | Unbound. Use the mouse wheel |
| Hold camera cursor | Right Shift |

Left click takes a photo within camera mode and scrolling adjusts built-in zoom. With UI effects on, shots play a short focus, shutter, flash and developing sequence. The shutter can be used while the prior print is developing. Additional bindings, including pause tracking, start unbound. Copy, Save, Delete and Show in book use playback buttons.

### Screenshots

![The Book with a player entry open and the camera in its pocket](docs/images/book.png)

![The viewfinder framing two players](docs/images/viewfinder.png)

![The finished photo developing in the camera](docs/images/polaroid.png)

![A group photo open in the Gallery](docs/images/gallery.png)

![A share card](docs/images/share-card.png)

## Local data and settings

**Book → Settings → Data** holds the local data controls. Data shows storage usage, explains the skin fetch, and opens the local data folder. Scroll either page to reach its remaining controls or details on smaller windows. **Delete all photos**, **Reset dex**, and **Delete entry** require confirmation. Reset deletes entries, notes, favorites, and internal photos and links. Unlocked achievements and separate exported PNGs are kept. Delete entry retains a group photo if another gallery still links to it.

### Backups

**Data → Back up or restore** saves your players, notes, photos, saved skins, achievements and settings in one zip file in `playerdex-backups/`, inside the Minecraft profile. To move to another computer, copy the file into that folder there and select it in the list.

Restoring replaces the current Dex. PlayerDex checks the file first and backs up your current Dex, so you can go back. Damaged photos are left out. A backup from a newer PlayerDex version is refused. Permission to contact Mojang for skins, Minecraft key bindings and the maintainer rarity list are not restored. Backups are not encrypted, and Reset dex does not delete them.

Tracking defaults to **Hypixel only**. **All servers** includes other multiplayer servers and local worlds. **Off** disables tracking. You can pause either active scope in Settings or bind **Pause tracking**. When tracking is paused or out of scope, the viewfinder shows the paused status and the shutter cannot save or credit a shot. The first Book opening shows a welcome spread with your current bindings. Select **Got it** to remember it. **Show welcome again** is in Book Settings.

Photo storage defaults to **1 GiB**. Choose a different limit or **Unlimited** in Data. If a new shot would exceed the limit, the camera shows a warning and skips the save. The Book shows a warning when the collection reaches the limit or has too little room for the last attempted shot. Existing photos are kept.

- `config/playerdex/dex.json` holds UUID-keyed entries, gallery links, settings, featured portraits, your Profile card, and photo metadata including subject UUIDs, main subject, zoom, and timestamp. Format 6 migrates older books in place. Legacy images stay in their original galleries with a single credited subject and a 1× fallback. The film counter starts at the number of distinct photos still in the Dex when an older book migrates. Encounter and collection edits save about every 30 seconds and at orderly shutdown. Photo changes save immediately.
- `config/playerdex/achievements.json` records achievement IDs and unlock dates separately from entries.
- New PNGs are under `config/playerdex/photos/shared/`. Legacy PNGs stay under `config/playerdex/photos/<uuid>/`. When the per-player limit is exceeded, the oldest gallery link is removed. A shared PNG is deleted after its final link is removed. Lowering the limit in **Data** asks first, then removes the oldest links right away.
- If part of `dex.json` is damaged, PlayerDex skips that part, keeps the rest, and saves the original as `dex.broken-<id>.json`. If the file cannot be read at all, the original is kept under the same kind of name and a new Book starts. A chat message explains both cases. Data from a newer PlayerDex version opens read-only and is never changed. Unreadable achievements are kept as `achievements.broken-<id>.json`. A missing or unreadable PNG shows **Photo unavailable** in the gallery. Unreadable PNGs are moved aside when possible.

See the [settings reference](docs/SETTINGS.md) for defaults and locations. Close Minecraft before editing `dex.json`, then restart to apply changes. Keep the existing `entries` object.

| JSON field | Default | Purpose |
| --- | --- | --- |
| `camera.maxPhotoDistance` | `48` | Maximum distance in blocks, from 1 to 64 |
| `camera.maxPhotosPerPlayer` | `20` | Photos retained per player, from 1 to 100 |
| `camera.maxZoom` | `4` | Maximum viewfinder zoom, from 1× to 8× |
| `camera.playerDexZoom` | automatic | On in a clean client, off when Fabric detects a known zoom mod. Set `true` or `false` to override |
| `camera.scaleSensitivity` | `true` | Divide mouse turn deltas by PlayerDex's zoom while active |
| `camera.preferences.choices.SHORTCUT` | `"auto"` | Choose `"auto"`, `"pocket"`, `"mini"`, or `"off"` |
| `skinFetch.automatic` | `false` | Enable in Settings to see and accept the disclosure |
| `camera.preferences.choices.STYLE` | `"camera_body"` | Full body, `"compact"`, or `"minimal"` |
| `camera.preferences.choices.COMPACT_SIZE` | `"medium"` | Compact window size. Use `"small"`, `"medium"`, or `"large"` |
| `camera.preferences.choices.ASPECT` | `"wide"` | Wide, Classic, Standard, Square, or Portrait |
| `camera.preferences.choices.LOOK` | `"natural"` | Film look. `"natural"`, `"warm"`, `"faded"`, or `"mono"` |
| `camera.preferences.choices.TIMER` | `"off"` | Self-timer. `"off"`, `"3"`, or `"10"` seconds |
| `camera.preferences.choices.GRID` | `"off"` | Rule-of-thirds guide |
| `camera.preferences.choices.QUALITY` | `"medium"` | Scene long edge up to 246, 640, 1024, 1536, or 2048 pixels. Native keeps the source size up to 2048 pixels. Smaller crops stay at their source size |
| `camera.preferences.choices.SCALE` | `"auto"` | Auto or `"1"` through `"5"` |
| `camera.preferences.choices.DIMMING` | `"0"` | Compact and Minimal have a clear surround by default. Select a percentage to shade the surround |
| `camera.preferences.choices.MARKERS` | `"brackets"` | Brackets, `"ticks"`, `"corners_only"`, `"name_only"`, `"dot"`, or `"off"` |
| `camera.preferences.choices.MARKER_NAMES` / `MAIN_ONLY` | `"off"` / `"off"` | Secondary names and main-marker-only display |
| `camera.preferences.choices.NAMETAGS` | `"off"` | Off, `"players"`, or `"all"` during camera mode |
| `camera.preferences.minimumSubjectPercent` | `6` | Minimum visible frame-height percentage for markers and credit |
| `camera.maxSubjects` | `3` | Credited players in a single shot, from 1 to 12 |
| `camera.shutterSound` | `true` | Play the local vanilla shutter sound |
| `camera.preferences.choices.FLASH` | `"on"` | Show the short white flash |
| `camera.freezeFrame` | `true` | Briefly hold the captured scene inside the viewfinder |
| `camera.developPreview` | `true` | Eject a polaroid from the slot and fade it into color |
| `camera.savedMessage` | `true` | Show the saved-photo confirmation |
| `collection.achievementToasts` | `true` | Show a toast when an achievement unlocks |
| `collection.uiEffects` | `true` | Enable book motion, UI sounds and camera animations |
| `collection.noteMaxLength` | `200` | Limit new note edits to 1–200 characters |
| `notifications` | `true` | Show encounter and achievement notifications |

Older style, grid, flash, and ratio settings migrate on load. The old default switches to Wide, and custom ratios map to the closest preset. Photos saved before aspect metadata keep their original PNGs and show **Original** in Gallery. Photo sizes depend on the crop and compression. Settings shows an estimated bound for each quality, and galleries use small GPU thumbnails.

## Build and run

Requires **JDK 25**. PlayerDex supports Minecraft **26.2** and **26.3** with Fabric Loader **0.20.1** or newer. The game, Fabric API and Mod Menu versions for each are in `versions/<version>/version.properties`.

Shared code is in `src`. `versions/<version>/java` holds the few files that differ between Minecraft versions. Commands build for 26.2. Add `-Pmc=26.3` to any of them for 26.3.

Run from the PlayerDex project directory.

| Task | macOS / Linux | Windows PowerShell |
| --- | --- | --- |
| Build and run unit tests | `./gradlew build` | `.\gradlew.bat build` |
| Run unit tests | `./gradlew test` | `.\gradlew.bat test` |
| Start the development client | `./gradlew runClient` | `.\gradlew.bat runClient` |

The JARs end up in `build/libs` for 26.2 and `build-26.3/libs` for 26.3. For a regular installation, put the JAR for your Minecraft version and the matching Fabric API into the `mods` folder of your Fabric profile.

Use **Camera Menu → More → Camera enabled** to disable the camera if a renderer or zoom mod conflicts with it. See the manual compatibility checklist in `docs/TESTING.md`. Mod Menu is optional. Pass `-PwithoutModMenu` to omit it from a development run.

To check framing, enter camera mode with a player and a distinctive landmark in the viewfinder. Scroll in, let the image settle, and compare the saved PNG to the scene inside the lens. Repeat after resizing the window or changing the GUI scale. Test both shutter controls, then press Escape and check your usual HUD and view. With another zoom mod installed, turn **PlayerDex zoom** off, use the other mod's key or wheel, and compare its view to the photo. Try again with everyone behind a wall and check that no shot is saved.

For Compact, switch between Small, Medium, and Large and try Portrait at a high GUI scale. Hold the free-cursor key and hover over the format and quality icons in all three styles. The tooltips give the full settings. With players close together or near the viewfinder edges, toggle **Other marker names** and compare the overlay with **Hide nametags** on and off. Check that the main credit line and gallery credits agree with the marked players.

For camera options, change format and style in the Camera Menu and compare group credits across layouts. Hold Right Shift, click a control, and release it while looking at a landmark to check aim restoration. Choose Native and Portrait, take a selfie, then open it with **View last photo** and **Show in book**. Cycle **Hide nametags** beside player labels and a text display, then exit the camera. Confirm that the labels and prior perspective return.


For group credit, photograph three visible players and open all three galleries. Remove the shot from one gallery and check the other two still show it. Remove the final link to delete the PNG. Check **Group Photo** under Achievements, then capture a valid shot at maximum zoom to unlock **Zoom Lens**.

To test the collection, star an entry and write a note, then switch to the **Favorites** filter. Open **Profile** to review your collection and **Achievements** for Note Taker. Restart the client to check that the note, favorite, and unlock date persist. Try the shared Gallery and the left-edge filter ribbons.

### Automated client smoke test

Run from the PlayerDex project directory.

| Platform | Command |
| --- | --- |
| Windows PowerShell | `.\gradlew.bat -PplayerdexClientTest runClient` |
| macOS / Linux | `./gradlew -PplayerdexClientTest runClient` |

The flag launches an isolated development client in `build/run/clientGameTest`, or `build-26.3/run/clientGameTest` for 26.3. Fabric Client GameTest opens the real Book with sample entries, activates Gallery, Profile, Achievements, and Settings, checks camera options and the keybind editor, and saves Book, Profile, and Settings screenshots under `build/run/clientGameTest/screenshots/`. It also checks Mod Menu's configure entry point. The Book test operates the game UI directly and saves the six Book views at GUI scales 1 and 2. The camera test also captures all three styles, the five menu tabs, and a fresh framed photo. A separate local-world test profiles tracking and the viewfinder with 200 test avatars, toggles camera mode repeatedly, and checks that the photo texture cache releases its textures.

Client smoke tests belong in `src/gametest`. This source set is available to the flagged client run and stays out of the mod JAR. Run `runClient` without the flag for a normal development session.

## Translations

Use `src/main/resources/assets/playerdex/lang/en_us.json` as the base. Copy it to a file named for the Minecraft locale, translate the values, and keep the keys and placeholders intact. Load the language in a development client and check the Book, Settings, and camera at multiple GUI scales.

## Resource packs

Replace these PNGs under `assets/playerdex/textures/gui/playerdex/` in a resource pack. From the project directory, run `java tools/GenerateArt.java` to regenerate the original UI placeholder art. Run `java tools/GenerateArt.java --release` for the replaceable 128 × 128 mod icon and rarity gems. The 9-slice panels use 24 × 24 textures with a six-pixel border.

| File | Used for |
| --- | --- |
| `cover.png`, `pages.png`, `page_stack.png`, `spine.png`, `shadow.png`, `page_turn.png` | Book chrome and page-turn flap |
| `widget*.png`, `card*.png`, `tab*.png`, `portrait.png`, `note.png` | Book controls, entry cards, and portrait frame |
| `bookmark*.png`, `gem_0.png` through `gem_4.png`, `sparkle.png`, `settings.png`, `gallery.png`, `clock.png`, `sightings.png`, `tape.png` | Book icons and details |
| `camera.png`, `strap.png` | Camera hanging from the Book |
| `camera_back.png`, `camera_lcd.png`, `camera_control.png` | Camera shell and controls. Keep the shell artwork at 880 × 555 with a transparent LCD at (68, 128), 640 × 360 |
| `polaroid.png` | Placeholder frame shown while a photo is unavailable or loading. Keep the artwork at 256 × 320 |
| `ribbon.png`, `ribbon_active.png` | Filter bookmarks. Regenerate with `java tools/GenerateArt.java --ribbons` |
| `icon.png` | Packaged mod icon |

## Safety and privacy

PlayerDex stores UUIDs, usernames, encounter timestamps, gallery links, photos, skin PNGs, notes, favorites, settings, and achievement progress under `config/playerdex/` on this computer. Remove a photo from its gallery, or close Minecraft and delete its PNG from the photo directory. A deleted PNG with a remaining gallery link appears as **Photo unavailable** until you remove that link. Separate exports stay in `screenshots/playerdex/` until you delete them there. Copied images go to the local system clipboard.

## Hypixel compliance

PlayerDex is a passive, cosmetic journal and camera. The player moves, aims, and triggers each shot manually. The optional zoom scales the rendered view and manual turn sensitivity while the viewfinder is active. Selfie uses only vanilla front-facing third person, including its normal positioning and collision. The cursor key toggles the local mouse grab. Nametag modes suppress label drawing for the camera view only. Credits require loaded, rendered player entities inside the aperture, range, terrain line of sight, and minimum visible size. Photos come from the same world framebuffer used for the player's view. The camera pauses passive encounter recording while framing and commits camera credits after a shot. PlayerDex sends no custom packets, calls no Hypixel API, reads no ranks, and generates no input. PlayerDex contacts Mojang only for the optional skin fetch or explicit maintainer profile lookup described in the compliance audit. Rarity and tags are Book displays with no live alerts. Camera markers use the accent color.

Hypixel has **not approved or endorsed** PlayerDex. Use it at your own risk.

## License

The [pil4 License](https://github.com/pil4code/pil4-license/blob/main/LICENSE) covers new original work. You can play for free, inspect the source, make private changes and contribute via pull requests. Modpacks may reference the official Modrinth download with credit. Please ask before reuploading or distributing modified builds.

PlayerDex through 0.2.0 remains under MIT. Earlier MIT grants still cover that material in later versions. See [LICENSE](LICENSE) for both notices. Third-party licenses remain unchanged.

# PlayerDex manual checklist

Use a separate Minecraft 26.2 Fabric profile. Record versions, resolution, GUI scale, and the settings that reproduce any issue. Keep a copy of your Dex before testing deletions or upgrades.

| Scenario | Check |
| --- | --- |
| Clean Fabric profile | Open the Book with J and /playerdex. Confirm Hypixel only is the default. In a local world, check that tracking and the shutter are paused. Choose All servers and check that the Book and camera become available. Remap both keys and use Show welcome again to verify the spread shows the new keys. |
| Optional Mod Menu | Launch with and without it. With it installed, use Mods → PlayerDex → Configure and open Data. |
| Sodium | Compare viewfinder framing against the PNG at 1× and 4×. Check terrain, player models, scene labels and the credited list at the frame edge. |
| Iris with shaders | Repeat with shaders off and on, using a bright and a dark scene. Change shader packs during a session. Verify a failed readback shows a short error and camera state is restored on exit. Try the rendering hooks toggle if there is a conflict. |
| Two zoom mods | Try Zoomify and Ok Zoomer in separate profiles. With PlayerDex zoom off, use each mod's zoom and wheel. Compare framing, markers, and the saved crop. Exit and check your normal sensitivity and hotbar wheel. |
| Skyblocker or another SkyBlock mod | Rebind conflicts, then verify overlays, tooltips, label hiding, and hotbar scrolling return after exit. |
| Fullscreen and GUI scales | Test windowed and fullscreen, resize, change GUI scale, and try all camera styles and portrait orientation. Check the frame, controls, cursor, crop, and Data text on a small window. |
| Exit and focus recovery | Enter from first and third person, toggle selfie, try Right Shift cursor mode, hide labels, zoom, and leave with Escape, Book, Alt-Tab, disconnect, or Quit. Relaunch and confirm HUD, perspective, labels, mouse capture, and ordinary camera behavior. |
| Crowded lobby | Check scan and overlay responsiveness, visibility at walls and frame edges, invisible avatars, small subjects, and markers near the edges. Verify the camera credits only eligible subjects and uses the actual viewfinder scene. |
| Upgrade a previous release | Back up the profile, update, and compare old entries, notes, favorites, gallery links, PNGs, and achievements. Start with fewer than 25 entries and then test at and above the threshold. |
| Data actions and storage | Cancel and confirm each destructive prompt. Delete one participant in a group photo, then delete its final gallery link. Verify Reset dex keeps unlocked achievements and separate exports. Lower the cap and confirm that a blocked shot reports the limit while existing files remain. |
| Missing or corrupt files | With Minecraft closed, use a disposable profile to corrupt JSON and one PNG. Confirm the JSON is backed up, that one damaged entry leaves the other entries in place, that chat names the backup file, a broken photo displays an unavailable state, and other valid photos open. |
| PNG contents | Shoot with markers, flash, overlays, and body chrome enabled. Compare the PNG with the aperture and verify it contains the world scene without those UI elements. |

Run the unit suite with the Gradle `build` task. Add `-PplayerdexClientTest` to `runClient` to exercise the Book UI, camera stress test, and photo texture cache using Fabric Client GameTest. Add `-PwithoutModMenu` to test optional dependency handling.

## 0.3.0 checks

Run these on Minecraft 26.2 and 26.3. Minecraft 26.3 handles windows, keys and the mouse differently, so check keybinds, the camera cursor, fullscreen, Copy image and the folder buttons there too.

| Scenario | Check |
| --- | --- |
| Backup | Save a backup, change a note, and restore it. Confirm the note returns, an automatic backup appears in the list, and restoring that one brings the change back. Put a text file renamed to .zip in the folder and confirm it is listed as unreadable. |
| Share card | Open a card with and without a photo, from an entry and from the Profile. Copy it into another program and save it. Try a long name, a motto and many tags. |
| Film look and timer | Take a photo with each look and compare the PNG. Start the timer, stop it with the shutter and with Escape, then let it finish. Open the Book during a countdown and confirm no photo is taken. |
| Old names | Meet a player again after a name change, search for the old name, and hover over the name in the entry. |
| Achievements | Confirm that secret patches show a question mark until they are earned. |

## Local test results

The offline build, unit suite and client tests passed with and without Mod Menu 20.0.3. The isolated world used 200 local test avatars. Both runs fired the camera and waited for a saved exposure.

| Run | Mean encounter scan | Mean overlay draw |
| --- | ---: | ---: |
| With Mod Menu | 0.076 ms over 20 scans | 0.309 ms over 110 frames |
| Without Mod Menu | 0.070 ms over 20 scans | 0.283 ms over 107 frames |

The tracking sample includes 400 tick calls. The overlay timing excludes vanilla rendering and subject projection. Each run toggled camera mode 100 times and opened 100 distinct photos, with six textures registered at most and none retained at close.

## Phase 7 checks

| Scenario | Check |
| --- | --- |
| Fresh startup and skin button | Verify the skin job stays idle without a click. On an isolated profile, start it, observe done/total and unavailable counts, then cancel. Test an offline click, a disconnect, and quitting during a fake or controlled request. |
| Rate limits | Use the fake-service test for four concurrent jobs, 429, seconds/date Retry-After, exponential backoff, cancellation, and repeated failure. Avoid deliberately triggering Mojang production throttling. |
| Rarity and tags | Check all name lengths. Verify tiers/chips appear only in the Book, large tag tooltips wrap, and photography and alerts stay independent of rarity. |
| Rarity list tools | With editing disabled, check there is no list file I/O and no editing controls. With editing enabled, add a case-varied pending name, confirm its UUID lock, cycle a pin, reload a broken file, and export and inspect the merged JSON. See MAINTAINER.md. |
| Photos and sharpness | Compare one large and one small PNG in Original, Balanced, and Performance. Compare Copy image and Save PNG to the saved file. Switch quality while browsing and check closing and reopening releases textures. |
| Frame and overlay | Capture all aspect ratios, with and without world text or particles nearby. Compare the raw PNG with the aperture, especially its lower edge. Check that the new paper follows the image and the camera/HUD is absent. If the reported dark band, cyan blocks, or black speckles recur, keep the original PNG and a frame screenshot from the same shot. |
| Global Gallery | Verify group captures appear once, selfies are included, subject search and the ribbon filters combine, and a subject button opens its entry. Remove one link in a per-player viewer, then delete the entire capture in the global viewer. Try a missing or corrupted file. |
| Ribbons and windows | Try narrow windows and several GUI scales. Use Tab and Enter, pull a ribbon repeatedly, pick multiple values, clear filters, and toggle UI effects. |
| Upgrade from 0.0.6 | Back up the profile. Confirm old photos, notes, favorites, skins and achievements survive. Old saved rank/cape values are retained without being used. Check new photos and selfies after the upgrade. |

The isolated client captured the same subject setup before and after adding a cyan world text display with a translucent background near the lower aperture. The label and its background appeared only in the second raw PNG. Neither PNG contained the PlayerDex overlay. The specific dark band, cyan blocks, and black speckles reported on the live server were not reproduced.

## Phase 7.1 UI checks

- Open Dex, Gallery, Profile, Achievements and Settings at GUI scales 1–6 and narrow the window. Check title rows, long translated labels, full-text tooltips, grouped counts, both page margins, and Escape navigation.
- Pull the recent, tag, and name-length ribbons. Click between choices over an entry, then click outside the panel. Neither click should change the underlying entry. Watch the ribbon's anchored tail and the active count.
- Resize the Gallery to show one, two, or three columns per page. Check captions, date lines, legacy uncropped cards, and consistent cover cropping of known PNG scene bounds. Open each type in the viewer. Test subject jumps and the separate per-player and global delete confirmations.
- Take a fresh wide and portrait shot after enabling camera guides and markers. Compare each raw PNG to the actual aperture. Check the paper shape, absence of old gray bars, and lower edge. If a band or stray color reappears, preserve the original PNG and a screenshot of the same scene. Repeat with a nearby world label or particles to distinguish world content.
- On a fresh profile, verify that the assigned defaults are J, Y, Enter, and Right Shift. Zoom keys and extra actions start unbound. Test zoom with the wheel and rebind one key to check its actual name on the welcome cards, in Settings, and in a tooltip. In camera playback check Copy image, Save PNG, Delete, and Show in book from their buttons.
- At GUI scales 1 and 2, compare all three styles and all five Camera Menu tabs. Check the live preview stays beside the panel, the Full body shutter is a ring, and Compact/Minimal open without surround dimming by default.

The isolated Phase 7.1 client run exercised Book bounds and modal clicks with actual widgets, tested the six default mappings against the runtime vanilla defaults, and saved the Book views, three camera styles, and each Camera Menu tab at GUI scales 1 and 2. A fresh PNG checked the saved scene rectangle and wider paper. It contains the deliberately added in-world text and excludes the PlayerDex guides and camera body.

## Phase 8 checks

| Scenario | Check |
| --- | --- |
| Camera shortcut | Use Auto from a tall window down to a compact one and change GUI scale. Confirm bottom pocket, top pocket when it fits, and Mini fallback. Hover both pockets, click the visible camera, and click nearby empty pixels. Check the shortcut keeps clear of tabs and ribbons. Test the animation with UI effects on and off, plus Off with the camera key. |
| Achievements | Hover an earned patch, a fresh patch, and a locked slot. Confirm the sparkle clears after hover, the unlock date stays, and the locked slot shows a requirement and progress. Toggle Earned, Locked, Category, and Recently earned, then Clear. Cycle sort and paginate at narrow widths. |
| Skin background job | Use a fake service for repeated 429, temporary errors, both Retry-After formats, and a missing UUID. Start in Settings and close it. Confirm progress survives and Cancel stops the job. Start with auto-fetch off, cancel first-use consent, then enable and turn it off. Test the retry window without contacting Mojang. |
| Maintainer capture | Review the full set across available GUI scales using the procedure in MAINTAINER.md. Check restored screen, GUI scale, camera mode, perspective and cursor state after completion or Escape. |

The isolated Phase 8 client completed all four GUI scales at 1440 × 900 and saved 118 screenshots.
The manifest records six pocket states skipped because the artwork could not fit at the higher
scales. The client test also activated the actual shortcut widget and the skin consent controls,
closed Settings while a fake request was running, and verified the saved client settings after the run.

## Phase 9 checks

| Scenario | Check |
| --- | --- |
| Welcome and empty results | Open the Book in a clean profile. Click Got it, close and reopen the Book, then use Show welcome again. Pull the left page ribbons on an empty or filtered Dex and Gallery. Check that the right page hint is still visible and the empty Dex has no entry actions. |
| First photos | In a clean profile, raise the camera and read the hint. Take a first photo, a selfie with F5, and one of someone beyond 48 blocks. Confirm the messages, and that toasts appear after the camera is lowered. |
| Double-clicks and held keys | Double-click Delete all photos, Reset Dex, and Delete in camera playback. Nothing should be deleted. Hold the camera key and confirm it toggles once. Press the Book key with the Book open to close it. |
| Featured prints and relative dates | Open two prints for one player, pin the older one, and reopen the Book. Hover First seen, Last seen and the gallery timestamp for the exact local time. Delete the pinned photo and verify the remaining newest photo is shown. |
| Profile | Change the frame, backdrop and motto. Pick a selfie, then a group photo. Restart the client to verify persistence. Delete the chosen print and check the placeholder. Scroll stats, open an entry from a face tile, and click a progress bar to open Achievements. |
| Editor | Follow MAINTAINER.md. Test empty, invalid, failed, cached and successful lookup states with a fake service. Check the name fallback, tag colors, deletion confirmation, shortcuts, undo and release export. |
| Camera feedback and menu | Set Camera UI scale to Auto and then increase it at GUI 2. Check the bezel, LCD, preview spacing, and clipped-label tooltips. Verify the order of the feedback, take a second photo while the print develops, then repeat with sound, flash and UI effects off. |
| Gallery stress | Browse thumbnails while images load, switch viewer photos repeatedly, then close the screen. The developer fixture decodes 512 synthetic PNGs and checks the texture limit and release. |

### Phase 9 performance measurements

The isolated Fabric client sampled 40 operations after 12 warm-ups using a local copy of
2,502 entries and 56 photos. Screen openings include Minecraft's forced presentation at
60 Hz. Query timings cover render-thread work and exclude disk decoding.

| Operation | Median | p95 |
| --- | ---: | ---: |
| Open Book | 16.666 ms | 16.669 ms |
| Dex page by wheel | 0.053 ms | 0.104 ms |
| Apply or clear the has-photo filter | 0.445 ms | 1.011 ms |
| Open Profile | 16.665 ms | 16.725 ms |
| Open Gallery | 16.666 ms | 17.021 ms |
| Gallery query with a rebuilt catalog | 0.154 ms | 0.221 ms |
| Gallery query with the cached catalog | 0.012 ms | 0.017 ms |
| Profile stats computed synchronously | 1.853 ms | 2.112 ms |
| Read the completed Profile stats cache | 0.001 ms | 0.001 ms |

The quick screenshot tour on the same real-collection copy saved 37 images in 18.70 seconds.
A full synthetic tour saved 150 images across GUI 1–4 in 81.14 seconds. Six oversized pocket
states were skipped. The full test checks the original screen, GUI scale, perspective, mouse
grab and camera settings after the tour. It also clicks Got it and picks up the real camera
widget in a disposable profile.

### Phase 9 compatibility

The compatibility suite ran in separate offline Minecraft 26.2 clients because shutter timing
and screen layering changed. It opened every standard Book tab, exercised the Editor in a
disposable fixture, toggled camera mode, zoomed, saved an exposure with a known world label,
and checked the Mod Menu listing and Issues button wherever Mod Menu was present.

| Fixture | Result |
| --- | --- |
| Fabric API alone | Passed the UI and camera suite, performance samples, and 512-PNG texture stress test. |
| Sodium 0.9.2 | Passed. |
| Sodium + Iris 1.11.4 + Solas V3.9 | Passed after the viewfinder binding moved off K. |
| Sodium + Iris 1.11.4 + Complementary Reimagined r5.10 | Passed after the same fix. Iris logged a shader warning about the optional ice-caves biome uniform. The saved photograph rendered correctly. |
| Zoomify 2.17.1 | Passed with the locally available YACL and Fabric Language Kotlin dependencies. |
| Skyblocker 6.11.0 | Passed in the isolated local world. |
| Mod Menu 20.0.3 | Configure and Issues passed. Xaero’s Minimap was absent from the fixture folder. |
| Combined available stack | Sodium, Iris, Complementary Reimagined, Zoomify, Skyblocker and Mod Menu passed together. |

The saved exposures show the world label and players without the camera overlay. Retest the
Mod Menu plus Xaero’s Minimap combination and the full stack with Xaero on a profile that has
its JAR. Live Hypixel, Ok Zoomer, and production Mojang lookups were outside these offline runs.

## Phase 10 release checks

Run the build from a fresh output directory with the Gradle clean and build
tasks. The unit suite checks legacy settings, JSON replacement failures,
layout bounds through GUI 6, tour isolation, and cached camera geometry. The
client suite checks the safe initial Cancel focus, stacked Escape behavior,
image readback, and optional Mod Menu integration.

| Operation | Median | p95 |
| --- | ---: | ---: |
| Open Book | 16.666 ms | 17.053 ms |
| Dex page by wheel | 0.048 ms | 0.136 ms |
| Apply or clear the has-photo filter | 0.431 ms | 1.120 ms |
| Open Profile | 16.665 ms | 16.862 ms |
| Open Gallery | 16.666 ms | 16.863 ms |
| Open Gallery with 600 synthetic photos | 16.666 ms | 16.844 ms |
| Gallery query with a rebuilt catalog | 0.128 ms | 0.162 ms |
| Gallery query with the cached catalog | 0.015 ms | 0.024 ms |
| Profile stats computed synchronously | 2.183 ms | 2.914 ms |
| Read the completed Profile stats cache | 0.001 ms | 0.001 ms |

A 20,000-iteration geometry benchmark after warm-up averaged 0.4082 µs for
a fresh camera control layout and 0.0388 µs for the cached layout. It measures
layout construction in isolation, excluding projection, GUI and rendering.

The real-dataset sample used 2,779 entries and 71 photos. Open times include
Minecraft's 60 Hz presentation. The synthetic run cycled through 200 Dex,
Gallery, Profile, Achievements, Data and viewer openings and checked that
there were zero registered PlayerDex photo and skin textures afterward.
A separate 854 × 480 client repeated the stress pass, paged the Gallery with
the wheel, and removed a PNG while its viewer was open. The viewer released
the old texture, stayed open, and switched to its missing-photo state.
See the [polish log](POLISH_LOG.md) and [release checklist](RELEASE_CHECKLIST.md).

### Phase 10 compatibility matrix

The screenshot render hook changed, so the matrix ran in disposable, offline
Minecraft 26.2 clients. Each run exercised camera entry and exit, zoom,
playback Escape, an actual captured photo, and the Book tabs. The Mod Menu
fixtures exercised its configure entry and stopped at the Issues link prompt.

| Fixture | Result |
| --- | --- |
| Fabric API only | Passed |
| Sodium 0.9.2 | Passed |
| Sodium + Iris 1.11.4 + Solas V3.9 | Passed |
| Sodium + Iris 1.11.4 + Complementary Reimagined r5.10 | Passed. Iris warned about the optional ice-caves biome uniform. |
| Zoomify 2.17.1, YACL and Fabric Language Kotlin | Passed |
| Skyblocker 6.11.0 and Fabric Language Kotlin | Passed |
| Mod Menu 20.0.3 | Passed. Xaero’s Minimap was absent from the fixtures. |
| Combined available stack | Sodium, Iris, Complementary Reimagined, Zoomify, Skyblocker and Mod Menu passed together. |

All eight inspected PNGs show the known world label and player models without
the camera UI. Normal client shots remain PNG while the maintainer tour uses
JPEG by default. Live servers, external link availability, and a second machine
remain manual release checks.

## Phase 10.1 review

The fresh-profile test loads an empty directory. The client suite checks
registered defaults against Minecraft and the active mods, presses the actual
Reset dex button, verifies Cancel has initial keyboard focus, and checks that
Escape leaves the collection intact. Layout tests cover the parchment dialog,
welcome cards, Gallery, and camera shortcut through GUI scale 6. The Auto
shortcut uses the following placements when the requested scale is available.

| Window | GUI 1 | GUI 2 | GUI 3 | GUI 4 |
| --- | --- | --- | --- | --- |
| 854 × 480 | Pocket | Mini | Mini | Mini |
| 1280 × 720 | Pocket | Mini | Mini | Mini |
| 1440 × 900 | Pocket | Pocket | Mini | Mini |
| 1920 × 1080 | Pocket | Pocket | Mini | Mini |
| 2560 × 1440 | Pocket | Pocket | Pocket | Mini |

Minecraft may select a lower effective scale in a small window. The table
tests geometry at all requested scales. The full maintainer tour compares
1280 × 720 and 1920 × 1080 in a window and tests restoration of the initial
size and GUI scale.

The built-in keys J, Y, Enter and Right Shift have no duplicate assignments
in Minecraft 26.2, Sodium, Iris, Zoomify or Mod Menu. Bytecode inspection
also found no conflict with Skyblocker. Left Alt is already used by Skyblocker.
Ok Zoomer and Xaero’s Minimap were absent from the local fixtures.

The confirmation layer changed, so the compatibility matrix ran offline.
Fabric API, Sodium, both Iris packs (Solas and Complementary Reimagined),
Zoomify and Mod Menu passed. Their saved shots show the world text and
subjects with the camera HUD absent. Complementary reported its optional
ice-caves uniform warning. Skyblocker and the combined stack stopped before
display initialization because the sandbox blocked Java's loopback connection.

This session compiled the main, unit-test and client-test sources directly
with Java 25 and the cached Loom dependencies. The sandbox blocked the
Gradle daemon's loopback connection. The same cached Fabric loader launched
the separate Minecraft test profiles.

## Phase 10.2 icon regression checks

Compare the Dex, Gallery and Achievements ribbons, all stress tag icons,
Settings reset buttons, and the keycaps in both camera shortcut tooltips
through GUI 4. Verify that an empty Dex and Gallery have no navigation and
that a maintainer's empty pages retain the Editor tab. Check the four Profile
tiles and both ranking headings at GUI 2 and 3.

The icon unit test scans bundled translations and Java string literals for
non-ASCII UI symbols and verifies the atlas has a painted cell for every
icon. The manifest's glyph check probes Minecraft's active default font
for rendered text passed through PlayerDex's text-fit helper. Vanilla
widgets and text rendered by other mods are outside this check.

The offline launcher for Minecraft 26.2 must use the cached asset index
name 26.2-32. The earlier 0.0.11 launcher passed 32, which dropped the
fallback font and exposed the text-dependent icons. Both tour versions
used Minecraft 26.2.

Compat matrix skipped: nothing fundamental changed

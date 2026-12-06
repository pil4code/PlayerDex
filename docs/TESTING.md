# PlayerDex manual checklist

Use a separate Minecraft 26.2 Fabric profile. Record versions, resolution, GUI scale, and the settings that reproduce any issue. Keep a copy of your Dex before testing deletions or upgrades.

| Scenario | Check |
| --- | --- |
| Clean Fabric profile | Open the Book with [ and /playerdex. Confirm Hypixel only is the default. In a local world, check that tracking and the shutter are paused. Choose All servers and check that the Book and camera become available. Remap both keys and use Show tips again to verify the tip shows the new keys. |
| Optional Mod Menu | Launch with and without it. With it installed, use Mods → PlayerDex → Configure and open Data. |
| Sodium | Compare viewfinder framing against the PNG at 1× and 4×. Check terrain, player models, scene labels and the credited list at the frame edge. |
| Iris with shaders | Repeat with shaders off and on, using a bright and a dark scene. Change shader packs during a session. Verify a failed readback shows a short error and camera state is restored on exit. Try the rendering hooks toggle if there is a conflict. |
| Two zoom mods | Try Zoomify and Ok Zoomer in separate profiles. With PlayerDex zoom off, use each mod's zoom and wheel. Compare framing, markers, and the saved crop. Exit and check your normal sensitivity and hotbar wheel. |
| Skyblocker or another SkyBlock mod | Rebind conflicts, then verify overlays, tooltips, label hiding, and hotbar scrolling return after exit. |
| Fullscreen and GUI scales | Test windowed and fullscreen, resize, change GUI scale, and try all camera styles and portrait orientation. Check the frame, controls, cursor, crop, and Data text on a small window. |
| Exit and focus recovery | Enter from first and third person, toggle selfie, try Alt cursor mode, hide labels, zoom, and leave with Escape, Book, Alt-Tab, disconnect, or Quit. Relaunch and confirm HUD, perspective, labels, mouse capture, and ordinary camera behavior. |
| Crowded lobby | Check scan and overlay responsiveness, visibility at walls and frame edges, invisible avatars, small subjects, and markers near the edges. Verify the camera credits only eligible subjects and uses the actual viewfinder scene. |
| Upgrade a previous release | Back up the profile, update, and compare old entries, notes, favorites, gallery links, PNGs, and achievements. Start with fewer than 25 entries and then test at and above the threshold. |
| Data actions and storage | Cancel and confirm each destructive prompt. Delete one participant in a group photo, then delete its final gallery link. Verify Reset dex keeps unlocked achievements and separate exports. Lower the cap and confirm that a blocked shot reports the limit while existing files remain. |
| Missing or corrupt files | With Minecraft closed, use a disposable profile to corrupt JSON and one PNG. Confirm the JSON is backed up, a broken photo displays an unavailable state, and other valid photos open. |
| PNG contents | Shoot with markers, flash, overlays, and body chrome enabled. Compare the PNG with the aperture and verify it contains the world scene without those UI elements. |

Run the unit suite with the Gradle `build` task. Add `-PplayerdexClientTest` to `runClient` to exercise the Book UI, camera stress test, and photo texture cache using Fabric Client GameTest. Add `-PwithoutModMenu` to test optional dependency handling.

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

- Open Dex, Gallery, Stats, Achievements and Settings at GUI scales 1–6 and narrow the window. Check title rows, long translated labels, full-text tooltips, grouped counts, both page margins, and Escape navigation.
- Pull the recent, tag, and name-length ribbons. Click between choices over an entry, then click outside the panel. Neither click should change the underlying entry. Watch the ribbon's anchored tail and the active count.
- Resize the Gallery to show one, two, or three columns per page. Check captions, date lines, legacy uncropped cards, and consistent cover cropping of known PNG scene bounds. Open each type in the viewer. Test subject jumps and the separate per-player and global delete confirmations.
- Take a fresh wide and portrait shot after enabling camera guides and markers. Compare each raw PNG to the actual aperture. Check the paper shape, absence of old gray bars, and lower edge. If a band or stray color reappears, preserve the original PNG and a screenshot of the same scene. Repeat with a nearby world label or particles to distinguish world content.
- On a fresh profile, verify that the PlayerDex defaults are [, K, Enter, ], apostrophe, and Right Ctrl. Extra actions should be unbound. In camera playback check Copy image, Save PNG, Delete, and Show in book from their buttons.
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

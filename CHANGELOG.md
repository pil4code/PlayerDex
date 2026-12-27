# Changelog

## 0.3.0

### New

- Available for Minecraft 26.3 as well as 26.2.
- Back up your whole Dex to one file and restore it, also on another computer. Your current Dex is backed up before a restore.
- Make a share card from any entry or your own Profile. Copy it for Discord or save it, with or without the photo.
- Choose a film look for new photos: Warm, Faded, or Black and white.
- A 3 or 10 second self-timer for group selfies, with a countdown in the viewfinder.
- Fifteen new achievements with their own patches. Four are secret.
- The Book remembers old names. Search finds players by them.

### Changed

- PlayerDex now uses the pil4 License. Versions through 0.2.0 stay under MIT.
- Corrected outdated setting names in the README and added screenshots.

## 0.2.0

### New

- Press F5 while the camera is up to take a selfie.
- The first photos show short control hints. The camera says when someone is too far away or too small.
- Photos credit players up to 48 blocks away by default, up from 24. Saved settings are kept.
- Search covers notes.
- Locked achievements show a faded icon, their name, and your progress. The page updates while it is open.
- Your newest selfie appears on your Profile until you pick or clear a photo.
- New-player notifications show the player's face, and people met within a few seconds share one.
- Empty Dex and Gallery pages show where players and photos will go. The empty Gallery has a camera button.
- The Book key also closes the Book.
- Photo distance, photos per player, the saved message, and achievement notifications have in-game settings. New photos default to Medium quality.
- The Editor can undo up to five changes.

### Fixed

- A double-click can no longer delete all photos or reset the Dex. Delete buttons unlock after a second.
- Notifications wait until the camera is lowered instead of running out behind it.
- Photos are saved even if the camera closes right after the shutter, and save errors are always shown.
- One damaged value no longer empties the Book. The original file is kept, and data from a newer version opens read-only.
- Notes stay with the player you are writing about when new players appear or the window is resized.
- Holding the camera key or Book key no longer flickers.
- The camera explains why it will not open when it is turned off, and why PlayerDex is paused.
- Skin fetching gives up on a profile that keeps failing and finishes the rest.
- Saving no longer makes the game wait for the disk.

### Changed

- Regrouped Settings, Data, and the Camera Menu, with fewer duplicates and plainer descriptions.
- Rarity filters and high contrast use the same gem shapes as the list.
- Narrow Compact cameras show the zoom while zooming and the number of players otherwise.

## 0.1.0

- First public release candidate for Minecraft 26.2 on Fabric.
- Includes the searchable encounter Book, filters, custom Profile card, and achievement patches.
- Includes three manual camera styles, shared group photos, a local Gallery, and PNG export.
- Includes the round Full-body shutter, font-independent Book icons, and on-device data controls.
- Bundles a curated list of player rarity pins and tags for the Book.

## 0.0.13

- Redrew the Full-body camera shutter as a centered, round orange button with a dark bezel and thin light ring.

## 0.0.12

- Replaced font-dependent interface icons with PlayerDex artwork and added a glyph audit to screenshot manifests.
- Restored the compact Profile tiles, grouped welcome keycaps, hid single-page Dex and Gallery navigation, and attached achievement sparkles to the patches.
- Kept the Editor tab visible in empty maintainer tour previews.

## 0.0.11

- Set fresh keybinds to J, Y, Enter, and Right Shift. Zoom keys start unbound.
- Restyled welcome cards, Book confirmations, achievement slots, and notifications.
- Tightened Gallery captions, Profile statistics, Editor tags, and Auto camera shortcut sizing.
- Removed bundled rarity examples and added fresh-profile checks and screenshot manifest metadata.

## 0.0.10

- Polished Book layouts, labels, navigation, and the Data and privacy page.
- Destructive dialogs focus Cancel. Escape closes the playback confirmation before the playback overlay.
- Reused camera control geometry and fixed stale previews after an open photo is removed from disk.
- Expanded the local screenshot tour with JPEG and PNG output, isolated fixtures, and additional review states.
- Removed retired tip controls and unused textures. Added settings, asset, review, and release documentation.

## 0.0.9

- Added the Profile bookmark with a customizable card, a personal photo picker, and cached collection statistics.
- Added maintainer-only player and tag management, explicit Mojang name lookup, local backups and release exports.
- Added a first-open welcome spread, pinned entry portraits, relative dates, and image loading placeholders.
- Resized Book tabs, Gallery thumbnails, achievement patches, and Compact controls. Restyled the Camera Menu and tuned capture feedback.
- Updated default camera bindings to avoid common conflicts and left saved mappings intact.
- Standardized phase versions and added build checks, issue forms, and new screenshot tour states.

## 0.0.8

- Added the camera pocket, an anchored Mini shortcut, and a display setting to choose between them.
- Reworked Achievements into embroidered patches with locked slots, progress tooltips, and filter ribbons.
- Kept skin lookups running after Settings closes. Added throttled retries and opt-in automatic fetching with a first-use disclosure.

## 0.0.7

- Gave every Book tab separate page bounds, spine clearance, fitted labels and locale-formatted counts.
- Fixed ribbon attachment and click handling. Gallery thumbnails show the scene crop when known and the viewer uses both pages.
- Kept six default keybinds, put playback actions on buttons, and moved camera options into the five-tab Camera Menu.
- Fixed camera control art and spacing, kept dimming off by default in Compact and Minimal, and placed live preview beside the menu.

- Simplified rarity to username length and built-in pins. Added tags and hid rank, cape, and legacy shiny features while preserving saved data.
- Added a global photo Gallery, a full viewer, and combinable filter bookmarks. Selfies appear in the global Gallery.
- Improved photo scaling and texture sampling, added three display quality levels, and made new polaroid frames follow the capture dimensions.
- Changed Mojang skin lookup to a cancellable, button-triggered job with parallel requests and rate-limit backoff.

## 0.0.6

- Replaced sighting-based rarity with name length, displayed Hypixel rank, recognized cape history, and UUID pins.
- Added an editable rarity list with live reload, rarity reasons and combinable Book filters.
- Added equipped cape history and silent cape achievements. Removed shiny visuals and kept legacy data.
- Added UUID-keyed local skins and optional throttled Mojang skin lookup with progress, cancellation and retry limits.

## 0.0.5

- Ranked rarity by collection percentile, with ties, a small-collection Unranked state, distinct gem shapes, and high-contrast controls.
- Added Hypixel-only tracking by default, server scope, a pause binding, local data controls, and a global photo storage limit.
- Moved secondary camera options into a collapsed Advanced section and added the Scene page label-rendering note.
- Added camera focus and world-change cleanup, local write handling, and an optional rendering hooks switch.
- Added first-world key tips, English translation resources, and an optional Mod Menu configure entry.
- Packaged the mod with original placeholder art, the MIT license, and release documentation.

## 0.0.4

- Resized Compact and added Small, Medium, and Large window settings. The capture uses the exact smaller aperture, and the control strip reflows on narrow windows.
- Replaced long control labels with fitted icons and quality codes. Tooltips sit clear of buttons and readouts.
- Reduced subject label size and added collision-aware placement. Only the main subject is labelled by default, and PlayerDex skips its overlay name when Minecraft already shows the player's world nametag.

- Simplified the camera buttons and moved advanced settings into a tabbed Camera Menu with a live viewfinder.
- Gave Compact a slim camera body and persistent quick controls with a clear surround by default.

- Added **Copy image** and **Save PNG** to Book galleries and camera playback.
- PNG exports preserve the original image bytes under `screenshots/playerdex/`.

## 0.0.3

- Added five photo formats, three camera styles, five quality presets, camera scale controls, and aspect metadata.
- Added configurable subject markers and a minimum projected subject size for credits.
- Added camera-only nametag controls, vanilla front-facing selfies, the Me gallery, and two selfie achievements.
- Added hold-to-click camera controls, rebindable shortcuts, and local playback with Delete and Show in book.

- Replaced the full-screen camera panel with a handheld camera back, complete with an eyecup, dials, textured grip, and film slot.
- The main LCD shows a 16:9 live view, corner guides, a focus square, and subject marks. Zoom and shot status sit on the body.

- Fixed split camera zoom with Sodium. The world, player models, viewfinder markers, and saved photo now use the same camera FOV.

- The camera now defaults to K. PlayerDex zoom is optional and defers to detected zoom mods by default. The viewfinder and photo metadata report effective magnification.
- Added an opaque camera body, a minimal viewfinder option, a thirds grid, focus brackets, and one marker per credited subject. The LCD shows zoom, frame count, and lifetime photos.
- Added shutter blades, slide transitions, and photo ejection. Photos keep the viewfinder composition, including after a resize or aspect change.
- Redesigned the Book with ribbon tabs, textured controls, visible-entry cards, a default-skin fallback, a cursor-following player portrait, and taped polaroids.

- Added a manual camera mode with a fixed viewfinder, smooth FOV zoom, a book camera bookmark, and left-click or Enter shutter.
- Photos save the viewfinder scene before GUI is drawn. Group shots appear in each credited player's gallery and share a single PNG.
- Added local zoom and group metadata, Group Photo and Zoom Lens achievements, and migration for existing books and photos.
- Added optional shutter feedback, animated page turns, UI sounds, and a master UI effects toggle.
- Added retextureable placeholder artwork, a mod icon, and MIT licensing.

## 0.0.2

- Added manual player photography, local PNG storage, and per-player galleries.

## 0.0.1

- Added passive encounter tracking, local Dex storage, and the in-game Book.

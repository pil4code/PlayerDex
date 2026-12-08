# Phase 10 polish log

The initial review used 326 full-tour images from a copy of the local collection,
166 stress images and 136 empty-dataset images. I reviewed contact sheets covering
all 628 frames and opened representative issues at full size. Screenshot names below
refer to the initial manifests. Final filenames can have different sequence numbers.

| Initial screenshot or check | Severity | Finding | Change |
| --- | --- | --- | --- |
| 308_achievement_tooltip_earned_gui4.jpg and 142_achievement_tooltip_locked_gui3.jpg | Medium | Title, requirement and date or progress ran together in a long tooltip. | Split and wrapped native tooltip lines. |
| 311_data_privacy_gui4.jpg and 059_data_privacy_gui2.jpg | Medium | The ungrouped privacy line had poor contrast and no room for the storage, skin-fetch and deletion details. | Put the existing controls and privacy text on separate Book pages with scroll controls and a fixed footer. |
| 315_confirm_delete_photo_gui4.jpg and 313_confirm_reset_dex_gui4.jpg | High | The photo dialog used generic Yes and No labels, and destructive actions lacked an explicit safe initial focus. | Used action-specific wording and focused Cancel. The client test verifies focus and Escape. |
| 267_editor_players_gui4.jpg and 269_editor_tags_gui4.jpg | Low | Undo and Export were truncated even at a common window size. | Shortened the button labels and kept their full intent in tooltips. |
| 264_profile_default_gui4.jpg and 097_profile_default_gui3.jpg | Medium | Tracking text was truncated and the largest distribution bar was dark behind its count. | Shortened the label, retained the exact hover date, and used translucent rarity fills. Empty lists now explain how to populate them. |
| 013_profile_photo_picker_gui2.jpg and 098_profile_photo_picker_gui3.jpg | Low | Narrow cards truncated repeated dates. | Kept concise photo types on the card and put the exact date in the hover label. |
| 091_dex_entry_with_tags_and_photo_gui3.jpg | Medium | The long note showed only the field viewport. | Added a full note tooltip without changing the editable text. |
| 255_gallery_empty_gui4.jpg and 088_gallery_empty_gui3.jpg | Low | The first-photo instruction was ellipsized. | Shortened the empty prompt. |
| 272_settings_top_gui4.jpg and 288_camera_menu_camera_gui4.jpg | Low | The free-cursor key and Full body button lost readable letters. | Gave bindings more width and hide a style icon when its label needs the space. |
| 329_camera_shutter_mid_gui4.jpg and 162_camera_shutter_mid_gui3.jpg | Low | The initial preview showed an open aperture. The next fixture captured the fully closed blades instead of the motion. | Pinned an intermediate shutter frame and added a muted developing-print preview using a copied local photo. |
| 080_camera_develop_mid_gui1.jpg from the first final run | Medium | The developing preview stretched a landscape print into a fixed portrait slot. | Fit the preview to the saved image dimensions and test landscape and portrait bounds. |
| 315_achievement_tooltip_earned_gui4.jpg from the final visual recheck | Low | A fresh patch's New label crosses the stitched edge of the artwork. | Give the label a paper background consistent with the Book. |
| 060_data_privacy_gui1.jpg from the first final run | Low | Long byte counts shortened the storage overview. | Display total MiB in the heading and show exact per-file counts and bytes on hover. |
| Camera playback Escape | Medium | Escape closed the whole playback overlay when a delete prompt was armed. | Escape dismisses the pending deletion first, then playback. |
| File deletion with the viewer open | Medium | The cached photograph could remain visible after its file disappeared. | Added a background existence probe for the selected file and discard the stale texture. |
| Steady camera frames | Medium | Identical control geometry and hit targets were rebuilt every frame. | Reuse geometry and hit targets while the frame and options are stable. |
| Upgrade and defaults | Low | The retired first-world tip choices and several unused assets still shipped. | Removed those choices, strings and assets. Migration ignores old tip keys and retains active choices. No user-facing defaults changed. |

## Verification after fixes

The final real and stress tours show the storage totals in one line. The saved
landscape print keeps its proportions during the develop preview, and earned
achievement tooltips show their requirement and date on separate lines. The
small-window client verified the default Cancel focus, Gallery wheel paging,
and the unavailable-photo placeholder after external deletion. The empty tour
lists data-dependent states as skipped in its manifest.

Framing and layout calculations were checked at GUI scales 1–6 and at small,
portrait, and ultrawide sizes. The visual tours ran at 1440 × 900, and a separate
854 × 480 client repeated the Gallery and screen lifecycle checks. Data-dependent
states are skipped with a reason, including empty viewers and the Pocket when it
does not fit. Physical display behavior and multiplayer checks are listed in the
[release checklist](RELEASE_CHECKLIST.md).

## Phase 10.1 follow-up

| Review finding | Severity | Change |
| --- | --- | --- |
| Defaults depended on punctuation keys | Medium | Assign J, Y, Enter and Right Shift. Zoom keys start unbound. Use the actual binding in keycap labels. |
| Welcome steps were split across the spine | Medium | Stack equal cards on one page and align Got it with their footer. |
| Destructive confirmations used the vanilla gray background | Medium | Wrap the confirmation in a parchment panel over the dimmed Book. Keep Cancel in focus. |
| Gallery captions could split names and left gaps between rows | Low | Use one name line with space reserved for extra subjects. Display compact relative times and put expanded times in the tooltip. Use the available grid height. |
| Profile displayed “Since 4 days ago” and rounded small positive shares to zero | Low | Use plural-aware tracking text, show shares under 1%, and hide unavailable scroll directions. |
| Editor chip text was clipped | Low | Use an icon chip when the available width cannot fit the label. |
| New achievement labels crossed stitched borders and locked shapes looked flat | Low | Put a sparkle above the patch and deepen the inset lighting on the locked slots. |
| Initial parchment toast clipped its achievement heading | Low | Shorten it to “Achievement unlocked” and keep the existing notification and sound gates. |
| The Pocket needed more clearance than available at GUI 2 in 1440 × 900 | Medium | Shrink the Pocket by whole pixels and connect the fallback Mini to an anchor on the cover. |
| The default rarity resource carried an example player and tag | Medium | Ship an empty player list and tag definitions. Keep the example in the maintainer guide. |
| 251_camera_playback_gui3.jpg | Low | The Open in Book label was ellipsized in the camera playback footer. | Use the shorter Book label. |

The real-data tour can show a legacy example tag from its saved local rarity
list. The packaged rarity resource has empty player and tag-definition arrays.

The visual review covered all 648 screenshots from the first complete
0.0.11 review pass. The real-data run showed Mini at 1280 × 720 on GUI scales
2 and 3, Pocket at 1920 × 1080 on GUI scale 2, and Mini on GUI scale 3.
The client test confirmed that the original window size, GUI scale, screen,
perspective, and mouse-grab state returned after the tour.

## Phase 10.2 follow-up

| Review finding | Change |
| --- | --- |
| Ribbons, tag chips and resets show missing-glyph rectangles in 0.0.11 | Draw icons from PlayerDex's atlas and labels with the game font. The offline launcher now resolves the cached asset index and loads the normal fallback font. |
| Pocket key hint uses fullwidth bracket characters | Draw the actual binding in the shared keycap component in both Pocket and Mini tooltips. |
| Profile summary used three rows | Restore four tiles in two rows and use tighter statistics rows so both rankings are visible. |
| Welcome camera keys sat in separate halves of the card | Fit adjacent keycaps with a short separator. |
| Empty Dex and Gallery showed inactive arrows and 1 / 1 | Hide navigation when there is only one page. |
| New achievement sparkles floated above their patches | Anchor to the upper-right edge of the patch shape. |
| Empty tour Dex and Gallery hid the Editor | Preserve the maintainer flag on the separate empty preview store. |

The 0.0.10 launcher loaded Unifont. The 0.0.11 launcher requested the
missing filename 32.json, while the cached index was 26.2-32.json. The
ribbon, reset and tag glyphs predated that launcher change. Phase 10.1
also introduced font-dependent fullwidth key brackets. The atlas and
keycap fixes make these controls independent of the font provider.

The final visual review covered all 828 JPEGs. Both full tours (real and
stress) produced 344 frames at GUI scales 1–4. The empty tour produced 140
frames at GUI scales 2 and 3. The manifests found no missing glyphs in
PlayerDex fitted text. Pocket was checked at scales 1 and 2 and the Mini
keycap at all four scales. The real and stress runs show both Profile
rankings without scrolling at scales 2 and 3. The empty Dex and Gallery
show the Editor for the tour's maintainer profile and omit page controls.

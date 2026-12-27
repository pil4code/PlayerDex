package com.playerdex.screen;

import static com.mojang.blaze3d.platform.InputConstants.*;

import com.playerdex.DexControls;
import com.playerdex.UiText;
import com.playerdex.camera.CameraAction;
import com.playerdex.data.DexStore;
import com.playerdex.data.PhotoAspect;
import com.playerdex.data.PhotoMetadata;
import com.playerdex.data.PhotoPaper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public final class BookLayoutTests {
    public static void run() throws java.io.IOException {
        for (int[] window : List.of(new int[]{854, 480}, new int[]{1920, 1080}, new int[]{3840, 2160}, new int[]{768, 1024})) {
            for (int scale = 1; scale <= 6; scale++) {
                var layout = BookLayout.fit(window[0] / scale, window[1] / scale);
                var cover = layout.cover();
                var tabs = BookTheme.tabSlots(cover.x(), cover.y(), cover.width(), List.of(29, 49, 50, 86, 57, 40));
                for (int tab = 0; tab < tabs.size(); tab++) {
                    var slot = tabs.get(tab);
                    check(slot.x() >= cover.x() && slot.right() <= cover.right(), "Tabs fit above the cover");
                    if (tab > 0) check(tabs.get(tab - 1).right() < slot.x(), "Tab slots do not overlap");
                }
                var screen = new BookLayout.Rect(0, 0, window[0] / scale, window[1] / scale);
                check(screen.contains(layout.cover()), "Book fits at GUI scale " + scale);
                for (boolean right : new boolean[]{false, true}) {
                    var page = layout.page(right);
                    var body = layout.body(right);
                    for (var element : List.of(page.line(page.y(), 12), body, page.line(page.bottom() - 14, 14))) {
                        check(page.contains(element) && !layout.spine().overlaps(element), "Page content has no spine overlap");
                    }
                    // Gallery cells, viewer/detail content, and setting columns use these same page bounds.
                    for (var profile : ProfileScreen.statsRows(body)) {
                        check(body.contains(profile) && !layout.spine().overlaps(profile), "Profile rows stay on their page");
                        check(!profile.column(0, 2, 3).overlaps(profile.column(1, 2, 3)), "Profile columns remain separate");
                    }
                    var editorRow = EditorScreen.row(body, body.y() + 17);
                    check(editorRow.height() == 0 || body.contains(editorRow), "Editor rows fit inside the page");
                    var patches = AchievementScreen.grid(AchievementScreen.gridArea(body));
                    for (int i = 0; i < patches.size(); i++) {
                        var patch = patches.get(i);
                        check(body.contains(patch) && !layout.spine().overlaps(patch), "Patch stays on a single page");
                        for (var shape : com.playerdex.collection.Achievement.Shape.values()) {
                            var sparkle = AchievementScreen.sparkleBounds(patch, shape);
                            if (sparkle.width() > 0) check(patch.contains(sparkle), "New marker stays attached to " + shape);
                        }
                        for (int k = i + 1; k < patches.size(); k++)
                            check(!patch.overlaps(patches.get(k)), "Patch cells do not overlap");
                    }
                    int actions = DataScreen.controlSlots(body);
                    if (actions > 0) check(body.y() + (actions - 1) * 17 + 15 <= body.bottom() - 16,
                            "Data controls fit above their footer");
                    int privacy = DataScreen.privacySlots(body);
                    if (privacy > 0) check(body.y() + 15 + (privacy - 1) * 10 + 9 <= body.bottom() - 15,
                            "Data privacy lines fit above scroll controls");
                    var tiles = GlobalGalleryScreen.grid(body);
                    for (var tile : tiles) check(body.contains(tile) && !layout.spine().overlaps(tile), "Gallery tile inside one page");
                    for (int i = 0; i < tiles.size(); i++) for (int k = i + 1; k < tiles.size(); k++)
                        check(!tiles.get(i).overlaps(tiles.get(k)), "Gallery grid does not overlap");
                }
                var welcome = WelcomeScreen.buttonArea(layout.body(true));
                check(layout.right().contains(welcome) && !layout.spine().overlaps(welcome), "Welcome action is clear of the spine");
                var cards = WelcomeScreen.cards(layout.right());
                check(cards.size() == 3 && cards.stream().map(BookLayout.Rect::height).distinct().count() == 1,
                        "Welcome cards have equal heights");
                for (var card : cards) check(layout.right().contains(card) && !welcome.overlaps(card), "Welcome cards clear the footer");
                var dialog = SafeConfirmation.panel(screen.width(), screen.height(), 44);
                check(screen.contains(dialog) && dialog.width() <= screen.width() * 3 / 4, "Dialog stays inside the GUI at scale " + scale);
                var confirm = SafeConfirmation.buttonArea(dialog, 0);
                var cancel = SafeConfirmation.buttonArea(dialog, 1);
                check(dialog.contains(confirm) && dialog.contains(cancel) && !confirm.overlaps(cancel),
                        "Confirmation buttons have independent space at scale " + scale);
                var rail = BookRibbons.rail(layout, 7);
                for (String mode : List.of("auto", "pocket", "mini", "off")) {
                    var shortcut = CameraShortcutLayout.fit(layout, screen.width(), screen.height(), mode, 0);
                    if (shortcut.placement() == CameraShortcutLayout.Placement.OFF) continue;
                    check(screen.contains(shortcut.bounds()) && !layout.cover().overlaps(shortcut.bounds()),
                            "Shortcut is inside screen and outside cover at scale " + scale);
                    var tabRow = new BookLayout.Rect(layout.cover().x(), layout.cover().y() - 16, layout.cover().width(), 16);
                    check(!tabRow.overlaps(shortcut.bounds()), "Shortcut never interferes with tabs");
                    check(!new BookLayout.Rect(rail.x(), rail.y(), rail.width(), rail.height() * 7).overlaps(shortcut.bounds()),
                            "Shortcut never interferes with the ribbon rail");
                    var hit = shortcut.bounds();
                    check(!shortcut.hit(hit.right(), hit.y()) && !shortcut.hit(hit.x() - 1, hit.y()), "Outside shortcut passes through");
                    check(shortcut.hit(hit.midX(), hit.y() + hit.height() / 2), "Visible camera accepts clicks");
                }
                var modal = BookRibbons.panelBounds(layout.left(), rail.y() + rail.height() * 5, 114, 99);
                check(layout.left().contains(modal) && modal.x() >= rail.right(), "Ribbon panel stays on page away from the anchors");
                check(BookRibbons.route(modal, modal.midX(), modal.y()) == BookRibbons.Click.CAPTURE,
                        "Modal consumes clicks over covered list rows");
                check(BookRibbons.route(modal, layout.right().x(), modal.y()) == BookRibbons.Click.DISMISS,
                        "Outside click is consumed while dismissing");
                check(BookRibbons.route(null, 0, 0) == BookRibbons.Click.PASS, "Closed modal allows base input");
            }
        }

        var bottom = CameraShortcutLayout.Placement.BOTTOM;
        var mini = CameraShortcutLayout.Placement.MINI;
        var expected = List.of(List.of(bottom, mini, mini, mini), List.of(bottom, mini, mini, mini),
                List.of(bottom, bottom, mini, mini), List.of(bottom, bottom, mini, mini),
                List.of(bottom, bottom, bottom, mini));
        var commonSizes = List.of(new int[]{854, 480}, new int[]{1280, 720}, new int[]{1440, 900},
                new int[]{1920, 1080}, new int[]{2560, 1440});
        for (int i = 0; i < commonSizes.size(); i++) {
            for (int scale = 1; scale <= 4; scale++) {
                int width = Math.ceilDiv(commonSizes.get(i)[0], scale);
                int height = Math.ceilDiv(commonSizes.get(i)[1], scale);
                var placement = CameraShortcutLayout.fit(BookLayout.fit(width, height), width, height, "auto", 0).placement();
                check(placement == expected.get(i).get(scale - 1), "Auto shortcut at " + width + " × " + height + ": " + placement);
            }
        }
        check(TimeText.compact(0, 56 * 60_000L).equals(net.minecraft.network.chat.Component.translatable(
                "playerdex.time.compact_minutes", UiText.number(56))), "Gallery captions use compact minutes");
        check(TimeText.compact(0, 3 * 86_400_000L).equals(net.minecraft.network.chat.Component.translatable(
                "playerdex.time.compact_days", UiText.number(3))), "Gallery captions use compact days");
        check(ProfileScreen.share(.0002).equals(net.minecraft.network.chat.Component.translatable("playerdex.profile.under_percent",
                java.text.NumberFormat.getPercentInstance(UiText.locale()).format(.01))), "Nonzero rarity shares never display 0%");
        for (int height : List.of(240, 300, 450)) {
            var profile = BookLayout.fit(480, height).body(true);
            check(ProfileScreen.statsRows(profile).size() >= 10, "Compact profile shows ranking headings and first entry");
        }
        var found = java.util.EnumSet.noneOf(CameraShortcutLayout.Placement.class);
        for (int h = 200; h < 700; h++) {
            var shortcut = CameraShortcutLayout.fit(BookLayout.fit(854, h), 854, h, "auto", 1);
            found.add(shortcut.placement());
        }
        check(found.containsAll(List.of(CameraShortcutLayout.Placement.BOTTOM,
                CameraShortcutLayout.Placement.TOP, CameraShortcutLayout.Placement.MINI)), "Auto uses all three placements");
        check(CameraShortcutLayout.fit(BookLayout.fit(854, 600), 854, 600, "auto", 1)
                .placement() == CameraShortcutLayout.Placement.BOTTOM, "Bottom wins when both edges fit");

        var record = com.playerdex.collection.Achievement.DEFINITIONS.stream().filter(a -> a.id().equals("dex_master"))
                .findFirst().orElseThrow();
        var stats = new com.playerdex.collection.DexStats(62, 0, 0, 0, 0, java.util.Map.of(), null, null, 0, 0, 0, 0, 0,
                0, 0, 0, 0, 0, 0, 0);
        var tip = AchievementScreen.tooltip(new com.playerdex.collection.AchievementQuery.Patch(record, null), stats);
        check(((net.minecraft.network.chat.contents.TranslatableContents) tip.getContents()).getKey().equals(record.nameKey())
                        && tip.getSiblings().stream().anyMatch(part -> part.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents text
                                && text.getKey().equals(record.descriptionKey())), "A locked slot shows its name and goal");
        var progress = (net.minecraft.network.chat.contents.TranslatableContents) tip.getSiblings().getLast().getContents();
        check(java.util.Arrays.equals(progress.getArgs(), new Object[]{UiText.number(62), UiText.number(100)}),
                "Locked tooltip shows localized progress and goal");

        var unknown = new com.playerdex.data.RarityList.Player(UUID.randomUUID(), null, null, "", List.of());
        var scratch = Files.createTempDirectory("playerdex-identity-display-");
        try {
            var dex = DexStore.load(scratch.resolve("dex.json"));
            check(!EditorScreen.displayName(unknown, dex).contains(unknown.uuid().toString()), "Editor does not label a player with raw UUID");
        } finally { Files.deleteIfExists(scratch.resolve("dex.json")); Files.deleteIfExists(scratch); }

        long threeDays = 3L * 24 * 60 * 60_000;
        var time = (net.minecraft.network.chat.contents.TranslatableContents) TimeText.relative(100, 100 + threeDays).getContents();
        check(time.getKey().equals("playerdex.time.days") && time.getArgs()[0].equals(UiText.number(3)),
                "Relative time pluralizes and localizes the number");
        var measured = (java.util.function.ToIntFunction<String>) text -> text.codePointCount(0, text.length()) * 6;
        check(TextFit.captionLines("LongPlayerName", 42, true, measured).equals(List.of("LongPla", "yerName")),
                "Long usernames use two lines with no lost characters when they fit");
        for (int width = 0; width < 150; width++) {
            var fit = TextFit.ellipsis("Long player name with emoji " + Character.toString(0x1F4F7), width, measured);
            check(measured.applyAsInt(fit) <= width, "Truncated label stays within the content width");
        }
        check(UiText.number(2121, Locale.US).equals("2,121") && UiText.number(2121, Locale.GERMANY).equals("2.121"),
                "All count formatting uses locale grouping");

        // Minecraft's keyboard defaults, including debug chords.
        var vanilla = Set.of(KEY_W, KEY_A, KEY_S, KEY_D, KEY_SPACE, KEY_LSHIFT, KEY_LCONTROL, KEY_E, KEY_F, KEY_Q, KEY_T, KEY_SLASH, KEY_O, KEY_P, KEY_F2, KEY_F5, KEY_F11, KEY_L, KEY_G, KEY_F1, KEY_F4,
                KEY_1, KEY_2, KEY_3, KEY_4, KEY_5, KEY_6, KEY_7, KEY_8, KEY_9, KEY_C, KEY_X, KEY_F3, KEY_B, KEY_H, KEY_I, KEY_N, KEY_F6, KEY_V);
        var availableModDefaults = Set.of(KEY_I, KEY_K, KEY_R, KEY_U, KEY_H, KEY_V, KEY_LALT, KEY_F1, KEY_Z, KEY_M, KEY_MINUS, KEY_EQUALS, KEY_C, KEY_F6);
        int unbound = UNKNOWN.getValue();
        var bound = DexControls.ESSENTIAL_DEFAULTS.stream().filter(key -> key != unbound).toList();
        check(bound.size() == 4 && Set.copyOf(bound).size() == 4, "Only four bindings have distinct assigned keys");
        check(bound.stream().noneMatch(key -> vanilla.contains(key) || availableModDefaults.contains(key)),
                "Assigned defaults avoid vanilla and inspected mod bindings");
        check(DexControls.ESSENTIAL_DEFAULTS.subList(3, 5).equals(List.of(unbound, unbound)), "Wheel zoom needs no default keys");
        check(List.of(CameraAction.DELETE, CameraAction.SHOW_IN_BOOK, CameraAction.COPY_IMAGE, CameraAction.SAVE_PNG)
                .stream().allMatch(CameraAction::buttonOnly), "Playback file actions are button-only");

        var id = UUID.randomUUID();
        var layout = PhotoPaper.fit(704, 396);
        var info = new PhotoMetadata(List.of(id), id, 1, 1, false, 1, PhotoAspect.WIDE);
        check(PhotoPaper.picture(layout.width(), layout.height(), info).equals(layout.scene()),
                "Prior adaptive paper can be reconstructed");
        var old = PhotoPaper.picture(272, 340, info);
        check(old != null && old.y() > old.x() && old.fits(272, 340), "Legacy fixed paper removes the gray margins");
        check(PhotoPaper.picture(173, 400, info) == null, "Unrecognized paper remains uncropped");
        var crop = PhotoPaper.cover(layout.scene(), 1.5);
        check(crop.height() <= layout.scene().height() && Math.abs(crop.width() / (double) crop.height() - 1.5) < .02,
                "Uniform cover crop follows the saved scene");

        Path dir = Files.createTempDirectory("playerdex-settings-migration-");
        Path path = dir.resolve("dex.json");
        try {
            Files.writeString(path, """
                    {"formatVersion":6,"entries":{},"camera":{"preferences":{"choices":{"ASPECT":"portrait",
                    "QUALITY":"ultra","DIMMING":"35","MARKERS":"dot","COMPACT_SIZE":"large","DISPLAY_QUALITY":"performance","TIP_SEEN":"on","TIPS":"off"}}}}
                    """);
            var prefs = DexStore.load(path).cameraSettings().preferences();
            check(prefs.get(com.playerdex.data.CameraPreferences.Option.SHORTCUT).equals("auto"),
                    "Older configs get the Auto camera shortcut");
            for (var value : java.util.Map.of("ASPECT","portrait","QUALITY","ultra","DIMMING","35","MARKERS","dot",
                    "COMPACT_SIZE","large","DISPLAY_QUALITY","performance").entrySet()) {
                check(prefs.get(com.playerdex.data.CameraPreferences.Option.valueOf(value.getKey())).equals(value.getValue()),
                        "Moved camera preferences retain saved values");
            }
        } finally { Files.deleteIfExists(path); Files.deleteIfExists(dir); }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}

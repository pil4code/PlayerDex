package com.playerdex.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.playerdex.UiText;
import com.playerdex.collection.IdentityRarity;
import com.playerdex.collection.ProfileStats;
import com.playerdex.collection.Rarity;
import com.playerdex.data.AchievementLog;
import com.playerdex.data.DexEntry;
import com.playerdex.data.DexStore;
import com.playerdex.data.PhotoStore;
import com.playerdex.data.ProfileCard;
import com.playerdex.data.RarityList;
import com.playerdex.screen.BookLayout.Rect;
import com.playerdex.tracking.EncounterTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

final class ProfileScreen extends Screen {
    private final DexBookScreen book;
    private final DexStore dex;
    private final EncounterTracker tracker;
    private final PhotoStore photos;
    private final AchievementLog log;
    private final PhotoTextures textures;
    private final SkinTextures skins;
    private final BookPortrait portrait = new BookPortrait();
    private final List<Paint> labels = new ArrayList<>();
    private final List<Rect> tiles = new ArrayList<>();
    private final List<Bar> bars = new ArrayList<>();
    private final List<Head> heads = new ArrayList<>();
    private final List<Pill> identityTags = new ArrayList<>();
    private BookLayout layout;
    private ProfileStats stats;
    private Rect model, polaroid;
    private IdentityRarity.Result identity;
    private ProfileCard preview;
    private String username;
    private int scroll, lastRow;

    ProfileScreen(DexBookScreen book, DexStore dex, EncounterTracker tracker, PhotoStore photos, AchievementLog log) {
        super(Component.translatable("playerdex.profile.title"));
        this.book = book;
        this.dex = dex;
        this.tracker = tracker;
        this.photos = photos;
        this.log = log;
        textures = new PhotoTextures(photos);
        skins = new SkinTextures(dex, tracker.skinDisk());
    }

    @Override protected void init() {
        layout = BookLayout.fit(width, height);
        var cover = layout.cover();
        BookTheme.tabs(this::addRenderableWidget, cover.x(), cover.y(), cover.width(), BookTheme.Tab.PROFILE, dex.editorMode(), book::openTab);
        labels.clear();
        tiles.clear();
        bars.clear();
        heads.clear();
        identityTags.clear();
        stats = ProfileStats.available(dex, photos, log);
        var player = minecraft.player;
        UUID id = player == null ? DexStore.ME : player.getUUID();
        username = player == null ? UiText.get("playerdex.profile.title") : player.getName().getString();
        identity = IdentityRarity.of(new DexEntry(id, username, 1, 1, 1, "unknown", List.of()), RarityList.DEFAULTS);
        buildCard(layout.body(false));
        buildStats(layout.body(true));
    }

    ProfileCard card() { return preview == null ? dex.profile() : preview; }
    void tourCustomization(ProfileCard card) { preview = card; }
    void refreshTourCard() { rebuildWidgets(); }

    private void buildCard(Rect area) {
        int imageHeight = Math.clamp(area.height() - 86, 0, 102);
        model = new Rect(area.x(), area.y() + 14, (area.width() - 6) / 2, imageHeight);
        polaroid = new Rect(model.right() + 6, model.y(), area.right() - model.right() - 6, imageHeight);
        int y = model.bottom() + 2;
        if (imageHeight >= 20) {
            paint(Component.literal(identity.tier().nameText()), insetStart(area.line(y, 12), 13), identity.tier().color(), null);
            y += 13;
            if (!identity.tags().isEmpty() && y + 11 <= area.bottom() - 34) {
                var tags = area.line(y, 11);
                int at = tags.x();
                for (var tag : identity.tags()) {
                    var label = Component.literal(tag.label());
                    var mark = TagChip.icon(tag.icon());
                    int w = Math.min(TagChip.width(font, label, mark), tags.right() - at);
                    if (w < 14) break;
                    identityTags.add(new Pill(new Rect(at, y, w, 11), label, TagChip.color(tag.color()), mark));
                    at += w + 3;
                }
                y += 12;
            }
        } else {
            y = area.y() + 15;
        }
        if (y + 14 <= area.bottom() - 34 && area.width() >= 30) {
            var motto = addRenderableWidget(new BookTheme.Field(font, area.x(), y, area.width(), 15,
                    Component.translatable("playerdex.profile.motto"), true));
            motto.setMaxLength(40);
            motto.setValue(card().motto());
            motto.setResponder(value -> { if (preview == null) dex.updateProfile(card -> card.withMotto(value)); });
        }
        if (area.height() >= 49) {
            var choices = area.line(area.bottom() - 32, 15);
            preset("playerdex.profile.frame", card().frame(),
                    choices.column(0, 2, 3), () -> { dex.updateProfile(ProfileCard::nextFrame); rebuildWidgets(); });
            preset("playerdex.profile.background", card().background(),
                    choices.column(1, 2, 3), () -> { dex.updateProfile(ProfileCard::nextBackground); rebuildWidgets(); });
        }
        if (area.height() >= 22) {
            var last = area.line(area.bottom() - 15, 15);
            button(Component.translatable("playerdex.profile.change_photo"), last.column(0, 2, 3), () -> minecraft.setScreenAndShow(photoPicker()));
            button(Component.translatable("playerdex.card.profile_button"), last.column(1, 2, 3), () -> minecraft.setScreenAndShow(shareCard()))
                    .setTooltip(Tooltip.create(Component.translatable("playerdex.card.button_tip")));
        }
    }

    /** Drops the prefix on small pages. The tooltip still names the setting. */
    private void preset(String key, String value, Rect area, Runnable change) {
        var name = Component.translatable("playerdex.profile.preset." + value);
        var full = Component.translatable(key, name);
        button(font.width(full) + 5 <= area.width() ? full : name, area, change).setTooltip(Tooltip.create(full));
    }

    Screen shareCard() {
        var totals = com.playerdex.collection.DexStats.from(dex);
        int earned = (int) com.playerdex.collection.Achievement.DEFINITIONS.stream().filter(item -> log.unlockedAt(item.id()) != null).count();
        var tags = identity.tags().stream().map(tag -> new com.playerdex.data.ShareCard.Chip(tag.label(), TagChip.color(tag.color()))).toList();
        var content = new com.playerdex.data.ShareCard.Content(username, card().motto(), identity.tier().nameText(), identity.tier().color(), tags, List.of(
                DexBookScreen.stat("recorded", UiText.number(totals.entries())), DexBookScreen.stat("encounters", UiText.number(totals.sightings())),
                DexBookScreen.stat("photos", UiText.number(totals.photos())), DexBookScreen.stat("achievements",
                        UiText.number(earned) + " / " + UiText.number(com.playerdex.collection.Achievement.DEFINITIONS.size()))),
                frameColor(card().frame()), backgroundColor(card().background()));
        var shot = featured();
        return new ShareCardScreen(this, content, ProfileBookmark.localSkin(minecraft), shot == null ? null : photos.path(shot.owner(), shot.filename()));
    }

    Screen photoPicker() { return new ProfilePhotoScreen(this, dex, photos, ownPhotos()); }

    List<PhotoStore.SavedPhoto> ownPhotos() {
        return stats == null ? List.of() : ProfilePhotoScreen.personal(stats.photos(),
                minecraft.player == null ? DexStore.ME : minecraft.player.getUUID());
    }

    private PhotoStore.SavedPhoto featured() {
        String key = card().featuredPhoto();
        if (key == null) return ownPhotos().stream().findFirst().orElse(null);
        if (stats == null) return null;
        for (var photo : stats.photos()) if (key.equals(photo.key())) return photo;
        return null;
    }

    private void buildStats(Rect area) {
        var rows = new ArrayList<Consumer<Rect>>();
        if (stats == null) {
            rows.add(r -> paint(Component.translatable("playerdex.profile.calculating"), r, BookTheme.MUTED, null));
        } else {
            var info = stats.totals();
            rows.add(r -> {
                tile(r.column(0, 2, 3), "playerdex.profile.players", UiText.number(info.entries()), null);
                tile(r.column(1, 2, 3), "playerdex.profile.photos", UiText.number(info.photos()), null);
            });
            rows.add(r -> {
                tile(r.column(0, 2, 3), "playerdex.profile.sightings", UiText.number(info.sightings()), null);
                var tracking = r.column(1, 2, 3);
                long days = info.startedAt() < 0 ? 0 : Math.max(0, Duration.ofMillis(System.currentTimeMillis() - info.startedAt()).toDays());
                var since = info.startedAt() < 0 ? Component.translatable("playerdex.profile.no_data")
                        : Component.translatable(days == 0 ? "playerdex.profile.tracking_today"
                                : days == 1 ? "playerdex.profile.tracking_day" : "playerdex.profile.tracking_days", UiText.number(days));
                var exact = info.startedAt() < 0 ? null : TimeText.exact(info.startedAt());
                boolean compact = info.startedAt() >= 0 && font.width(since) > tracking.width() - 4;
                var shown = compact ? Component.translatable(days == 0 ? "playerdex.profile.tracking_today_short"
                        : "playerdex.profile.tracking_compact", UiText.number(days)) : since;
                var tip = compact ? since.copy().append("\n").append(exact) : exact;
                tiles.add(tracking);
                paint(shown, tracking, BookTheme.INK, tip);
            });
            rows.add(r -> paint(Component.translatable("playerdex.profile.distribution"), r, BookTheme.INK, null));
            for (var tier : Rarity.values()) {
                int count = info.byRarity().getOrDefault(tier, 0);
                double fraction = count / (double) Math.max(1, info.entries());
                rows.add(r -> bars.add(new Bar(r, tier, fraction, Component.translatable("playerdex.profile.distribution_entry",
                        UiText.number(count), share(fraction)), null)));
            }
            if (info.entries() == 0) {
                rows.add(r -> paint(Component.translatable("playerdex.profile.empty_players"), r, BookTheme.MUTED, null));
            } else {
                rows.add(r -> {
                    paint(Component.translatable("playerdex.profile.most_seen"), r.column(0, 2, 3), BookTheme.INK, null);
                    paint(Component.translatable("playerdex.profile.newest"), r.column(1, 2, 3), BookTheme.INK, null);
                });
                for (int i = 0; i < 5; i++) {
                    int index = i;
                    rows.add(r -> {
                        rowPlayer(stats.mostSeen(), index, r.column(0, 2, 3));
                        rowPlayer(stats.newest(), index, r.column(1, 2, 3));
                    });
                }
            }
            rows.add(r -> paint(Component.translatable("playerdex.profile.closest"), r, BookTheme.INK, null));
            for (var item : stats.closest()) {
                rows.add(r -> {
                    button(Component.empty(), r, () -> book.openTab(BookTheme.Tab.AWARDS))
                            .setTooltip(Tooltip.create(Component.translatable(item.achievement().descriptionKey())));
                    bars.add(new Bar(r.inset(1), null, item.fraction(), Component.translatable("playerdex.profile.progress",
                            item.achievement().name(), UiText.number(item.count()), UiText.number(item.achievement().goal())), null));
                });
            }
            rows.add(r -> paint(Component.translatable("playerdex.profile.photos_week", UiText.number(stats.photosThisWeek())), r, BookTheme.INK, null));
            rows.add(r -> paint(Component.translatable("playerdex.profile.most_photographed",
                    stats.mostPhotographed() == null ? UiText.get("playerdex.profile.no_data") : stats.mostPhotographed().username()), r, BookTheme.INK, null));
        }
        var slots = statsRows(area);
        lastRow = Math.max(0, rows.size() - slots.size());
        scroll = Math.clamp(scroll, 0, lastRow);
        for (int i = 0; i < slots.size() && scroll + i < rows.size(); i++) rows.get(scroll + i).accept(slots.get(i));
        var foot = area.line(area.bottom() - 14, 14);
        if (scroll > 0) addRenderableWidget(BookTheme.iconButton(UiIcon.UP, () -> move(-3), foot.column(0, 3, 4)));
        if (scroll < lastRow) addRenderableWidget(BookTheme.iconButton(UiIcon.DOWN, () -> move(3), foot.column(2, 3, 4)));
    }

    static Component share(double fraction) {
        var format = java.text.NumberFormat.getPercentInstance(UiText.locale());
        String percent = format.format(fraction);
        if (fraction > 0 && percent.equals(format.format(0))) {
            return Component.translatable("playerdex.profile.under_percent", format.format(.01));
        }
        return Component.literal(percent);
    }

    static List<Rect> statsRows(Rect area) {
        var result = new ArrayList<Rect>();
        for (int y = area.y(); y + 14 <= area.bottom() - 14; y += 16) result.add(area.line(y, 14));
        return result;
    }

    private void tile(Rect r, String label, String value, Component exact) {
        tiles.add(r);
        paint(Component.translatable(label, value), new Rect(r.x() + 2, r.y(), r.width() - 4, r.height()), BookTheme.INK, exact);
    }

    private void rowPlayer(List<DexEntry> rows, int index, Rect area) {
        if (index >= rows.size() || area.width() < 12) return;
        var entry = rows.get(index);
        var button = button(Component.empty(), area, () -> book.focusEntry(entry.uuid()));
        button.setTooltip(Tooltip.create(Component.literal(entry.username())));
        heads.add(new Head(area, entry));
    }

    private void paint(Component label, Rect area, int color, Component tip) { labels.add(new Paint(label, area, color, tip)); }
    private Button button(Component label, Rect area, Runnable click) {
        var button = addRenderableWidget(BookTheme.button(label, ignored -> click.run(), area.x(), area.y(), area.width(), area.height()));
        button.visible = area.height() >= 12 && area.width() >= 8;
        return button;
    }
    private void move(int diff) {
        int wanted = Math.clamp(scroll + diff, 0, lastRow);
        if (wanted != scroll) { scroll = wanted; rebuildWidgets(); }
    }

    @Override public void tick() {
        var next = ProfileStats.available(dex, photos, log);
        if (next != stats && !(getFocused() instanceof EditBox)) {
            stats = next;
            // New players can move the rows, so find the same label again instead of the same position.
            var focused = getFocused() instanceof Button button ? button.getMessage() : null;
            rebuildWidgets();
            if (focused != null) for (var child : children()) if (child instanceof Button button && focused.equals(button.getMessage())) {
                setFocused(button);
                break;
            }
        }
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        BookTheme.book(g, layout);
        var left = layout.left();
        var right = layout.right();
        TextFit.draw(g, font, Component.translatable("playerdex.profile.your_card"), left.line(left.y(), 12), false, BookTheme.INK, x, y);
        TextFit.draw(g, font, Component.translatable("playerdex.profile.summary"), right.line(right.y(), 12), false, BookTheme.INK, x, y);
        var cardArea = layout.body(false);
        TextFit.draw(g, font, username, cardArea.line(cardArea.y(), 13), false, BookTheme.INK, x, y);
        if (model.height() >= 20 && model.width() >= 15) {
            g.fill(model.x(), model.y(), model.right(), model.bottom(), frameColor(card().frame()));
            var inside = model.inset(3);
            g.fill(inside.x(), inside.y(), inside.right(), inside.bottom(), backgroundColor(card().background()));
            portrait.draw(g, ProfileBookmark.localSkin(minecraft), inside.x(), inside.y(), inside.width(), inside.height(),
                    x, y, dex.collectionSettings().uiEffects());
            var seal = left.line(model.bottom() + 2, 12);
            BookTheme.sprite(g, BookTheme.gem(identity.tier()), seal.x(), seal.y(), 10, 10);
        }
        if (polaroid.height() >= 20 && polaroid.width() >= 15) drawFeatured(g, x, y);
        super.extractRenderState(g, x, y, delta);
        for (var pill : identityTags) {
            TagChip.draw(g, font, pill.area(), pill.label(), pill.mark(), pill.color(), BookTheme.INK, x, y);
        }
        for (var tile : tiles) PlayerDexArt.panel(g, BookTheme.CARD, tile.x(), tile.y(), tile.width(), tile.height());
        for (var line : labels) {
            TextFit.draw(g, font, line.caption(), line.area().inset(2), false, line.color(), x, y);
            if (line.tip() != null && line.area().contains(x, y)) g.setTooltipForNextFrame(line.tip(), x, y);
        }
        for (var bar : bars) {
            var area = bar.area();
            if (area.height() < 11 || area.width() < 10) continue;
            var fill = bar.tier() == null ? area.inset(2) : insetStart(area.inset(1), 13);
            g.fill(fill.x(), fill.y(), fill.right(), fill.bottom(), 0xFFDCC3A2);
            int length = (int) Math.round(fill.width() * Math.clamp(bar.fraction(), 0, 1));
            if (length > 0) g.fill(fill.x(), fill.y(), fill.x() + length, fill.bottom(),
                    bar.tier() == null ? 0xFFBBCC9D : (bar.tier().color() & 0x00FFFFFF) | 0x70000000);
            if (bar.tier() != null) BookTheme.sprite(g, BookTheme.gem(bar.tier()), area.x(), area.y() + 2, 10, 10);
            TextFit.draw(g, font, bar.caption(), fill.inset(2), false, BookTheme.INK, x, y);
        }
        for (var head : heads) {
            var id = head.entry().uuid();
            var skin = tracker.liveSkin(minecraft, id);
            if (skin == null) skin = skins.get(minecraft, head.entry());
            var area = head.area();
            if (area.width() >= 21) {
                PlayerFaceExtractor.extractRenderState(g, skin == null ? DefaultPlayerSkin.get(id) : skin,
                        area.x() + 2, area.y() + 3, 10);
                TextFit.draw(g, font, head.entry().username(), insetStart(area, 15), false, BookTheme.INK, x, y);
            }
        }
    }

    private void drawFeatured(GuiGraphicsExtractor g, int x, int y) {
        var area = polaroid.inset(4);
        int paperH = Math.min(area.height(), area.width() * 5 / 4);
        int paperW = Math.min(area.width(), paperH * 4 / 5);
        int paperX = area.midX() - paperW / 2, paperY = area.y() + (area.height() - paperH) / 2;
        var shot = featured();
        g.enableScissor(polaroid.x(), polaroid.y(), polaroid.right(), polaroid.bottom());
        g.pose().pushMatrix().rotateAbout(-0.06f, area.midX(), paperY + paperH / 2f);
        BookTheme.sprite(g, PlayerDexArt.texture("polaroid"), paperX, paperY, paperW, paperH);
        if (shot != null) textures.draw(g, shot.owner(), shot.filename(), paperX + 3, paperY + 3, paperW - 6, paperH - 8, true);
        BookTheme.sprite(g, BookTheme.TAPE, area.midX() - 8, paperY - 2, 16, 6);
        if (shot == null && paperH > 40) TextFit.draw(g, font, Component.translatable("playerdex.ui.no_photo_yet"),
                new Rect(paperX + 2, paperY + paperH - 11, paperW - 4, 10), true, BookTheme.MUTED, x, y);
        g.pose().popMatrix();
        g.disableScissor();
    }

    static Rect insetStart(Rect area, int n) { return new Rect(area.x() + Math.min(area.width(), n), area.y(), area.width() - n, area.height()); }
    static int frameColor(String value) {
        return switch (value) { case "brass" -> 0xFFB58D53; case "canvas" -> 0xFFBEA88F; case "walnut" -> 0xFF654238;
            case "slate" -> 0xFF677079; default -> 0xFF895F49; };
    }
    static int backgroundColor(String value) {
        return switch (value) { case "sage" -> 0xFFD2D8B4; case "rose" -> 0xFFE6C1AC; case "sky" -> 0xFFC0D6DC;
            case "ink" -> 0xFF8D9AAE; default -> 0xFFE8CDA5; };
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical != 0 && layout.right().contains(x, y)) { move(vertical < 0 ? 2 : -2); return true; }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if (com.playerdex.PlayerDexClient.closeBook(this, event)) return true;
        if (event.key() == InputConstants.KEY_PAGEUP || event.key() == InputConstants.KEY_PAGEDOWN) {
            move(event.key() == InputConstants.KEY_PAGEUP ? -3 : 3);
            return true;
        }
        return super.keyPressed(event);
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.setScreenAndShow(book); }
    @Override public void removed() { textures.close(); skins.close(); }

    private record Pill(Rect area, Component label, int color, UiIcon mark) {}
    private record Paint(Component caption, Rect area, int color, Component tip) {}
    private record Bar(Rect area, Rarity tier, double fraction, Component caption, Component tip) {}
    private record Head(Rect area, DexEntry entry) {}
}

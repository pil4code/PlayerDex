package com.playerdex.screen;

import com.playerdex.UiText;
import com.playerdex.collection.Achievement;
import com.playerdex.collection.DexStats;
import com.playerdex.collection.Rarity;
import com.playerdex.data.AchievementLog;
import com.playerdex.data.DexStore;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

final class DexOverviewScreen extends Screen {
    private static final int AWARD_HEIGHT = 35;
    private final DexBookScreen book;
    private final DexStore store;
    private final AchievementLog log;
    private final boolean awards;
    private BookLayout layout;
    private DexStats stats;
    private int page;
    private int rows;

    DexOverviewScreen(DexBookScreen book, DexStore store, AchievementLog log, boolean showAchievements) {
        super(Component.translatable(showAchievements ? "playerdex.ui.awards" : "screen.playerdex.stats"));
        this.book = book;
        this.store = store;
        this.log = log;
        awards = showAchievements;
    }

    @Override protected void init() {
        layout = BookLayout.fit(width, height);
        var cover = layout.cover();
        BookTheme.tabs(this::addRenderableWidget, cover.x(), cover.y(), cover.width(),
                awards ? BookTheme.Tab.AWARDS : BookTheme.Tab.STATS, book::openTab);
        stats = DexStats.from(store);
        rows = Math.max(1, (layout.body(true).height() - 17) / AWARD_HEIGHT);
        page = Math.min(page, pageCount() - 1);
        if (awards && pageCount() > 1) {
            var area = layout.right();
            int w = Math.min(18, area.width() / 4);
            addRenderableWidget(BookTheme.button(Component.literal("‹"), button -> turn(-1),
                    area.x(), area.bottom() - 14, w, 14)).active = page > 0;
            addRenderableWidget(BookTheme.button(Component.literal("›"), button -> turn(1),
                    area.right() - w, area.bottom() - 14, w, 14)).active = page + 1 < pageCount();
        }
    }

    private int pageCount() { return Math.max(1, Math.ceilDiv(Achievement.DEFINITIONS.size(), rows * 2)); }
    private void turn(int offset) { page += offset; rebuildWidgets(); }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        BookTheme.book(g, layout);
        TextFit.draw(g, font, title, layout.left().line(layout.left().y(), 12), false, BookTheme.INK, x, y);
        if (awards) {
            drawAwards(g, x, y, false);
            drawAwards(g, x, y, true);
            var area = layout.right();
            int inset = Math.min(20, area.width() / 4);
            TextFit.draw(g, font, Component.translatable("playerdex.ui.page_count", UiText.number(page + 1), UiText.number(pageCount())),
                    new BookLayout.Rect(area.x() + inset, area.bottom() - 14, area.width() - inset * 2, 14),
                    true, BookTheme.MUTED, x, y);
        } else {
            TextFit.draw(g, font, Component.translatable("playerdex.ui.entries_by_rarity"),
                    layout.right().line(layout.right().y(), 12), false, BookTheme.INK, x, y);
            drawStats(g, x, y);
        }
        super.extractRenderState(g, x, y, delta);
    }

    private void drawStats(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        String[] summary = {
                UiText.get("playerdex.ui.players") + UiText.number(stats.entries()),
                UiText.get("playerdex.ui.sightings") + UiText.number(stats.sightings()),
                UiText.get("playerdex.ui.photos_saved") + UiText.number(stats.photos()),
                UiText.get("playerdex.ui.favorites") + UiText.number(stats.favorites()),
                UiText.get("playerdex.ui.tracking_since") + (stats.startedAt() < 0 ? "—" : date(stats.startedAt())),
                UiText.get("playerdex.ui.most_seen") + (stats.mostSeen() == null ? "—" : stats.mostSeen().username()),
                UiText.get("playerdex.ui.newest") + (stats.newest() == null ? "—" : stats.newest().username())
        };
        var left = layout.body(false);
        for (int i = 0; i < summary.length; i++) {
            TextFit.draw(g, font, summary[i], left.line(left.y() + i * 12, 11), false, BookTheme.MUTED, mouseX, mouseY);
        }
        var right = layout.body(true);
        int y = right.y();
        for (Rarity tier : Rarity.values()) {
            TextFit.draw(g, font, Component.translatable("playerdex.stats.tier_count", tier.label(),
                    UiText.number(stats.byRarity().getOrDefault(tier, 0))), right.line(y, 11),
                    false, store.rarityColor(tier), mouseX, mouseY);
            y += 12;
        }
    }

    private void drawAwards(GuiGraphicsExtractor g, int mouseX, int mouseY, boolean right) {
        var area = layout.body(right);
        int start = (page * 2 + (right ? 1 : 0)) * rows;
        for (int i = start; i < Math.min(start + rows, Achievement.DEFINITIONS.size()); i++) {
            int y = area.y() + (i - start) * AWARD_HEIGHT;
            if (y + 31 > area.bottom() - 15) break;
            var award = Achievement.DEFINITIONS.get(i);
            Long unlocked = log.unlockedAt(award.id());
            var state = unlocked == null ? Component.translatable("playerdex.awards.progress",
                    UiText.number(award.progress(stats)), UiText.number(award.goal()))
                    : Component.translatable("playerdex.awards.unlocked", date(unlocked));
            TextFit.draw(g, font, award.name(), area.line(y, 10), false, BookTheme.INK, mouseX, mouseY);
            TextFit.draw(g, font, award.description(), area.line(y + 10, 10), false, BookTheme.MUTED, mouseX, mouseY);
            TextFit.draw(g, font, state, area.line(y + 20, 10), false,
                    unlocked == null ? BookTheme.MUTED : 0xFF376F36, mouseX, mouseY);
            g.fill(area.x(), y + 32, area.right(), y + 33, 0xFFC59965);
        }
    }

    private static String date(long time) {
        return DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.SHORT).withLocale(UiText.locale())
                .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(time));
    }

    @Override public void onClose() { minecraft.setScreenAndShow(book); }
    @Override public boolean isPauseScreen() { return false; }
}

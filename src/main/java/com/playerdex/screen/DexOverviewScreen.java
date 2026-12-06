package com.playerdex.screen;

import com.playerdex.UiText;
import com.playerdex.collection.DexStats;
import com.playerdex.collection.Rarity;
import com.playerdex.data.DexStore;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

final class DexOverviewScreen extends Screen {
    private final DexBookScreen book;
    private final DexStore store;
    private BookLayout layout;
    private DexStats stats;

    DexOverviewScreen(DexBookScreen book, DexStore store) {
        super(Component.translatable("screen.playerdex.stats"));
        this.book = book;
        this.store = store;
    }

    @Override protected void init() {
        layout = BookLayout.fit(width, height);
        var cover = layout.cover();
        BookTheme.tabs(this::addRenderableWidget, cover.x(), cover.y(), cover.width(), BookTheme.Tab.STATS, store.editorMode(), book::openTab);
        stats = DexStats.from(store);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        BookTheme.book(g, layout);
        TextFit.draw(g, font, title, layout.left().line(layout.left().y(), 12), false, BookTheme.INK, x, y);
        TextFit.draw(g, font, Component.translatable("playerdex.ui.entries_by_rarity"),
                layout.right().line(layout.right().y(), 12), false, BookTheme.INK, x, y);
        drawStats(g, x, y);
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

    private static String date(long time) {
        return DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.SHORT).withLocale(UiText.locale())
                .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(time));
    }

    @Override public void onClose() { minecraft.setScreenAndShow(book); }
    @Override public boolean isPauseScreen() { return false; }
}

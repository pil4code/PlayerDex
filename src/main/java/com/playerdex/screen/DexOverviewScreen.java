package com.playerdex.screen;

import com.playerdex.collection.Achievement;
import com.playerdex.collection.DexStats;
import com.playerdex.collection.Rarity;
import com.playerdex.data.AchievementLog;
import com.playerdex.data.DexStore;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

final class DexOverviewScreen extends Screen {
    private static final int INK = 0xFF382417;
    private static final int MUTED = 0xFF6D5035;
    private static final int RULE = 0xFFC59965;
    private static final int ROW_HEIGHT = 32;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.SHORT);
    private final DexBookScreen book;
    private final DexStore store;
    private final AchievementLog log;
    private final BookEffects effects;
    private boolean opened;
    private boolean showAchievements;
    private DexStats stats;
    private int page;
    private int rows;
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;
    private Button previous;
    private Button next;

    DexOverviewScreen(DexBookScreen book, DexStore store, AchievementLog log, boolean showAchievements) {
        super(Component.translatable("playerdex.ui.playerdex_collection"));
        this.book = book;
        this.store = store;
        this.log = log;
        effects = new BookEffects(store);
        this.showAchievements = showAchievements;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(width - 36, 442);
        panelHeight = Math.min(height - 38, 268);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        int footer = top + panelHeight - 24;
        rows = Math.max(1, (panelHeight - 58) / ROW_HEIGHT);
        page = Math.min(page, pageCount() - 1);
        stats = DexStats.from(store);

        BookTheme.tabs(this::addRenderableWidget, left, top, panelWidth,
                showAchievements ? BookTheme.Tab.AWARDS : BookTheme.Tab.STATS, book::openTab);
        addRenderableWidget(BookTheme.button(Component.translatable("gui.back"), button -> onClose(),
                left + 12, footer - 1, 44, 14));
        previous = addRenderableWidget(BookTheme.button(Component.literal("‹"), button -> turn(-1),
                width / 2 - 41, footer - 1, 20, 14));
        previous.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.previous_achievements")));
        next = addRenderableWidget(BookTheme.button(Component.literal("›"), button -> turn(1),
                width / 2 + 21, footer - 1, 20, 14));
        next.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.next_achievements")));
        updateButtons();
        if (!opened) {
            opened = true;
            effects.turn(minecraft, 1);
        }
    }

    private void turn(int offset) {
        page += offset;
        updateButtons();
        effects.turn(minecraft, offset);
    }

    private void updateButtons() {
        previous.visible = showAchievements;
        next.visible = showAchievements;
        previous.active = showAchievements && page > 0;
        next.active = showAchievements && page + 1 < pageCount();
    }

    private int pageCount() {
        return (Achievement.DEFINITIONS.size() + rows - 1) / rows;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int right = left + panelWidth;
        int bottom = top + panelHeight;
        BookTheme.book(graphics, left, top, panelWidth, panelHeight);

        if (showAchievements) {
            drawAchievements(graphics);
            String pageLabel = (page + 1) + " / " + pageCount();
            text(graphics, pageLabel, width / 2 - font.width(pageLabel) / 2, bottom - 20, MUTED);
        } else {
            drawStats(graphics);
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        effects.draw(graphics, left + 6, top + 29, right - 6, bottom - 25);
    }

    private void drawStats(GuiGraphicsExtractor graphics) {
        int x = left + 14;
        int column = panelWidth / 2 - 18;
        int y = top + 35;
        text(graphics, com.playerdex.UiText.get("playerdex.ui.your_collection"), x, y, INK);
        String[] summary = {
                com.playerdex.UiText.get("playerdex.ui.players") + com.playerdex.UiText.number(stats.entries()),
                com.playerdex.UiText.get("playerdex.ui.sightings") + com.playerdex.UiText.number(stats.sightings()),
                com.playerdex.UiText.get("playerdex.ui.photos_saved") + com.playerdex.UiText.number(stats.photos()),
                com.playerdex.UiText.get("playerdex.ui.favorites") + com.playerdex.UiText.number(stats.favorites()),
                com.playerdex.UiText.get("playerdex.ui.tracking_since") + (stats.startedAt() < 0 ? "—" : date(stats.startedAt())),
                com.playerdex.UiText.get("playerdex.ui.most_seen") + (stats.mostSeen() == null ? "—" : stats.mostSeen().username()),
                com.playerdex.UiText.get("playerdex.ui.newest") + (stats.newest() == null ? "—" : stats.newest().username())
        };
        for (int row = 0; row < summary.length; row++) {
            text(graphics, font.plainSubstrByWidth(summary[row], column), x, y + 14 + row * 12, MUTED);
        }
        int rightX = left + panelWidth / 2 + 7;
        text(graphics, com.playerdex.UiText.get("playerdex.ui.entries_by_rarity"), rightX, y, INK);
        int rowY = y + 14;
        for (Rarity rarity : Rarity.values()) {
            text(graphics, rarity.label() + ": " + stats.byRarity().getOrDefault(rarity, 0), rightX, rowY, store.rarityColor(rarity));
            rowY += 12;
        }

    }

    private void drawAchievements(GuiGraphicsExtractor graphics) {
        int end = Math.min((page + 1) * rows, Achievement.DEFINITIONS.size());
        for (int i = page * rows; i < end; i++) {
            Achievement achievement = Achievement.DEFINITIONS.get(i);
            Long unlockedAt = log.unlockedAt(achievement.id());
            int x = left + 14;
            int y = top + 33 + (i - page * rows) * ROW_HEIGHT;
            String state = unlockedAt == null
                    ? com.playerdex.UiText.get("playerdex.ui.locked") + achievement.progress(stats) + " / " + achievement.goal()
                    : com.playerdex.UiText.get("playerdex.ui.unlocked") + date(unlockedAt);
            int stateX = left + panelWidth - 14 - font.width(state);
            text(graphics, font.plainSubstrByWidth(achievement.name(), Math.max(0, stateX - x - 6)), x, y, INK);
            text(graphics, state, stateX, y, unlockedAt == null ? MUTED : 0xFF376F36);
            text(graphics, font.plainSubstrByWidth(achievement.description(), panelWidth - 28), x, y + 11, MUTED);
            graphics.fill(x, y + 24, left + panelWidth - 14, y + 25, RULE);
        }
    }

    private static String date(long time) {
        return DATE.withLocale(com.playerdex.UiText.locale()).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(time));
    }

    private void text(GuiGraphicsExtractor graphics, String value, int x, int y, int color) {
        graphics.text(font, value, x, y, color, false);
    }

    @Override
    public void onClose() {
        minecraft.setScreenAndShow(book);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

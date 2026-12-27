package com.playerdex.screen;

import com.playerdex.PlayerDexClient;
import com.playerdex.UiText;
import com.playerdex.collection.Achievement;
import com.playerdex.collection.AchievementQuery;
import com.playerdex.collection.DexStats;
import com.playerdex.collection.FilterSet;
import com.playerdex.data.AchievementLog;
import com.playerdex.data.DexStore;
import com.playerdex.screen.BookLayout.Rect;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

final class AchievementScreen extends Screen {
    static final boolean SHOW_LOCKED_DETAILS = true;
    private final DexBookScreen book;
    private final DexStore dex;
    private final AchievementLog log;
    private final FilterSet filters = new FilterSet();
    private BookLayout layout;
    private BookRibbons ribbons;
    private DexStats stats;
    private List<AchievementQuery.Patch> patches = List.of();
    private List<Rect> left, right;
    private Button clear, previous, next, sort;
    private int spread;
    private int earned;
    private long revision;
    private boolean newest;

    AchievementScreen(DexBookScreen book, DexStore dex, AchievementLog log) {
        super(Component.translatable("playerdex.ui.awards"));
        this.book = book;
        this.dex = dex;
        this.log = log;
    }

    @Override protected void init() {
        layout = BookLayout.fit(width, height);
        var cover = layout.cover();
        BookTheme.tabs(this::addRenderableWidget, cover.x(), cover.y(), cover.width(), BookTheme.Tab.AWARDS, dex.editorMode(), book::openTab);
        var body = layout.body(true);
        var leftBody = layout.body(false);
        left = grid(gridArea(leftBody));
        right = grid(gridArea(body));
        readProgress();
        var split = body.line(body.y(), 15);
        sort = button(sortCaption(), split.column(0, 2, 4), () -> { newest = !newest; reset(); });
        sort.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.change_sort_order")));
        clear = button(Component.empty(), split.column(1, 2, 4), () -> ribbons.clear());
        var foot = body.line(body.bottom() - 14, 14);
        int navWidth = Math.min(20, foot.width() / 4);
        previous = addRenderableWidget(BookTheme.iconButton(UiIcon.LEFT, () -> turn(-1), new Rect(foot.x(), foot.y(), navWidth, foot.height())));
        next = addRenderableWidget(BookTheme.iconButton(UiIcon.RIGHT, () -> turn(1), new Rect(foot.right() - navWidth, foot.y(), navWidth, foot.height())));
        previous.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.previous_page")));
        next.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.next_page")));
        ribbons = new BookRibbons(filters, this::addRenderableWidget, this::reset, dex.collectionSettings().uiEffects(),
                dex.cameraSettings().preferences().enabled(com.playerdex.data.CameraPreferences.Option.HIGH_CONTRAST),
                layout, List.of(new BookRibbons.Spec("earned", UiIcon.CHECK, null), new BookRibbons.Spec("locked", UiIcon.LOCK, null),
                        new BookRibbons.Spec("category", UiIcon.DIAMOND, AchievementScreen::categories),
                        new BookRibbons.Spec("earned_recent", UiIcon.CLOCK, null)));
        apply();
    }

    private void readProgress() {
        revision = dex.collectionRevision();
        stats = DexStats.from(dex);
        earned = countEarned();
    }

    private int countEarned() {
        return (int) Achievement.DEFINITIONS.stream().filter(a -> log.unlockedAt(a.id()) != null).count();
    }

    @Override public void tick() {
        if (revision == dex.collectionRevision() && earned == countEarned()) return;
        readProgress();
        apply();
    }

    private static List<BookRibbons.Choice> categories() {
        return Arrays.stream(Achievement.Category.values()).map(AchievementQuery::categoryKey)
                .map(key -> new BookRibbons.Choice(key, Component.translatable("playerdex.achievements." + key))).toList();
    }

    void showEarnedForTour() { showTourRibbon("earned"); }
    void showTourRibbon(String key) { ribbons.showForTour(key); }

    Rect tourPatch(boolean earned) {
        for (int i = 0; i < patches.size(); i++) {
            if ((patches.get(i).earnedAt() != null) != earned) continue;
            int page = i / perSpread();
            int index = i % perSpread();
            spread = page;
            apply();
            return index < left.size() ? left.get(index) : right.get(index - left.size());
        }
        return null;
    }

    static Rect gridArea(Rect body) { return new Rect(body.x(), body.y() + 19, body.width(), body.height() - 35); }

    static List<Rect> grid(Rect area) {
        if (area.height() < 10 || area.width() < 10) return List.of();
        int columns = Math.clamp(area.width() / 52, 1, 3);
        int rows = Math.clamp(area.height() / 51, 1, 4);
        var result = new ArrayList<Rect>(columns * rows);
        for (int row = 0; row < rows; row++) {
            int start = area.y() + row * area.height() / rows;
            int end = area.y() + (row + 1) * area.height() / rows;
            for (int column = 0; column < columns; column++) {
                var cell = new Rect(area.x(), start, area.width(), end - start).column(column, columns, 4);
                int size = Math.max(1, Math.min(51, Math.min(cell.width(), cell.height()) - 3));
                result.add(new Rect(cell.midX() - size / 2, cell.y() + (cell.height() - size) / 2, size, size));
            }
        }
        return result;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        var tour = PlayerDexClient.tour();
        if (tour != null) { x = tour.pointerX(x); y = tour.pointerY(y); }
        BookTheme.book(g, layout);
        TextFit.draw(g, font, title, layout.left().line(layout.left().y(), 12), false, BookTheme.INK, x, y);
        TextFit.draw(g, font, Component.translatable("playerdex.achievements.earned_count",
                UiText.number(earned), UiText.number(Achievement.DEFINITIONS.size())),
                layout.right().line(layout.right().y(), 12), false, BookTheme.INK, x, y);
        int offset = spread * perSpread();
        renderGrid(g, x, y, left, offset);
        renderGrid(g, x, y, right, offset + left.size());
        var footer = layout.right();
        if (pageCount() > 1) TextFit.draw(g, font, Component.translatable("playerdex.ui.page_count",
                UiText.number(spread + 1), UiText.number(pageCount())),
                new Rect(footer.x() + 22, footer.bottom() - 14, footer.width() - 44, 14), true, BookTheme.MUTED, x, y);
        if (patches.isEmpty()) TextFit.wrapped(g, font, Component.translatable("playerdex.ribbon.no_matches"),
                layout.body(false).after(32), BookTheme.MUTED);
        super.extractRenderState(g, ribbons.modal() ? -1 : x, ribbons.modal() ? -1 : y, delta);
        ribbons.drawPanel(g, x, y, delta);
    }

    private void renderGrid(GuiGraphicsExtractor g, int mouseX, int mouseY, List<Rect> cells, int offset) {
        for (int i = 0; i < cells.size() && offset + i < patches.size(); i++) {
            var area = cells.get(i);
            var item = patches.get(offset + i);
            var achievement = item.achievement();
            boolean locked = item.earnedAt() == null;
            var art = PlayerDexArt.texture("patch_" + achievement.shape().name().toLowerCase(Locale.ROOT) + (locked ? "_slot" : ""));
            BookTheme.sprite(g, art, area.x(), area.y(), area.width(), area.height());
            var icon = area.inset(area.width() / 4);
            boolean hidden = locked && achievement.secret();
            if (locked) {
                // A faded print of the patch, so an empty slot still shows what goes there.
                g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, PlayerDexArt.texture("patch_icon_" + (hidden ? "secret" : achievement.icon())),
                        icon.x(), icon.y(), 0f, 0f, icon.width(), icon.height(), icon.width(), icon.height(), 0x70503420);
                if (!hidden && achievement.goal() > 1 && area.width() >= 20) {
                    var bar = new Rect(area.x() + area.width() / 5, area.bottom() - 2, area.width() * 3 / 5, 3);
                    g.fill(bar.x(), bar.y(), bar.right(), bar.bottom(), 0xFFB99A73);
                    int filled = (int) (bar.width() * achievement.progress(stats) / achievement.goal());
                    g.fill(bar.x(), bar.y(), bar.x() + filled, bar.bottom(), 0xFF5F8148);
                }
            } else {
                BookTheme.sprite(g, PlayerDexArt.texture("patch_icon_" + achievement.icon()), icon.x(), icon.y(), icon.width(), icon.height());
                if (log.isFresh(achievement.id())) {
                    var sparkle = sparkleBounds(area, achievement.shape());
                    BookTheme.sprite(g, PlayerDexArt.texture("sparkle"), sparkle.x(), sparkle.y(), sparkle.width(), sparkle.height());
                }
            }
            if (!ribbons.modal() && area.contains(mouseX, mouseY)) {
                var tour = PlayerDexClient.tour();
                if (!locked && (tour == null || !tour.running())) log.markSeen(achievement.id());
                if (!locked || SHOW_LOCKED_DETAILS) {
                    // Vanilla's single-component tooltip does not wrap embedded line breaks.
                    var lines = font.split(tooltip(item, stats), Math.max(55, Math.min(136, width / 3)));
                    g.setTooltipForNextFrame(font, lines, mouseX, mouseY);
                }
            }
        }
    }

    static Rect sparkleBounds(Rect patch, Achievement.Shape shape) {
        int inset = switch (shape) {
            case DIAMOND -> 27;
            case CIRCLE -> 20;
            case HEXAGON -> 21;
            case SHIELD, SQUARE -> 13;
        };
        int size = Math.min(8, patch.width() / 4);
        int left = Math.clamp(patch.right() - patch.width() * inset / 100 - size / 2, patch.x(), patch.right() - size);
        int top = Math.clamp(patch.y() + patch.height() * inset / 100 - size / 2, patch.y(), patch.bottom() - size);
        return new Rect(left, top, size, size);
    }

    static Component tooltip(AchievementQuery.Patch item, DexStats stats) {
        var achievement = item.achievement();
        if (item.earnedAt() == null && achievement.secret()) return Component.translatable("playerdex.achievements.secret").append("\n")
                .append(Component.translatable("playerdex.achievements.secret.description"));
        if (item.earnedAt() == null) return Component.translatable(achievement.nameKey()).append("\n")
                .append(Component.translatable(achievement.descriptionKey())).append("\n")
                .append(Component.translatable("playerdex.awards.progress",
                        UiText.number(achievement.progress(stats)), UiText.number(achievement.goal())));
        var date = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(UiText.locale())
                .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(item.earnedAt()));
        return Component.translatable(achievement.nameKey()).append("\n").append(Component.translatable(achievement.descriptionKey()))
                .append("\n").append(Component.translatable("playerdex.awards.unlocked", date));
    }

    private Component sortCaption() { return Component.translatable(newest ? "playerdex.achievements.newest_sort" : "playerdex.achievements.default_sort"); }
    private void reset() { spread = 0; apply(); }
    private int perSpread() { return Math.max(1, left.size() + right.size()); }
    private int pageCount() { return Math.max(1, Math.ceilDiv(patches.size(), perSpread())); }
    private void turn(int step) { spread = Math.clamp(spread + step, 0, pageCount() - 1); apply(); }

    private void apply() {
        patches = AchievementQuery.find(filters, log::unlockedAt, newest, System.currentTimeMillis());
        spread = Math.min(spread, pageCount() - 1);
        previous.visible = next.visible = pageCount() > 1;
        previous.active = spread > 0;
        next.active = spread + 1 < pageCount();
        clear.active = clear.visible = filters.count() > 0;
        clear.setMessage(Component.translatable("playerdex.ribbon.count", UiText.number(filters.count())));
        sort.setMessage(sortCaption());
    }

    private Button button(Component name, Rect area, Runnable click) {
        return addRenderableWidget(BookTheme.button(name, ignored -> click.run(), area.x(), area.y(), area.width(), area.height()));
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return ribbons.mouseClicked(event, doubleClick) || super.mouseClicked(event, doubleClick);
    }

    @Override public boolean keyPressed(KeyEvent event) { return ribbons.keyPressed(event) || PlayerDexClient.closeBook(this, event) || super.keyPressed(event); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.setScreenAndShow(book); }
}

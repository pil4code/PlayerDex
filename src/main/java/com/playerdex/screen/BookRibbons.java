package com.playerdex.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.playerdex.collection.FilterSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class BookRibbons {
    private static final long SLIDE_NANOS = 200_000_000L;
    private static final int ROW_HEIGHT = 15;
    private static final int MAX_CHOICES = 6;
    private final FilterSet filters;
    private final Consumer<Button> add;
    private final Runnable changed;
    private final boolean animate;
    private final boolean contrast;
    private final BookLayout layout;
    private final List<RibbonButton> ribbons = new ArrayList<>();
    private final List<PanelButton> buttons = new ArrayList<>();
    private RibbonButton open;
    private BookLayout.Rect panel;
    private long panelOpenedAt;
    private int page;
    private int focus;

    BookRibbons(FilterSet filters, Consumer<Button> add, Runnable changed,
                boolean animate, boolean contrast, BookLayout layout, List<Spec> specs) {
        this.filters = filters;
        this.add = add;
        this.changed = changed;
        this.animate = animate;
        this.contrast = contrast;
        this.layout = layout;
        var rail = rail(layout, specs.size());
        for (Spec spec : specs) {
            var button = new RibbonButton(spec, rail.x(), rail.y() + ribbons.size() * rail.height(), rail.width(), rail.height() - 1);
            ribbons.add(button);
            add.accept(button);
        }
    }

    static BookLayout.Rect rail(BookLayout layout, int count) {
        var cover = layout.cover();
        int step = Math.clamp((cover.height() - 18) / count, 6, 20);
        int start = Math.max(0, cover.x() - 31);
        return new BookLayout.Rect(start, cover.y() + 10, cover.x() + 4 - start, step);
    }

    static BookLayout.Rect panelBounds(BookLayout.Rect page, int anchor, int wantedWidth, int height) {
        int w = Math.min(page.width(), wantedWidth);
        int h = Math.min(page.height(), height);
        return new BookLayout.Rect(page.x(), Math.clamp(anchor, page.y(), page.bottom() - h), w, h);
    }

    enum Click { PASS, CAPTURE, DISMISS }
    static Click route(BookLayout.Rect panel, double x, double y) {
        return panel == null ? Click.PASS : panel.contains(x, y) ? Click.CAPTURE : Click.DISMISS;
    }

    boolean modal() { return panel != null; }

    boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        var at = displayedPanel();
        return switch (route(at, event.x(), event.y())) {
            case PASS -> false;
            case DISMISS -> { closePanel(); yield true; }
            case CAPTURE -> {
                for (var child : List.copyOf(buttons)) {
                    if (child.mouseClicked(event, doubleClick)) break;
                }
                yield true;
            }
        };
    }

    boolean keyPressed(KeyEvent event) {
        if (!modal()) return false;
        if (event.key() == InputConstants.KEY_ESCAPE) { closePanel(); return true; }
        if (event.key() == InputConstants.KEY_TAB || event.key() == InputConstants.KEY_UP || event.key() == InputConstants.KEY_DOWN) {
            int direction = event.key() == InputConstants.KEY_UP || event.hasShiftDown() ? -1 : 1;
            setFocus(Math.floorMod(focus + direction, buttons.size()));
            return true;
        }
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER || event.key() == InputConstants.KEY_SPACE) {
            buttons.get(Math.clamp(focus, 0, buttons.size() - 1)).onPress(event);
        }
        return true;
    }

    private void setFocus(int index) {
        focus = index;
        for (int i = 0; i < buttons.size(); i++) buttons.get(i).setFocused(i == index);
    }

    void showForTour(String key) {
        ribbons.stream().filter(button -> button.spec.key().equals(key)).findFirst().ifPresent(this::activate);
    }

    void refresh() { update(); }

    void clear() {
        filters.clear();
        closePanel();
        update();
    }

    private void update() {
        ribbons.forEach(RibbonButton::update);
        changed.run();
    }

    private void activate(RibbonButton button) {
        var spec = button.spec;
        if (spec.choices() == null) {
            closePanel();
            filters.toggle(spec.key(), FilterSet.TOGGLE);
            update();
        } else {
            closePanel();
            open = button;
            panelOpenedAt = System.nanoTime();
            page = 0;
            open.options = spec.choices().get();
            showPanel();
            button.update();
        }
    }

    private void closePanel() {
        buttons.clear();
        panel = null;
        var previous = open;
        open = null;
        if (previous != null) { previous.options = List.of(); previous.update(); }
    }

    private void showPanel() {
        buttons.clear();
        var usable = layout.left();
        var font = Minecraft.getInstance().font;
        var options = open.options;
        int perPage = Math.clamp((usable.height() - 22) / ROW_HEIGHT, 1, MAX_CHOICES);
        int first = page * perPage;
        int end = Math.min(first + perPage, options.size());
        int wanted = 84;
        for (int i = first; i < end; i++) {
            wanted = Math.max(wanted, font.width(options.get(i).label()) + 31);
        }
        panel = panelBounds(usable, open.getY(), wanted, 9 + (end - first + 1) * ROW_HEIGHT);
        int y = panel.y() + 4;
        for (int i = first; i < end; i++) {
            var option = options.get(i);
            boolean selected = filters.values(open.spec.key()).contains(option.id());
            place(option.label(), option.mark(), option.gem(), selected, panel.x() + 4, y, panel.width() - 8, () -> {
                filters.toggle(open.spec.key(), option.id());
                update();
                int stay = focus;
                showPanel();
                setFocus(Math.min(stay, buttons.size() - 1));
            });
            y += ROW_HEIGHT;
        }
        int nav = options.size() > perPage ? Math.min(15, panel.width() / 5) : 0;
        if (nav > 0) {
            place(Component.translatable("playerdex.ui.page_previous"), UiIcon.LEFT, null, false, panel.x() + 4, y, nav, () -> { if (page > 0) { page--; showPanel(); } });
            place(Component.translatable("playerdex.ui.page_next"), UiIcon.RIGHT, null, false, panel.right() - nav - 4, y, nav, () -> { if (end < options.size()) { page++; showPanel(); } });
        }
        place(Component.translatable("gui.done"), null, null, false, panel.x() + 4 + nav, y, panel.width() - 8 - nav * 2, this::closePanel);
        setFocus(0);
    }

    private BookLayout.Rect displayedPanel() {
        if (panel == null) return null;
        int shift = panelShift();
        for (var button : buttons) button.setY(button.targetY - shift);
        return new BookLayout.Rect(panel.x(), panel.y() - shift, panel.width(), panel.height());
    }

    private int panelShift() {
        if (!animate || panel == null) return 0;
        int distance = Math.min(8, panel.y() - layout.left().y());
        return Math.round(distance * (1 - Math.clamp((System.nanoTime() - panelOpenedAt) / (float) SLIDE_NANOS, 0f, 1f)));
    }

    void drawPanel(GuiGraphicsExtractor g, int x, int y, float delta) {
        var area = displayedPanel();
        if (area == null) return;
        g.nextStratum();
        PlayerDexArt.panel(g, BookTheme.CARD_SELECTED, area.x(), area.y(), area.width(), area.height());
        for (var button : buttons) button.extractRenderState(g, x, y, delta);
    }

    private void place(Component label, UiIcon mark, net.minecraft.resources.Identifier gem, boolean selected, int x, int y, int width, Runnable action) {
        buttons.add(new PanelButton(label, mark, gem, selected, x, y, width, action));
    }

    private static final class PanelButton extends Button {
        private final int targetY;
        private final Component label;
        private final UiIcon mark;
        private final net.minecraft.resources.Identifier gem;
        private final boolean selected;

        PanelButton(Component label, UiIcon mark, net.minecraft.resources.Identifier gem, boolean selected, int x, int y, int width, Runnable action) {
            super(x, y, width, ROW_HEIGHT - 1, selected ? Component.translatable("playerdex.ribbon.selected", label) : label,
                    b -> action.run(), DEFAULT_NARRATION);
            this.label = label;
            this.mark = mark;
            this.gem = gem;
            this.selected = selected;
            targetY = y;
        }
        @Override protected void extractContents(GuiGraphicsExtractor g, int x, int y, float delta) {
            PlayerDexArt.panel(g, isHoveredOrFocused() ? BookTheme.CARD_SELECTED : BookTheme.CARD,
                    getX(), getY(), getWidth(), getHeight());
            var area = new BookLayout.Rect(getX() + 3, getY(), getWidth() - 6, getHeight());
            if (mark == UiIcon.LEFT || mark == UiIcon.RIGHT) {
                mark.centered(g, area, BookTheme.INK);
                return;
            }
            int iconY = getY() + (getHeight() - 9) / 2;
            int leading = 0;
            if (selected) {
                UiIcon.CHECK.draw(g, area.x(), iconY, 9, BookTheme.INK);
                leading += 11;
            }
            if (mark != null && area.width() >= leading + 15) {
                mark.draw(g, area.x() + leading, iconY, 9, BookTheme.INK);
                leading += 11;
            }
            if (gem != null && area.width() >= leading + 15) {
                BookTheme.sprite(g, gem, area.x() + leading, getY() + (getHeight() - 11) / 2, 11, 11);
                leading += 14;
            }
            TextFit.draw(g, Minecraft.getInstance().font, label,
                    new BookLayout.Rect(area.x() + leading, area.y(), area.width() - leading, area.height()),
                    leading == 0, BookTheme.INK, x, y);
        }
    }

    private final class RibbonButton extends Button {
        final Spec spec;
        List<Choice> options = List.of();
        boolean pulled;
        long at;
        float start;

        RibbonButton(Spec spec, int x, int y, int w, int h) {
            super(x, y, w, h, Component.translatable("playerdex.ribbon." + spec.key()), ignored -> {}, DEFAULT_NARRATION);
            this.spec = spec;
            pulled = filters.active(spec.key());
            start = pulled ? 1 : 0;
            update();
        }
        @Override public void onPress(net.minecraft.client.input.InputWithModifiers input) { activate(this); }

        void update() {
            boolean next = filters.active(spec.key()) || open == this;
            if (next != pulled) {
                long now = System.nanoTime();
                start = extension(now);
                pulled = next;
                at = now;
            }
            setTooltip(Tooltip.create(Component.translatable("playerdex.ribbon.state", getMessage(),
                    Component.translatable(filters.active(spec.key()) ? "playerdex.ui.on_suffix" : "playerdex.ui.off_suffix"))));
        }
        float extension(long now) {
            float target = pulled ? 1 : 0;
            float progress = animate ? Math.clamp((now - at) / (float) SLIDE_NANOS, 0f, 1f) : 1;
            return start + (target - start) * progress;
        }
        @Override protected void extractContents(GuiGraphicsExtractor g, int x, int y, float delta) {
            int edge = Math.max(getX(), layout.cover().x() - 20 - Math.round(9 * extension(System.nanoTime())));
            int tail = layout.cover().x() + 4;
            String texture = contrast ? "ribbon" : "ribbon_" + spec.key();
            var art = PlayerDexArt.texture(texture + (pulled || isHoveredOrFocused() ? "_active" : ""));
            BookTheme.sprite(g, art, edge, getY(), tail - edge, getHeight());
            spec.mark().centered(g, new BookLayout.Rect(edge + 2, getY(), 17, getHeight()), 0xFFFFEAC8);
        }
    }

    record Spec(String key, UiIcon mark, Supplier<List<Choice>> choices) {}
    record Choice(String id, Component label, UiIcon mark, net.minecraft.resources.Identifier gem) {
        Choice(String id, Component label) { this(id, label, null, null); }
        Choice(String id, Component label, UiIcon mark) { this(id, label, mark, null); }
    }

    static List<Choice> recentChoices() {
        return List.of(new Choice("today", Component.translatable("playerdex.ribbon.today")),
                new Choice("week", Component.translatable("playerdex.ribbon.week")));
    }
}

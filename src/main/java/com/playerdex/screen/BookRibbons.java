package com.playerdex.screen;

import com.playerdex.collection.FilterSet;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Shared filter rail. Its option buttons use the same focus and narration as Book buttons. */
final class BookRibbons {
    private static final long SLIDE_NANOS = 200_000_000L;
    private static final int CHOICES_PER_PAGE = 5;
    private final FilterSet filters;
    private final Consumer<Button> add;
    private final Consumer<Button> remove;
    private final Runnable changed;
    private final boolean animate;
    private final int left;
    private final int top;
    private final int bottom;
    private final int step;
    private final List<RibbonButton> ribbons = new ArrayList<>();
    private final List<Button> panel = new ArrayList<>();
    private RibbonButton open;
    private int page;
    private long panelOpenedAt;

    BookRibbons(FilterSet filters, Consumer<Button> add, Consumer<Button> remove, Runnable changed,
                boolean animate, int left, int top, int bottom, List<Spec> specs) {
        this.filters = filters;
        this.add = add;
        this.remove = remove;
        this.changed = changed;
        this.animate = animate;
        this.left = left;
        this.top = top;
        this.bottom = bottom;
        step = Math.clamp((bottom - top - 13) / specs.size(), 12, 20);
        for (Spec spec : specs) {
            var button = new RibbonButton(spec, top + ribbons.size() * step);
            ribbons.add(button);
            add.accept(button);
        }
    }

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
        } else if (open == button) {
            closePanel();
        } else {
            closePanel();
            open = button;
            panelOpenedAt = System.nanoTime();
            page = 0;
            open.options = open.spec.choices().get();
            showPanel();
            button.update();
        }
    }

    private void closePanel() {
        for (Button button : panel) remove.accept(button);
        panel.clear();
        var previous = open;
        open = null;
        if (previous != null) { previous.options = List.of(); previous.update(); }
    }

    private void showPanel() {
        for (Button button : panel) remove.accept(button);
        panel.clear();
        var options = open.options;
        int start = page * CHOICES_PER_PAGE;
        int end = Math.min(start + CHOICES_PER_PAGE, options.size());
        int x = left + 8;
        int y = Math.max(top, Math.min(open.getY(), bottom - (end - start + 1) * 15));
        for (int i = start; i < end; i++) {
            var option = options.get(i);
            var label = filters.values(open.spec.key()).contains(option.id())
                    ? Component.translatable("playerdex.ribbon.selected", option.label()) : option.label();
            place(label, x, y, 114, () -> {
                filters.toggle(open.spec.key(), option.id());
                update();
                showPanel();
            });
            y += 15;
        }
        if (options.size() > CHOICES_PER_PAGE) {
            place(Component.literal("‹"), x, y, 22, () -> { if (page > 0) { page--; showPanel(); } });
            place(Component.literal("›"), x + 92, y, 22, () -> { if (end < options.size()) { page++; showPanel(); } });
        }
        place(Component.translatable("gui.done"), x + 23, y, 68, this::closePanel);
    }

    void tick() {
        if (open == null || !animate) return;
        int shift = panelShift();
        for (Button button : panel) {
            if (button instanceof ChoiceButton choice) choice.setX(choice.targetX - shift);
        }
    }

    private int panelShift() {
        if (!animate) return 0;
        return Math.round(14 * (1 - Math.clamp((System.nanoTime() - panelOpenedAt) / (float) SLIDE_NANOS, 0f, 1f)));
    }

    private void place(Component label, int x, int y, int w, Runnable action) {
        Button button = new ChoiceButton(label, x, y, w, action);
        button.setTooltip(Tooltip.create(label));
        panel.add(button);
        add.accept(button);
    }

    private final class ChoiceButton extends Button {
        private final int targetX;
        ChoiceButton(Component label, int x, int y, int width, Runnable action) {
            super(x - panelShift(), y, width, 14, label, b -> action.run(), DEFAULT_NARRATION);
            targetX = x;
        }
        @Override protected void extractContents(GuiGraphicsExtractor g, int x, int y, float delta) {
            PlayerDexArt.panel(g, isHoveredOrFocused() ? BookTheme.CARD_SELECTED : BookTheme.CARD, getX(), getY(), getWidth(), getHeight());
            var font = net.minecraft.client.Minecraft.getInstance().font;
            String label = font.plainSubstrByWidth(getMessage().getString(), getWidth() - 6);
            BookTheme.centered(g, font, label, getX() + getWidth() / 2, getY() + 3, BookTheme.INK);
        }
    }

    private final class RibbonButton extends Button {
        final Spec spec;
        List<Choice> options = List.of();
        boolean pulled;
        long at;
        float start;

        RibbonButton(Spec spec, int y) {
            super(Math.max(0, left - 30), y, 31, step - 1, Component.translatable("playerdex.ribbon." + spec.key()),
                    ignored -> {}, DEFAULT_NARRATION);
            this.spec = spec;
            setTooltip(Tooltip.create(getMessage()));
            pulled = filters.active(spec.key());
            start = pulled ? 1 : 0;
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
        }

        float extension(long now) {
            float target = pulled ? 1 : 0;
            float progress = animate ? Math.clamp((now - at) / (float) SLIDE_NANOS, 0f, 1f) : 1;
            return start + (target - start) * progress;
        }

        @Override protected void extractContents(GuiGraphicsExtractor g, int x, int y, float delta) {
            int offset = Math.round(9 * extension(System.nanoTime()));
            int edge = left - 20 - offset;
            var art = PlayerDexArt.texture(pulled || isHoveredOrFocused() ? "ribbon_active" : "ribbon");
            BookTheme.sprite(g, art, edge, getY(), 24, getHeight());
            var font = net.minecraft.client.Minecraft.getInstance().font;
            g.text(font, spec.mark(), edge + 11 - font.width(spec.mark()) / 2, getY() + (getHeight() - 8) / 2, 0xFFFFEAC8, false);
        }
    }

    record Spec(String key, String mark, Supplier<List<Choice>> choices) {}
    record Choice(String id, Component label) {}

    static List<Choice> recentChoices() {
        return List.of(new Choice("today", Component.translatable("playerdex.ribbon.today")),
                new Choice("week", Component.translatable("playerdex.ribbon.week")));
    }
}

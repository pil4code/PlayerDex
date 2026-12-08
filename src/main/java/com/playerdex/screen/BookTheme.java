package com.playerdex.screen;

import com.playerdex.collection.Rarity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.function.Consumer;

final class BookTheme {
    static final int INK = 0xFF472D22;
    static final int MUTED = 0xFF755638;
    static final Identifier PORTRAIT = PlayerDexArt.texture("portrait");
    static final Identifier CARD = PlayerDexArt.texture("card");
    static final Identifier CARD_SELECTED = PlayerDexArt.texture("card_selected");
    static final Identifier HOVER = PlayerDexArt.texture("widget_hover");
    static final Identifier BOOKMARK = PlayerDexArt.texture("bookmark");
    static final Identifier FAVORITE = PlayerDexArt.texture("bookmark_gold");
    static final Identifier GALLERY = PlayerDexArt.texture("gallery");
    static final Identifier CLOCK = PlayerDexArt.texture("clock");
    static final Identifier EYE = PlayerDexArt.texture("sightings");
    static final Identifier TAPE = PlayerDexArt.texture("tape");
    static final Identifier PAGE_TURN = PlayerDexArt.texture("page_turn");
    private static final Identifier COVER = PlayerDexArt.texture("cover");
    private static final Identifier SHADOW = PlayerDexArt.texture("shadow");
    private static final Identifier PAGES = PlayerDexArt.texture("pages");
    private static final Identifier SPINE = PlayerDexArt.texture("spine");
    private static final Identifier STACK = PlayerDexArt.texture("page_stack");
    private static final Identifier TAB = PlayerDexArt.texture("tab");
    private static final Identifier TAB_OPEN = PlayerDexArt.texture("tab_selected");
    private static final Identifier BUTTON = PlayerDexArt.texture("widget");
    private static final Identifier PRESSED = PlayerDexArt.texture("widget_pressed");
    private static final Identifier NOTE = PlayerDexArt.texture("note");
    private static final Identifier[] GEMS = {
            PlayerDexArt.texture("gem_0"), PlayerDexArt.texture("gem_1"), PlayerDexArt.texture("gem_2"),
            PlayerDexArt.texture("gem_3"), PlayerDexArt.texture("gem_4")
    };

    private BookTheme() {
    }

    static Identifier gem(Rarity rarity) {
        return GEMS[rarity.ordinal()];
    }

    static void book(GuiGraphicsExtractor g, BookLayout layout) {
        var cover = layout.cover();
        book(g, cover.x(), cover.y(), cover.width(), cover.height());
    }

    static void book(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0xB0201513);
        PlayerDexArt.panel(g, SHADOW, x - 5, y + 1, w + 12, h + 12);
        PlayerDexArt.panel(g, COVER, x, y, w, h);
        int half = w / 2;
        sprite(g, STACK, x + 7, y + h - 13, w - 14, 8);
        PlayerDexArt.panel(g, PAGES, x + 6, y + 4, half - 6, h - 15);
        PlayerDexArt.panel(g, PAGES, x + half, y + 4, w - half - 6, h - 15);
        sprite(g, SPINE, x + half - 10, y + 4, 20, h - 10);
    }

    static void sprite(GuiGraphicsExtractor g, Identifier art, int x, int y, int w, int h) {
        g.blit(art, x, y, x + w, y + h, 0, 1, 0, 1);
    }

    static void centered(GuiGraphicsExtractor g, Font font, Component label, int x, int y, int color) {
        g.text(font, label, x - font.width(label) / 2, y, color, false);
    }

    static void centered(GuiGraphicsExtractor g, Font font, String label, int x, int y, int color) {
        g.text(font, label, x - font.width(label) / 2, y, color, false);
    }

    static void tabs(Consumer<Button> register, int left, int top, int width, Tab selected, Consumer<Tab> change) {
        tabs(register, left, top, width, selected, false, change);
    }

    static void tabs(Consumer<Button> register, int left, int top, int width, Tab selected, boolean editor, Consumer<Tab> change) {
        var font = Minecraft.getInstance().font;
        var tabs = java.util.Arrays.stream(Tab.values()).filter(tab -> editor || tab != Tab.EDITOR).toList();
        var widths = tabs.stream().map(tab -> tab == Tab.PROFILE ? 29 : font.width(tab.label) + 12).toList();
        var slots = tabSlots(left, top, width, widths);
        for (int i = 0; i < tabs.size(); i++) {
            var tab = tabs.get(i);
            var slot = slots.get(i);
            if (tab == Tab.PROFILE) {
                var profile = new ProfileBookmark(slot, ignored -> change.accept(tab), selected == tab);
                register.accept(profile);
                continue;
            }
            var button = new PaperButton(tab.label, ignored -> change.accept(tab), slot.x(), slot.y(),
                    slot.width(), slot.height(), null, true);
            if (font.width(tab.label) + 5 > slot.width()) {
                var shortLabel = Component.translatable("playerdex.tab.short." + tab.name().toLowerCase(java.util.Locale.ROOT));
                if (font.width(shortLabel) + 5 <= slot.width()) {
                    button.caption = shortLabel;
                } else {
                    button.mark = tab.mark;
                    button.iconOnly = true;
                }
            }
            button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(tab.label));
            button.active = tab != selected;
            register.accept(button);
        }
    }

    static java.util.List<BookLayout.Rect> tabSlots(int left, int top, int width, java.util.List<Integer> wanted) {
        int available = Math.max(0, width - 8 - 2 * (wanted.size() - 1));
        int total = wanted.stream().mapToInt(Integer::intValue).sum();
        int used = Math.min(available, total);
        int x = left + (width - used - 2 * (wanted.size() - 1)) / 2;
        var result = new java.util.ArrayList<BookLayout.Rect>();
        int before = 0;
        for (int item : wanted) {
            int next = before + item;
            int size = used * next / total - used * before / total;
            result.add(new BookLayout.Rect(x, top - 16, size, 18));
            before = next;
            x += size + 2;
        }
        return result;
    }

    static Button button(Component label, Button.OnPress press, int x, int y, int w, int h) {
        return button(label, press, x, y, w, h, null);
    }

    static Button button(Component label, Button.OnPress press, int x, int y, int w, int h, Identifier icon) {
        return new PaperButton(label, press, x, y, w, h, icon, false);
    }

    static Button iconButton(UiIcon mark, Runnable press, BookLayout.Rect area) {
        var label = mark.controlLabel();
        var button = markedButton(label, mark, true, ignored -> press.run(), area);
        button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(label));
        return button;
    }

    static Button markedButton(Component label, UiIcon mark, boolean only, Button.OnPress press, BookLayout.Rect area) {
        var button = new PaperButton(label, press, area.x(), area.y(), area.width(), area.height(), null, false);
        button.mark = mark;
        button.iconOnly = only;
        return button;
    }

    static void bindingConflict(Button button, boolean conflict) {
        ((PaperButton) button).mark = conflict ? UiIcon.WARNING : null;
    }

    static UiIcon rarityMark(Rarity rarity) {
        return switch (rarity) {
            case COMMON -> UiIcon.CIRCLE;
            case UNCOMMON -> UiIcon.SQUARE;
            case RARE -> UiIcon.DIAMOND;
            case EPIC -> UiIcon.STAR;
            case LEGENDARY -> UiIcon.SPARK;
        };
    }

    enum Tab {
        DEX(Component.translatable("playerdex.ui.dex"), UiIcon.BOOK),
        GALLERY(Component.translatable("playerdex.ui.gallery"), UiIcon.PHOTO),
        AWARDS(Component.translatable("playerdex.ui.awards"), UiIcon.STAR),
        EDITOR(Component.translatable("playerdex.editor.title"), UiIcon.PENCIL),
        SETTINGS(Component.translatable("screen.playerdex.settings"), UiIcon.SETTINGS),
        PROFILE(Component.translatable("playerdex.profile.bookmark"), UiIcon.GROUP);

        private final Component label;
        private final UiIcon mark;

        Tab(Component label, UiIcon mark) {
            this.label = label;
            this.mark = mark;
        }
    }

    private static final class PaperButton extends Button {
        private final Identifier icon;
        private final boolean tab;
        private long pressedAt;
        private Component caption;
        private UiIcon mark;
        private boolean iconOnly;

        private PaperButton(Component label, OnPress action, int x, int y, int w, int h, Identifier icon, boolean tab) {
            super(x, y, w, h, label, action, DEFAULT_NARRATION);
            this.icon = icon;
            this.tab = tab;
        }

        @Override
        public void onPress(net.minecraft.client.input.InputWithModifiers input) {
            pressedAt = System.nanoTime();
            super.onPress(input);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
            var tour = com.playerdex.PlayerDexClient.tour();
            boolean pressed = System.nanoTime() - pressedAt < 105_000_000
                    || tour != null && tour.previewPress(this);
            boolean hover = isHoveredOrFocused() && active;
            Identifier art = tab ? (!active ? TAB_OPEN : hover || pressed ? PRESSED : TAB)
                    : pressed ? PRESSED : hover ? HOVER : BUTTON;
            PlayerDexArt.panel(g, art, getX(), getY(), getWidth(), getHeight());
            int color = tab && active && !hover && !pressed ? 0xFFFFE8BF : active || tab ? INK : MUTED;
            if (iconOnly && mark != null) {
                mark.centered(g, new BookLayout.Rect(getX(), getY(), getWidth(), getHeight()), color);
                return;
            }
            var font = Minecraft.getInstance().font;
            String label = (caption == null ? getMessage() : caption).getString();
            boolean showIcon = mark != null || icon != null && getWidth() >= font.width(label) + 15;
            int labelSpace = Math.max(0, getWidth() - (showIcon ? 16 : 5));
            if (!tab && !showIcon && getHeight() >= 22 && font.width(label) > labelSpace) {
                var lines = font.split(getMessage(), Math.max(1, labelSpace));
                int textY = getY() + (getHeight() - Math.min(lines.size(), 2) * 9) / 2;
                for (int i = 0; i < Math.min(lines.size(), 2); i++) {
                    var line = lines.get(i);
                    g.text(font, line, getX() + (getWidth() - font.width(line)) / 2, textY + i * 9, INK, false);
                }
                if (lines.size() > 2 && isHoveredOrFocused()) g.setTooltipForNextFrame(getMessage(), mouseX, mouseY);
                return;
            }
            String displayed = TextFit.ellipsis(font, label, labelSpace);
            int iconSpace = showIcon ? 12 : 0;
            int x = getX() + (getWidth() - font.width(displayed) - iconSpace) / 2;
            int y = getY() + (getHeight() - 8) / 2 + (pressed ? 1 : 0);
            if (mark != null) mark.draw(g, x, y - 1, 9, color);
            else if (showIcon) sprite(g, icon, x, y - 1, 10, 10);
            g.text(font, displayed, x + iconSpace, y, color, false);
            if (!displayed.equals(label) && isHoveredOrFocused()) g.setTooltipForNextFrame(getMessage(), mouseX, mouseY);

        }
    }

    static final class Field extends EditBox {
        private final boolean note;
        private final int inset;
        private final Font font;
        private final String hint;
        private long pressedAt;

        Field(Font font, int x, int y, int w, int h, Component label, boolean note) {
            super(font, x + 5, y + (h - 8) / 2, Math.max(3, w - 10), h - (h - 8) / 2, label);
            this.note = note;
            this.font = font;
            inset = (h - 8) / 2;
            hint = TextFit.ellipsis(font, label.getString(), getWidth());
            setBordered(false);
            setTextColor(INK);
            setTextColorUneditable(MUTED);
            setTextShadow(false);
        }

        @Override
        public void onClick(MouseButtonEvent input, boolean doubleClick) {
            pressedAt = System.nanoTime();
            super.onClick(input, doubleClick);
        }

        @Override
        public void extractWidgetRenderState(GuiGraphicsExtractor g, int x, int y, float partialTick) {
            var art = note ? NOTE : System.nanoTime() - pressedAt < 105_000_000 ? PRESSED
                    : isHoveredOrFocused() ? HOVER : BUTTON;
            PlayerDexArt.panel(g, art, getX() - 5, getY() - inset, getWidth() + 10, getHeight() + inset);
            super.extractWidgetRenderState(g, x, y, partialTick);
            if (getValue().isEmpty() && !isFocused()) {
                g.text(font, hint, getX(), getY(), MUTED, false);
            }
        }
    }
}

package com.playerdex.screen;

import com.playerdex.collection.FilterSet;
import com.playerdex.collection.GalleryQuery;
import com.playerdex.data.DexStore;
import com.playerdex.data.PhotoAspect;
import com.playerdex.data.PhotoStore;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class GlobalGalleryScreen extends Screen {
    private final DexBookScreen book;
    private final DexStore dex;
    private final PhotoStore photos;
    private final PhotoTextures textures;
    private final FilterSet filters = new FilterSet();
    private final List<Cell> cells = new ArrayList<>();
    private List<PhotoStore.SavedPhoto> matches = List.of();
    private GalleryQuery.Sort sort = GalleryQuery.Sort.NEWEST;
    private BookRibbons ribbons;
    private Button previous;
    private Button next;
    private Button clear;
    private int left, top, panelWidth, panelHeight, page;
    private long revision;
    private String query = "";
    private Component pageLabel = Component.empty();

    GlobalGalleryScreen(DexBookScreen book, DexStore dex, PhotoStore photos) {
        super(Component.translatable("playerdex.ui.gallery"));
        this.book = book;
        this.dex = dex;
        this.photos = photos;
        textures = new PhotoTextures(photos);
    }

    @Override protected void init() {
        panelWidth = Math.min(442, width - 66);
        panelHeight = Math.min(268, height - 38);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        BookTheme.tabs(this::addRenderableWidget, left, top, panelWidth, BookTheme.Tab.GALLERY, book::openTab);
        int control = Math.max(38, (panelWidth - 30) / 3);
        var search = addRenderableWidget(new BookTheme.Field(font, left + 13, top + 14,
                panelWidth - control * 2 - 32, 15, Component.translatable("playerdex.gallery.search"), false));
        search.setMaxLength(32);
        search.setValue(query);
        var sortButton = addRenderableWidget(BookTheme.button(Component.literal(sort.label()), b -> {
            sort = GalleryQuery.Sort.values()[(sort.ordinal() + 1) % GalleryQuery.Sort.values().length];
            b.setMessage(Component.literal(sort.label()));
            page = 0;
            apply();
        }, left + panelWidth - control * 2 - 14, top + 14, control - 2, 15));
        sortButton.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.change_sort_order")));
        clear = addRenderableWidget(BookTheme.button(Component.empty(), b -> ribbons.clear(),
                left + panelWidth - control - 13, top + 14, control, 15));
        clear.setTooltip(Tooltip.create(Component.translatable("playerdex.ribbon.clear")));

        int columns = Math.clamp((panelWidth - 26) / 82, 1, 4);
        int rows = Math.clamp((panelHeight - 66) / 61, 1, 3);
        int tileW = (panelWidth - 26) / columns;
        int tileH = Math.max(19, (panelHeight - 65) / rows);
        cells.clear();
        for (int row = 0; row < rows; row++) for (int column = 0; column < columns; column++) {
            cells.add(addRenderableWidget(new Cell(left + 13 + column * tileW, top + 35 + row * tileH, tileW - 3, tileH - 3)));
        }
        int footer = top + panelHeight - 24;
        previous = addRenderableWidget(BookTheme.button(Component.literal("‹"), b -> { page--; updateCells(); }, left + 12, footer, 24, 14));
        next = addRenderableWidget(BookTheme.button(Component.literal("›"), b -> { page++; updateCells(); }, left + panelWidth - 36, footer, 24, 14));

        ribbons = new BookRibbons(filters, this::addRenderableWidget, this::removeWidget, () -> { page = 0; apply(); },
                dex.collectionSettings().uiEffects(), left, top + 34, top + panelHeight - 10, List.of(
                new BookRibbons.Spec("selfies", "☺", null), new BookRibbons.Spec("group", "♟", null),
                new BookRibbons.Spec("aspect", "↔", this::aspects), new BookRibbons.Spec("zoomed", "+", null),
                new BookRibbons.Spec("recent", "◷", BookRibbons::recentChoices)));
        search.setResponder(text -> { query = text; page = 0; apply(); });
        apply();
    }

    private List<BookRibbons.Choice> aspects() {
        return java.util.Arrays.stream(PhotoAspect.values())
                .map(aspect -> new BookRibbons.Choice(aspect.name(), Component.literal(aspect.label()))).toList();
    }

    private void apply() {
        var names = new java.util.HashMap<UUID, String>();
        for (var entry : dex.entries()) names.put(entry.uuid(), entry.username());
        names.put(DexStore.ME, com.playerdex.UiText.get("screen.playerdex.me"));
        matches = GalleryQuery.find(photos.all(), names, query, filters, sort, System.currentTimeMillis(), ZoneId.systemDefault());
        revision = dex.collectionRevision();
        updateCells();
    }

    private void updateCells() {
        int pages = Math.max(1, Math.ceilDiv(matches.size(), cells.size()));
        page = Math.clamp(page, 0, pages - 1);
        for (int i = 0; i < cells.size(); i++) {
            int index = page * cells.size() + i;
            cells.get(i).setPhoto(index < matches.size() ? matches.get(index) : null);
        }
        clear.setMessage(Component.translatable("playerdex.ribbon.count", filters.count()));
        clear.active = filters.count() > 0;
        pageLabel = Component.translatable("playerdex.ui.page_count", page + 1, pages);
        previous.active = page > 0;
        next.active = page + 1 < pages;
    }

    @Override public void tick() { ribbons.tick(); if (revision != dex.collectionRevision()) apply(); }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        BookTheme.book(g, left, top, panelWidth, panelHeight);
        if (matches.isEmpty()) BookTheme.centered(g, font, Component.translatable(filters.count() == 0
                ? "playerdex.ui.no_photos_yet" : "playerdex.ribbon.no_matches"), width / 2, height / 2, BookTheme.INK);
        BookTheme.centered(g, font, pageLabel, width / 2, top + panelHeight - 20, BookTheme.MUTED);
        super.extractRenderState(g, x, y, delta);
    }

    @Override public void removed() { textures.close(); }
    @Override public void onClose() { minecraft.setScreenAndShow(book); }
    @Override public boolean isPauseScreen() { return false; }

    private final class Cell extends Button {
        private PhotoStore.SavedPhoto photo;

        Cell(int x, int y, int w, int h) { super(x, y, w, h, Component.empty(), ignored -> {}, DEFAULT_NARRATION); }

        void setPhoto(PhotoStore.SavedPhoto photo) {
            this.photo = photo;
            visible = active = photo != null;
            if (photo == null) return;
            String name = subjectName(photo.metadata().mainSubject());
            setMessage(Component.literal(name));
            setTooltip(Tooltip.create(Component.translatable("playerdex.gallery.open_photo", name)));
        }
        @Override public void onPress(net.minecraft.client.input.InputWithModifiers input) {
            if (photo != null) minecraft.setScreenAndShow(new PhotoGalleryScreen(GlobalGalleryScreen.this, book,
                    dex, photos, matches, photo.key()));
        }
        @Override protected void extractContents(GuiGraphicsExtractor g, int x, int y, float delta) {
            var art = isHoveredOrFocused() ? BookTheme.CARD_SELECTED : BookTheme.CARD;
            PlayerDexArt.panel(g, art, getX(), getY(), getWidth(), getHeight());
            if (!textures.draw(g, photo.owner(), photo.filename(), getX() + 3, getY() + 2, getWidth() - 6, getHeight() - 13)) {
                var message = Component.translatable(textures.failed(photo.owner(), photo.filename())
                        ? "playerdex.photo.unavailable" : "playerdex.photo.loading");
                BookTheme.centered(g, font, font.plainSubstrByWidth(message.getString(), getWidth() - 6),
                        getX() + getWidth() / 2, getY() + Math.max(1, getHeight() / 2 - 7), BookTheme.MUTED);
            }
            BookTheme.centered(g, font, font.plainSubstrByWidth(getMessage().getString(), getWidth() - 4),
                    getX() + getWidth() / 2, getY() + getHeight() - 10, BookTheme.INK);
        }
    }

    private String subjectName(UUID id) {
        if (DexStore.ME.equals(id)) return com.playerdex.UiText.get("screen.playerdex.me");
        var entry = dex.get(id);
        return entry == null ? com.playerdex.UiText.get("playerdex.gallery.removed_subject") : entry.username();
    }
}

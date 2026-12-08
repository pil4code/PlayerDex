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
    private BookLayout layout;
    private int page;
    private long revision;
    private String query = "";
    private long catalogRevision = Long.MIN_VALUE;
    private GalleryCatalog catalog;
    private Component pageLabel = Component.empty();

    GlobalGalleryScreen(DexBookScreen book, DexStore dex, PhotoStore photos) {
        super(Component.translatable("playerdex.ui.gallery"));
        this.book = book;
        this.dex = dex;
        this.photos = photos;
        textures = new PhotoTextures(photos);
    }

    @Override protected void init() {
        layout = BookLayout.fit(width, height);
        var cover = layout.cover();
        var left = layout.left();
        var right = layout.right();
        BookTheme.tabs(this::addRenderableWidget, cover.x(), cover.y(), cover.width(), BookTheme.Tab.GALLERY, dex.editorMode(), book::openTab);
        var search = addRenderableWidget(new BookTheme.Field(font, left.x(), layout.body(false).y(),
                left.width(), 15, Component.translatable("playerdex.gallery.search"), false));
        search.setMaxLength(32);
        search.setValue(query);
        var sortArea = layout.body(true).column(0, 2, 4);
        var clearArea = layout.body(true).column(1, 2, 4);
        var sortButton = addRenderableWidget(BookTheme.button(Component.literal(sort.label()), b -> {
            sort = GalleryQuery.Sort.values()[(sort.ordinal() + 1) % GalleryQuery.Sort.values().length];
            b.setMessage(Component.literal(sort.label()));
            page = 0;
            apply();
        }, sortArea.x(), sortArea.y(), sortArea.width(), 15));
        sortButton.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.change_sort_order")));
        clear = addRenderableWidget(BookTheme.button(Component.empty(), b -> ribbons.clear(),
                clearArea.x(), clearArea.y(), clearArea.width(), 15));
        clear.setTooltip(Tooltip.create(Component.translatable("playerdex.ribbon.clear")));

        cells.clear();
        for (boolean rightPage : new boolean[]{false, true}) {
            for (var cell : grid(layout.body(rightPage))) {
                cells.add(addRenderableWidget(new Cell(cell.x(), cell.y(), cell.width(), cell.height())));
            }
        }
        int footer = right.bottom() - 14;
        int nav = Math.min(24, right.width() / 4);
        previous = addRenderableWidget(BookTheme.iconButton(UiIcon.LEFT, () -> { page--; updateCells(); },
                new BookLayout.Rect(right.x(), footer, nav, 14)));
        next = addRenderableWidget(BookTheme.iconButton(UiIcon.RIGHT, () -> { page++; updateCells(); },
                new BookLayout.Rect(right.right() - nav, footer, nav, 14)));

        ribbons = new BookRibbons(filters, this::addRenderableWidget, () -> { page = 0; apply(); },
                dex.collectionSettings().uiEffects(), dex.cameraSettings().preferences()
                        .enabled(com.playerdex.data.CameraPreferences.Option.HIGH_CONTRAST), layout, List.of(
                new BookRibbons.Spec("selfies", UiIcon.SELFIE, null), new BookRibbons.Spec("group", UiIcon.GROUP, null),
                new BookRibbons.Spec("aspect", UiIcon.ASPECT, this::aspects), new BookRibbons.Spec("zoomed", UiIcon.PLUS, null),
                new BookRibbons.Spec("recent", UiIcon.CLOCK, BookRibbons::recentChoices)));
        search.setResponder(text -> { query = text; page = 0; apply(); });
        apply();
    }

    static List<BookLayout.Rect> grid(BookLayout.Rect body) {
        var area = new BookLayout.Rect(body.x(), body.y() + 19, body.width(), body.height() - 35);
        if (area.height() < 15) return List.of();
        int columns = area.width() >= 189 ? 3 : area.width() >= 116 ? 2 : 1;
        int cellWidth = area.column(0, columns, 4).width();
        int preferred = cellWidth * 3 / 4 + 20;
        int rows = Math.clamp((area.height() + 4) / Math.max(1, preferred + 4), 1, 3);
        var result = new ArrayList<BookLayout.Rect>();
        for (int row = 0; row < rows; row++) {
            int y = area.y() + area.height() * row / rows;
            int h = area.y() + area.height() * (row + 1) / rows - y - 4;
            for (int column = 0; column < columns; column++) {
                var cell = area.column(column, columns, 4);
                result.add(new BookLayout.Rect(cell.x(), y, cell.width(), h));
            }
        }
        return result;
    }

    private List<BookRibbons.Choice> aspects() {
        return java.util.Arrays.stream(PhotoAspect.values())
                .map(aspect -> new BookRibbons.Choice(aspect.name(), Component.literal(aspect.label()))).toList();
    }

    private void apply() {
        revision = dex.collectionRevision();
        if (catalogRevision != revision) {
            catalog = GalleryCatalog.read(dex, photos);
            catalogRevision = revision;
        }
        matches = GalleryQuery.find(catalog.photos(), catalog.names(), query, filters, sort, System.currentTimeMillis(), ZoneId.systemDefault());
        updateCells();
    }

    record GalleryCatalog(List<PhotoStore.SavedPhoto> photos, java.util.Map<UUID, String> names) {
        static GalleryCatalog read(DexStore dex, PhotoStore photos) {
            var names = new java.util.HashMap<UUID, String>();
            for (var entry : dex.entries()) names.put(entry.uuid(), entry.username());
            names.put(DexStore.ME, com.playerdex.UiText.get("screen.playerdex.me"));
            return new GalleryCatalog(photos.all(), names);
        }
    }

    private void updateCells() {
        int pages = Math.max(1, Math.ceilDiv(matches.size(), Math.max(1, cells.size())));
        page = Math.clamp(page, 0, pages - 1);
        for (int i = 0; i < cells.size(); i++) {
            int index = page * cells.size() + i;
            cells.get(i).setPhoto(index < matches.size() ? matches.get(index) : null);
        }
        clear.setMessage(Component.translatable("playerdex.ribbon.count", com.playerdex.UiText.number(filters.count())));
        clear.active = clear.visible = filters.count() > 0;
        pageLabel = Component.translatable("playerdex.ui.page_count", com.playerdex.UiText.number(page + 1), com.playerdex.UiText.number(pages));
        previous.visible = next.visible = pages > 1;
        previous.active = page > 0;
        next.active = page + 1 < pages;
    }

    void showTourRibbon(String key) { ribbons.showForTour(key); }

    @Override public void tick() { if (revision != dex.collectionRevision()) apply(); }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        return ribbons.mouseClicked(event, doubleClick) || super.mouseClicked(event, doubleClick);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical == 0 || !layout.cover().contains(x, y)) return super.mouseScrolled(x, y, horizontal, vertical);
        if (!ribbons.modal()) {
            if (vertical < 0 && next.active) { page++; updateCells(); }
            else if (vertical > 0 && previous.active) { page--; updateCells(); }
        }
        return true;
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        return ribbons.keyPressed(event) || super.keyPressed(event);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        BookTheme.book(g, layout);
        var left = layout.left();
        var right = layout.right();
        TextFit.draw(g, font, title, left.line(left.y(), 12), false, BookTheme.INK, x, y);
        TextFit.draw(g, font, Component.translatable(matches.size() == 1 ? "playerdex.gallery.one_result" : "playerdex.gallery.results",
                        com.playerdex.UiText.number(matches.size())),
                right.line(right.y(), 12), false, BookTheme.MUTED, x, y);
        if (matches.isEmpty()) TextFit.draw(g, font, Component.translatable(filters.count() == 0 && query.isBlank()
                ? "playerdex.gallery.empty" : "playerdex.ribbon.no_matches"),
                right.line(layout.body(true).y() + 25, 12), false, BookTheme.INK, x, y);
        int nav = Math.min(26, right.width() / 4 + 2);
        if (previous.visible) TextFit.draw(g, font, pageLabel, new BookLayout.Rect(right.x() + nav, right.bottom() - 14,
                right.width() - nav * 2, 14), true, BookTheme.MUTED, x, y);
        super.extractRenderState(g, ribbons.modal() ? -1 : x, ribbons.modal() ? -1 : y, delta);
        ribbons.drawPanel(g, x, y, delta);
    }

    @Override public void removed() { textures.close(); }
    @Override public void onClose() { minecraft.setScreenAndShow(book); }
    @Override public boolean isPauseScreen() { return false; }

    private final class Cell extends Button {
        private PhotoStore.SavedPhoto photo;
        private Component caption = Component.empty();
        private String date = "";
        private String extra = "";

        Cell(int x, int y, int w, int h) { super(x, y, w, h, Component.empty(), ignored -> {}, DEFAULT_NARRATION); }

        void setPhoto(PhotoStore.SavedPhoto photo) {
            this.photo = photo;
            visible = active = photo != null;
            if (photo == null) return;
            String name = subjectName(photo.metadata().mainSubject());
            setMessage(Component.literal(name));
            int additional = photo.metadata().subjects().size() - 1;
            caption = additional == 0 ? getMessage() : Component.translatable("playerdex.gallery.extra_subjects", name, com.playerdex.UiText.number(additional));
            extra = additional == 0 ? "" : Component.translatable("playerdex.gallery.extra_count", com.playerdex.UiText.number(additional)).getString();
            long time = photo.metadata().timestamp();
            long now = System.currentTimeMillis();
            date = TimeText.compact(time, now).getString();
            setTooltip(Tooltip.create(Component.translatable("playerdex.gallery.thumb_tooltip",
                    caption, TimeText.relative(time, now), TimeText.exact(time))));
        }
        @Override public void onPress(net.minecraft.client.input.InputWithModifiers input) {
            if (photo != null) minecraft.setScreenAndShow(new PhotoGalleryScreen(GlobalGalleryScreen.this, book,
                    dex, photos, matches, photo.key()));
        }
        @Override protected void extractContents(GuiGraphicsExtractor g, int x, int y, float delta) {
            var art = isHoveredOrFocused() ? BookTheme.CARD_SELECTED : BookTheme.CARD;
            PlayerDexArt.panel(g, art, getX(), getY(), getWidth(), getHeight());
            int captionHeight = 20;
            int imageHeight = Math.max(0, getHeight() - captionHeight - 4);
            int imageWidth = Math.max(0, getWidth() - 6);
            int imageX = getX() + (getWidth() - imageWidth) / 2;
            if (imageHeight >= 5 && !textures.thumbnail(g, photo, imageX, getY() + 3, imageWidth, imageHeight)) {
                var message = Component.translatable(textures.failed(photo.owner(), photo.filename())
                        ? "playerdex.photo.unavailable" : "playerdex.photo.loading");
                TextFit.draw(g, font, message, new BookLayout.Rect(imageX, getY() + 3, imageWidth, imageHeight), true, BookTheme.MUTED, x, y);
            }
            int bottom = getY() + getHeight();
            int nameY = Math.max(getY(), bottom - captionHeight);
            int suffixWidth = extra.isEmpty() ? 0 : font.width(extra) + 3;
            String name = TextFit.ellipsis(font, getMessage().getString(), imageWidth - suffixWidth);
            String line = name.isEmpty() ? extra : extra.isEmpty() ? name : name + " " + extra;
            g.text(font, line, getX() + (getWidth() - font.width(line)) / 2, nameY, BookTheme.INK, false);
            if (getHeight() >= 22) {
                int max = Math.max(0, Math.round((getWidth() - 6) / 0.84f));
                String label = TextFit.ellipsis(font, date, max);
                g.pose().pushMatrix().translate(getX() + getWidth() / 2f, bottom - 10).scale(0.84f);
                g.text(font, label, -font.width(label) / 2, 0, BookTheme.MUTED, false);
                g.pose().popMatrix();
            }
        }
    }

    private String subjectName(UUID id) {
        if (DexStore.ME.equals(id)) return com.playerdex.UiText.get("screen.playerdex.me");
        var entry = dex.get(id);
        return entry == null ? com.playerdex.UiText.get("playerdex.gallery.removed_subject") : entry.username();
    }
}

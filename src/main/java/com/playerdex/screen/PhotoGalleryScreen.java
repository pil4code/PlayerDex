package com.playerdex.screen;

import com.playerdex.data.DexStore;
import com.playerdex.data.LocalFiles;
import com.playerdex.data.PhotoStore;
import com.playerdex.data.PhotoStore.SavedPhoto;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

final class PhotoGalleryScreen extends Screen {
    private final Screen parent;
    private final DexBookScreen book;
    private final DexStore dex;
    private final PhotoStore photos;
    private final PhotoTextures textures;
    private final UUID player;
    private final List<String> galleryKeys;
    private List<SavedPhoto> shots = List.of();
    private String selectedKey;
    private int index;
    private int namesPage;
    private int left, top, panelWidth, panelHeight;
    private long revision;
    private Button previous;
    private Button next;
    private Button delete;
    private Button copy;
    private Button save;
    private boolean exporting;
    private Component message = Component.empty();

    PhotoGalleryScreen(DexBookScreen book, DexStore dex, PhotoStore photos, UUID player) {
        this(book, dex, photos, player, null);
    }

    PhotoGalleryScreen(DexBookScreen book, DexStore dex, PhotoStore photos, UUID player, String initial) {
        this(book, book, dex, photos, player, null, null);
        if (initial != null) {
            var metadata = photos.metadata(player, initial);
            if (metadata != null) selectedKey = new SavedPhoto(player, initial, metadata).key();
        }
    }

    PhotoGalleryScreen(Screen parent, DexBookScreen book, DexStore dex, PhotoStore photos,
                       List<SavedPhoto> selection, String key) {
        this(parent, book, dex, photos, null, selection.stream().map(SavedPhoto::key).toList(), key);
    }

    private PhotoGalleryScreen(Screen parent, DexBookScreen book, DexStore dex, PhotoStore photos,
                               UUID player, List<String> keys, String selected) {
        super(Component.translatable(player == null ? "playerdex.gallery.viewer" : "playerdex.ui.player_gallery"));
        this.parent = parent;
        this.book = book;
        this.dex = dex;
        this.photos = photos;
        this.player = player;
        this.galleryKeys = keys;
        this.selectedKey = selected;
        index = player == null ? 0 : Integer.MAX_VALUE;
        textures = new PhotoTextures(photos);
    }

    @Override protected void init() {
        panelWidth = Math.min(430, width - 20);
        panelHeight = Math.min(288, height - 18);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        reload();
        int footer = top + panelHeight - 24;
        int middle = width / 2;
        previous = button(Component.literal("‹"), middle - 45, footer, 18, () -> turn(-1));
        next = button(Component.literal("›"), middle + 27, footer, 18, () -> turn(1));
        previous.active = index > 0;
        next.active = index + 1 < shots.size();
        previous.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.previous_photo")));
        next.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.next_photo")));
        delete = button(Component.translatable("playerdex.ui.delete"), left + panelWidth - 66, footer, 56, this::confirmDelete);
        button(Component.translatable("gui.back"), left + 10, footer, 46, this::onClose);
        int actionWidth = Math.min(74, (panelWidth - 18) / 2);
        copy = button(PhotoActions.Action.COPY.label(), middle - actionWidth - 3, footer - 46, actionWidth, () -> export(PhotoActions.Action.COPY));
        save = button(PhotoActions.Action.SAVE.label(), middle + 3, footer - 46, actionWidth, () -> export(PhotoActions.Action.SAVE));
        save.setTooltip(Tooltip.create(Component.translatable("playerdex.photo.save_folder")));
        delete.active = !shots.isEmpty();
        copy.active = save.active = !exporting && !shots.isEmpty();
        placeSubjects(footer - 27);
    }

    private void reload() {
        if (player == null) {
            var latest = new java.util.HashMap<String, SavedPhoto>();
            photos.all().forEach(photo -> latest.put(photo.key(), photo));
            shots = galleryKeys.stream().map(latest::get).filter(Objects::nonNull).toList();
        } else {
            var entry = dex.get(player);
            shots = entry == null ? List.of() : entry.photos().stream().map(file -> {
                var info = photos.metadata(player, file);
                return info == null ? null : new SavedPhoto(player, file, info);
            }).filter(Objects::nonNull).toList();
        }
        index = Math.clamp(index, 0, Math.max(0, shots.size() - 1));
        if (selectedKey != null) {
            for (int i = 0; i < shots.size(); i++) if (shots.get(i).key().equals(selectedKey)) { index = i; break; }
        }
        selectedKey = shots.isEmpty() ? null : shots.get(index).key();
        revision = dex.collectionRevision();
    }

    private void placeSubjects(int y) {
        if (shots.isEmpty()) return;
        var ids = shots.get(index).metadata().subjects();
        int columns = Math.max(1, (panelWidth - 50) / 62);
        int pages = Math.ceilDiv(ids.size(), columns);
        namesPage = Math.min(namesPage, pages - 1);
        int buttonWidth = (panelWidth - 48) / columns;
        for (int i = namesPage * columns; i < Math.min((namesPage + 1) * columns, ids.size()); i++) {
            var id = ids.get(i);
            var entry = dex.get(id);
            var label = DexStore.ME.equals(id) ? Component.translatable("screen.playerdex.me")
                    : entry == null ? Component.translatable("playerdex.gallery.removed_subject") : Component.literal(entry.username());
            var button = button(label, left + 24 + (i % columns) * buttonWidth, y, buttonWidth - 2, () -> book.focusEntry(id));
            button.active = entry != null && !DexStore.ME.equals(id);
            button.setTooltip(Tooltip.create(label));
        }
        if (pages > 1) {
            button(Component.literal("‹"), left + 9, y, 13, () -> { namesPage--; rebuildWidgets(); }).active = namesPage > 0;
            button(Component.literal("›"), left + panelWidth - 22, y, 13, () -> { namesPage++; rebuildWidgets(); }).active = namesPage + 1 < pages;
        }
    }

    private Button button(Component label, int x, int y, int width, Runnable action) {
        return addRenderableWidget(BookTheme.button(label, b -> action.run(), x, y, width, 14));
    }

    private void turn(int direction) {
        index += direction;
        selectedKey = null;
        namesPage = 0;
        message = Component.empty();
        rebuildWidgets();
    }

    private void export(PhotoActions.Action action) {
        if (exporting || shots.isEmpty()) return;
        var photo = shots.get(index);
        exporting = true;
        copy.active = save.active = false;
        message = action.pending();
        PhotoActions.run(minecraft, photos, photo.owner(), photo.filename(), action, result -> {
            exporting = false;
            if (minecraft.gui.screen() == this) {
                if (photo.key().equals(selectedKey)) message = result;
                rebuildWidgets();
            }
        });
    }

    private void confirmDelete() {
        if (shots.isEmpty()) return;
        var shot = shots.get(index);
        minecraft.setScreenAndShow(new ConfirmScreen(confirmed -> {
            minecraft.setScreenAndShow(this);
            if (confirmed) LocalFiles.submit(() -> {
                synchronized (dex) {
                    return player == null ? photos.deleteCapture(shot) : photos.delete(player, shot.filename());
                }
            }).whenComplete((ok, failure) -> minecraft.execute(() -> {
                if (failure != null || !Boolean.TRUE.equals(ok)) message = Component.translatable("playerdex.data.error");
                if (minecraft.gui.screen() == this) rebuildWidgets();
            }));
        }, Component.translatable("playerdex.ui.remove_this_photo"), Component.translatable(player == null
                ? "playerdex.gallery.delete_capture" : "playerdex.ui.this_removes_the_photo_from_this_gallery")));
    }

    @Override public void tick() { if (revision != dex.collectionRevision()) rebuildWidgets(); }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        BookTheme.book(g, left, top, panelWidth, panelHeight);
        BookTheme.centered(g, font, title, width / 2, top + 11, BookTheme.INK);
        if (shots.isEmpty()) {
            BookTheme.centered(g, font, Component.translatable("playerdex.ui.no_photos_yet"), width / 2, height / 2, BookTheme.INK);
        } else {
            var shot = shots.get(index);
            if (!textures.draw(g, shot.owner(), shot.filename(), left + 14, top + 25, panelWidth - 28,
                    Math.max(10, panelHeight - 110), true)) {
                BookTheme.centered(g, font, Component.translatable(textures.failed(shot.owner(), shot.filename())
                        ? "playerdex.gallery.cleanup" : "playerdex.photo.loading"), width / 2, height / 2 - 13, BookTheme.MUTED);
            }
            var metadata = shot.metadata();
            int count = metadata.subjects().size();
            var information = Component.translatable("playerdex.gallery.metadata",
                    String.format(com.playerdex.UiText.locale(), "%.1f×", metadata.zoom()), metadata.aspect().label(),
                    Component.translatable(count == 1 ? "playerdex.gallery.subject" : "playerdex.gallery.subjects", count));
            var caption = message.getString().isEmpty() ? information : message;
            int footer = top + panelHeight - 24;
            BookTheme.centered(g, font, font.plainSubstrByWidth(caption.getString(), panelWidth - 16), width / 2, footer - 58, BookTheme.MUTED);
            BookTheme.centered(g, font, Component.translatable("playerdex.ui.page_count", index + 1, shots.size()), width / 2, footer + 4, BookTheme.MUTED);
        }
        super.extractRenderState(g, x, y, delta);
    }

    @Override public void onClose() { minecraft.setScreenAndShow(parent); }
    @Override public void removed() { textures.close(); }
    @Override public boolean isPauseScreen() { return false; }
}

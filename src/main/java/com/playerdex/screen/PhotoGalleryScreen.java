package com.playerdex.screen;

import com.playerdex.data.DexStore;
import com.playerdex.data.LocalFiles;
import com.playerdex.data.PhotoStore;
import com.playerdex.data.PhotoStore.SavedPhoto;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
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
    private BookLayout layout;
    private long revision;
    private Button previous;
    private Button next;
    private Button delete;
    private Button copy;
    private Button save;
    private boolean exporting;
    private boolean checkingFile;
    private String missingFile;
    private int fileCheckTicks;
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
        layout = BookLayout.fit(width, height);
        var left = layout.left();
        var right = layout.right();
        reload();
        int footer = right.bottom() - 14;
        int nav = Math.min(20, right.width() / 4);
        previous = addRenderableWidget(BookTheme.iconButton(UiIcon.LEFT, () -> turn(-1), new BookLayout.Rect(right.x(), footer, nav, 14)));
        next = addRenderableWidget(BookTheme.iconButton(UiIcon.RIGHT, () -> turn(1), new BookLayout.Rect(right.right() - nav, footer, nav, 14)));
        previous.active = index > 0;
        next.active = index + 1 < shots.size();
        previous.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.previous_photo")));
        next.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.next_photo")));
        button(Component.translatable("gui.back"), left.x(), left.bottom() - 14, Math.min(54, left.width()), this::onClose);
        var actions = right.line(footer - 34, 14);
        var column0 = actions.column(0, 2, 3);
        var column1 = actions.column(1, 2, 3);
        var lower = right.line(footer - 17, 14);
        var portraitArea = lower.column(0, 2, 3);
        var column2 = lower.column(1, 2, 3);
        var entry = portraitEntry();
        var portrait = button(Component.translatable("playerdex.photo.use_portrait"), portraitArea.x(), portraitArea.y(),
                portraitArea.width(), this::setPortrait);
        portrait.active = entry != null && !shots.get(index).filename().equals(entry.featuredPhoto());
        portrait.setTooltip(Tooltip.create(Component.translatable(entry == null ? "playerdex.photo.portrait_no_entry"
                : portrait.active ? "playerdex.photo.use_portrait_tip" : "playerdex.photo.portrait_current")));
        copy = button(PhotoActions.Action.COPY.label(), column0.x(), column0.y(), column0.width(), () -> export(PhotoActions.Action.COPY));
        save = button(PhotoActions.Action.SAVE.label(), column1.x(), column1.y(), column1.width(), () -> export(PhotoActions.Action.SAVE));
        delete = button(Component.translatable("playerdex.ui.delete"), column2.x(), column2.y(), column2.width(), this::confirmDelete);
        save.setTooltip(Tooltip.create(Component.translatable("playerdex.photo.save_folder")));
        delete.active = !shots.isEmpty();
        copy.active = save.active = !exporting && !shots.isEmpty();
        placeSubjects(layout.body(true));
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

    private void placeSubjects(BookLayout.Rect area) {
        if (shots.isEmpty()) return;
        var ids = shots.get(index).metadata().subjects();
        int startY = area.y() + detailsHeight(area);
        int room = area.bottom() - 51 - startY;
        if (room < 14) return;
        int columns = area.width() >= 125 ? 2 : 1;
        int rows = Math.max(1, Math.min(3, (room - (ids.size() > columns ? 14 : 0)) / 15));
        int perPage = rows * columns;
        int pages = Math.ceilDiv(ids.size(), perPage);
        namesPage = Math.min(namesPage, pages - 1);
        for (int i = namesPage * perPage; i < Math.min((namesPage + 1) * perPage, ids.size()); i++) {
            var id = ids.get(i);
            var entry = dex.get(id);
            var label = DexStore.ME.equals(id) ? Component.translatable("screen.playerdex.me")
                    : entry == null ? Component.translatable("playerdex.gallery.removed_subject") : Component.literal(entry.username());
            var rect = area.column(i % columns, columns, 3);
            var button = button(label, rect.x(), startY + (i % perPage) / columns * 15, rect.width(), () -> book.focusEntry(id));
            button.active = entry != null && !DexStore.ME.equals(id);
            button.setTooltip(Tooltip.create(label));
        }
        if (pages > 1 && room >= rows * 15 + 14) {
            int y = startY + rows * 15;
            addRenderableWidget(BookTheme.iconButton(UiIcon.LEFT, () -> { namesPage--; rebuildWidgets(); },
                    new BookLayout.Rect(area.x(), y, 16, 14))).active = namesPage > 0;
            addRenderableWidget(BookTheme.iconButton(UiIcon.RIGHT, () -> { namesPage++; rebuildWidgets(); },
                    new BookLayout.Rect(area.right() - 16, y, 16, 14))).active = namesPage + 1 < pages;
        }
    }

    private static int detailsHeight(BookLayout.Rect area) {
        return area.height() < 113 ? 34 : 57;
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

    private com.playerdex.data.DexEntry portraitEntry() {
        if (shots.isEmpty()) return null;
        var shot = shots.get(index);
        var id = player == null ? shot.metadata().mainSubject() : player;
        var entry = dex.get(id);
        return DexStore.ME.equals(id) || entry == null || !entry.photos().contains(shot.filename()) ? null : entry;
    }

    private void setPortrait() {
        synchronized (dex) {
            var entry = portraitEntry();
            if (entry == null) return;
            dex.put(entry.withFeaturedPhoto(shots.get(index).filename()));
        }
        message = Component.translatable("playerdex.photo.portrait_saved");
        LocalFiles.submit(dex::save);
        rebuildWidgets();
    }

    void confirmDelete() {
        if (shots.isEmpty()) return;
        var shot = shots.get(index);
        minecraft.setScreenAndShow(new SafeConfirmation(this, confirmed -> {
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
                ? "playerdex.gallery.delete_capture" : "playerdex.ui.this_removes_the_photo_from_this_gallery"),
                Component.translatable("playerdex.ui.delete")));
    }

    private List<String> subjectNames() {
        if (shots.isEmpty()) return List.of();
        return shots.get(index).metadata().subjects().stream().map(dex::get)
                .map(entry -> entry == null ? "" : entry.username()).toList();
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        return com.playerdex.PlayerDexClient.closeBook(this, event) || super.keyPressed(event);
    }

    @Override public void tick() {
        if (revision != dex.collectionRevision()) {
            // Most changes are other players walking by. Rebuilding for those would drop keyboard focus.
            var before = shots;
            var names = subjectNames();
            reload();
            if (!before.equals(shots) || !names.equals(subjectNames())) rebuildWidgets();
        }
        if (++fileCheckTicks < 20 || checkingFile || shots.isEmpty()) return;
        fileCheckTicks = 0;
        var shot = shots.get(index);
        var path = photos.path(shot.owner(), shot.filename());
        checkingFile = true;
        // An open viewer can outlive a file removed outside Minecraft. Probe it off the render thread.
        java.util.concurrent.CompletableFuture.supplyAsync(() -> java.nio.file.Files.isRegularFile(path))
                .whenComplete((exists, failure) -> minecraft.execute(() -> {
                    checkingFile = false;
                    if (minecraft.gui.screen() != this || !shot.key().equals(selectedKey) || failure != null) return;
                    String next = Boolean.TRUE.equals(exists) ? null : shot.key();
                    if (!Objects.equals(missingFile, next)) {
                        missingFile = next;
                        textures.close();
                    }
                }));
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        BookTheme.book(g, layout);
        var left = layout.left();
        var right = layout.right();
        TextFit.draw(g, font, title, left.line(left.y(), 12), false, BookTheme.INK, x, y);
        TextFit.draw(g, font, Component.translatable("playerdex.gallery.details"), right.line(right.y(), 12), false, BookTheme.INK, x, y);
        if (shots.isEmpty()) {
            TextFit.draw(g, font, Component.translatable("playerdex.ui.no_photos_yet"), layout.body(false).line(left.y() + 25, 12),
                    true, BookTheme.INK, x, y);
        } else {
            var shot = shots.get(index);
            var image = layout.body(false).after(3);
            boolean missing = shot.key().equals(missingFile);
            if (missing || !textures.draw(g, shot.owner(), shot.filename(), image.x(), image.y(), image.width(), image.height() - 20, true)) {
                TextFit.draw(g, font, Component.translatable(missing || textures.failed(shot.owner(), shot.filename())
                        ? "playerdex.gallery.cleanup" : "playerdex.photo.loading"), image.line(image.y() + 13, 12), true, BookTheme.MUTED, x, y);
            }
            drawDetails(g, shot, x, y);
        }
        super.extractRenderState(g, x, y, delta);
    }

    private void drawDetails(GuiGraphicsExtractor g, SavedPhoto shot, int mouseX, int mouseY) {
        var area = layout.body(true);
        var photo = shot.metadata();
        var zoom = String.format(com.playerdex.UiText.locale(), "%.1f×", photo.zoom());
        var quality = photo.quality() == null ? Component.translatable("playerdex.gallery.quality_unknown").getString() : photo.quality().label();
        boolean compact = detailsHeight(area) == 34;
        int y = area.y();
        var lines = compact ? List.of(
                TimeText.relative(photo.timestamp()),
                Component.translatable("playerdex.gallery.photo_settings", zoom, photo.aspect().label(), quality)
        ) : List.of(
                TimeText.relative(photo.timestamp()),
                Component.translatable("playerdex.gallery.detail_zoom", zoom),
                Component.translatable("playerdex.gallery.detail_aspect", photo.aspect().label()),
                photo.look() == com.playerdex.data.PhotoLook.NATURAL ? Component.translatable("playerdex.gallery.detail_quality", quality)
                        : Component.translatable("playerdex.gallery.detail_quality_look", quality, photo.look().label())
        );
        TimeText.tooltip(g, font, area.line(y, 11), mouseX, mouseY, photo.timestamp());
        for (var line : lines) {
            TextFit.draw(g, font, line, area.line(y, 11), false, BookTheme.MUTED, mouseX, mouseY);
            y += 11;
        }
        TextFit.draw(g, font, Component.translatable("playerdex.gallery.subject_list",
                com.playerdex.UiText.number(photo.subjects().size())), area.line(y, 10), false, BookTheme.INK, mouseX, mouseY);
        if (!message.getString().isEmpty()) TextFit.draw(g, font, message, area.line(area.bottom() - 59, 10),
                true, BookTheme.MUTED, mouseX, mouseY);
        int nav = Math.min(22, area.width() / 4 + 2);
        TextFit.draw(g, font, Component.translatable("playerdex.ui.page_count", com.playerdex.UiText.number(index + 1),
                com.playerdex.UiText.number(shots.size())), new BookLayout.Rect(area.x() + nav, area.bottom() - 14,
                area.width() - nav * 2, 14), true, BookTheme.MUTED, mouseX, mouseY);
    }

    @Override public void onClose() { minecraft.setScreenAndShow(parent); }
    @Override public void removed() { textures.close(); }
    @Override public boolean isPauseScreen() { return false; }
}

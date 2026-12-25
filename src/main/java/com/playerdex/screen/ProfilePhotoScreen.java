package com.playerdex.screen;

import com.playerdex.UiText;
import com.playerdex.data.DexStore;
import com.playerdex.data.PhotoStore;
import com.playerdex.screen.BookLayout.Rect;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

final class ProfilePhotoScreen extends Screen {
    private final ProfileScreen profile;
    private final DexStore dex;
    private final List<PhotoStore.SavedPhoto> photos;
    private final PhotoTextures textures;
    private final List<PhotoCell> cells = new ArrayList<>();
    private BookLayout layout;
    private Button previous, next;
    private int page;

    ProfilePhotoScreen(ProfileScreen profile, DexStore dex, PhotoStore store, List<PhotoStore.SavedPhoto> photos) {
        super(Component.translatable("playerdex.profile.change_photo"));
        this.profile = profile;
        this.dex = dex;
        this.photos = photos;
        textures = new PhotoTextures(store);
    }

    static List<PhotoStore.SavedPhoto> personal(List<PhotoStore.SavedPhoto> photos, UUID local) {
        return photos.stream().filter(photo -> selfie(photo) || photo.metadata().subjects().contains(local))
                .sorted(Comparator.comparing((PhotoStore.SavedPhoto photo) -> !selfie(photo))
                        .thenComparing(Comparator.comparingLong((PhotoStore.SavedPhoto photo) -> photo.metadata().timestamp()).reversed()))
                .toList();
    }

    private static boolean selfie(PhotoStore.SavedPhoto photo) {
        return photo.owner().equals(DexStore.ME) || photo.metadata().subjects().contains(DexStore.ME);
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        return com.playerdex.PlayerDexClient.closeBook(this, event) || super.keyPressed(event);
    }

    @Override protected void init() {
        layout = BookLayout.fit(width, height);
        cells.clear();
        for (boolean right : new boolean[]{false, true}) {
            for (var area : GlobalGalleryScreen.grid(layout.body(right))) cells.add(addRenderableWidget(new PhotoCell(area)));
        }
        var foot = layout.right();
        int y = foot.bottom() - 14;
        previous = addRenderableWidget(BookTheme.iconButton(UiIcon.LEFT, () -> move(-1), new BookLayout.Rect(foot.x(), y, 16, 14)));
        next = addRenderableWidget(BookTheme.iconButton(UiIcon.RIGHT, () -> move(1), new BookLayout.Rect(foot.right() - 16, y, 16, 14)));
        var back = layout.left().line(layout.left().bottom() - 14, 14).column(0, 2, 3);
        addRenderableWidget(BookTheme.button(Component.translatable("gui.back"), ignored -> onClose(), back.x(), back.y(), back.width(), back.height()));
        var clear = layout.left().line(layout.left().bottom() - 14, 14).column(1, 2, 3);
        addRenderableWidget(BookTheme.button(Component.translatable("playerdex.profile.clear_photo"), ignored -> select(null),
                clear.x(), clear.y(), clear.width(), clear.height())).active = !"".equals(dex.profile().featuredPhoto());
        move(0);
    }

    private int pages() { return Math.max(1, Math.ceilDiv(photos.size(), Math.max(1, cells.size()))); }

    private void move(int step) {
        page = Math.clamp(page + step, 0, pages() - 1);
        for (int i = 0; i < cells.size(); i++) {
            int at = page * cells.size() + i;
            cells.get(i).set(at < photos.size() ? photos.get(at) : null);
        }
        previous.active = page > 0;
        next.active = page + 1 < pages();
    }

    private void select(PhotoStore.SavedPhoto photo) {
        dex.updateProfile(card -> card.withPhoto(photo == null ? "" : photo.key()));
        onClose();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        BookTheme.book(g, layout);
        var left = layout.left();
        var right = layout.right();
        TextFit.draw(g, font, title, left.line(left.y(), 12), false, BookTheme.INK, x, y);
        if (photos.isEmpty()) {
            var area = layout.body(false);
            for (var line : font.split(Component.translatable("playerdex.profile.no_personal_photos",
                    com.playerdex.PlayerDexClient.cameraKeyName(), minecraft.options.keyTogglePerspective.getTranslatedKeyMessage()), Math.max(1, area.width()))) {
                g.text(font, line, area.x(), area.y() + 2, BookTheme.MUTED, false);
                area = area.after(11);
            }
        }
        TextFit.draw(g, font, Component.translatable("playerdex.ui.page_count", UiText.number(page + 1), UiText.number(pages())),
                new Rect(right.x() + 18, right.bottom() - 14, right.width() - 36, 14), true, BookTheme.MUTED, x, y);
        super.extractRenderState(g, x, y, delta);
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.setScreenAndShow(profile); }
    @Override public void removed() { textures.close(); }

    private final class PhotoCell extends Button {
        private PhotoStore.SavedPhoto photo;
        PhotoCell(Rect area) { super(area.x(), area.y(), area.width(), area.height(), Component.empty(), ignored -> {}, DEFAULT_NARRATION); }
        void set(PhotoStore.SavedPhoto shot) {
            photo = shot;
            active = visible = shot != null;
            if (shot == null) return;
            var label = Component.translatable(selfie(shot) ? "playerdex.profile.selfie_label" : "playerdex.profile.group_label");
            setMessage(label);
            setTooltip(Tooltip.create(Component.translatable("playerdex.profile.photo_label_time",
                    label, TimeText.exact(shot.metadata().timestamp()))));
        }
        @Override public void onPress(InputWithModifiers input) { if (photo != null) select(photo); }
        @Override protected void extractContents(GuiGraphicsExtractor g, int x, int y, float delta) {
            PlayerDexArt.panel(g, isHoveredOrFocused() ? BookTheme.CARD_SELECTED : BookTheme.CARD,
                    getX(), getY(), getWidth(), getHeight());
            int imageH = getHeight() - 17;
            if (imageH >= 5 && getWidth() > 6) textures.thumbnail(g, photo, getX() + 3, getY() + 3, getWidth() - 6, imageH);
            TextFit.draw(g, font, getMessage(), new Rect(getX() + 2, getY() + getHeight() - 13, getWidth() - 4, 12),
                    true, BookTheme.INK, x, y);
        }
    }
}

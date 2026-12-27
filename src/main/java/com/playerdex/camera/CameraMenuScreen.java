package com.playerdex.camera;

import com.playerdex.DexControls;
import com.playerdex.UiText;
import com.playerdex.data.CameraPreferences.Option;
import com.playerdex.data.CameraSettings;
import com.playerdex.data.DexStore;
import com.playerdex.screen.PlayerDexArt;
import com.playerdex.screen.UiIcon;
import com.playerdex.screen.TextFit;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public final class CameraMenuScreen extends Screen {
    private int step;
    private float textScale;
    private static final int PANEL_MAX = 246;
    private static final int INK = 0xFFD3F4E9;
    private final PlayerCamera camera;
    private final DexStore dex;
    private final DexControls controls;
    private final Screen parent;
    private final List<Note> notes = new ArrayList<>();
    private Page page = Page.Photo;
    private Component status = Component.empty();
    private int scroll;
    private int limit;
    private int panelX, panelY, panelWidth, panelHeight;

    CameraMenuScreen(PlayerCamera camera, DexStore dex, DexControls controls) {
        this(camera, dex, controls, null);
    }

    public CameraMenuScreen(PlayerCamera camera, DexStore dex, DexControls controls, Screen parent) {
        super(Component.translatable("playerdex.ui.camera_menu"));
        this.camera = camera;
        this.dex = dex;
        this.controls = controls;
        this.parent = parent;
    }

    public static CameraMenuScreen tourPage(PlayerCamera camera, DexStore dex, DexControls controls, Page page) {
        var menu = new CameraMenuScreen(camera, dex, controls);
        menu.page = page;
        return menu;
    }

    static int panelWidth(int width, boolean live) {
        return Math.max(64, Math.min(PANEL_MAX, live ? width / 2 - 12 : width - 20));
    }

    int previewStart(int width) {
        return camera == null ? 0 : Math.min(width - 24, panelWidth(width, true) + 12);
    }

    @Override protected void init() {
        notes.clear();
        step = menuStep(height, settings().preferences().uiScale());
        textScale = Math.min(menuScale(settings().preferences().uiScale()), step / 15f);
        panelWidth = panelWidth(width, camera != null);
        panelX = camera == null ? (width - panelWidth) / 2 : 6;
        var items = rows();
        int visible = Math.clamp((height - 3 * step - 17) / step, 1, Math.max(1, items.size()));
        panelHeight = 3 * step + 8 + visible * step;
        panelY = Math.max(3, (height - panelHeight) / 2);
        limit = Math.max(0, items.size() - visible);
        scroll = Math.clamp(scroll, 0, limit);
        addTabs();

        int rowY = panelY + 2 * step + 6;
        for (int i = scroll; i < Math.min(scroll + visible, items.size()); i++) {
            var row = items.get(i);
            if (row.style()) {
                style("playerdex.ui.full_body", "camera_body", 0, rowY);
                style("playerdex.ui.compact", "compact", 1, rowY);
                style("playerdex.ui.minimal", "minimal", 2, rowY);
            } else if (row.action() == null) {
                notes.add(new Note(row.label(), rowY));
            } else {
                button(row.label(), panelX + 5, rowY, panelWidth - 10, row.action(), row.tip());
            }
            rowY += step;
        }
        int foot = panelY + panelHeight - step - 3;
        button(Component.translatable("gui.done"), panelX + panelWidth - 42, foot, 37,
                this::onClose, Component.translatable("playerdex.ui.close_this_menu"));
        if (limit > 0) {
            arrow(UiIcon.UP, panelX + 5, foot, 17, () -> scroll--,
                    Component.translatable("playerdex.ui.previous_settings")).active = scroll > 0;
            arrow(UiIcon.DOWN, panelX + 24, foot, 17, () -> scroll++,
                    Component.translatable("playerdex.ui.more_settings")).active = scroll < limit;
        }
    }

    private void addTabs() {
        var pages = Page.values();
        int available = panelWidth - 10;
        int[] widths = new int[pages.length];
        int wanted = 0;
        for (var tab : pages) {
            int w = Math.round(textScale * font.width(Component.translatable("playerdex.camera.page." + tab.name()))) + 6;
            widths[tab.ordinal()] = w;
            wanted += w;
        }
        int at = panelX + 5;
        int leftover = available - wanted;
        for (var tab : pages) {
            int i = tab.ordinal();
            int w = leftover >= 0
                    ? widths[i] + (leftover * (i + 1) / pages.length - leftover * i / pages.length)
                    : available * (i + 1) / pages.length - available * i / pages.length;
            var label = Component.translatable("playerdex.camera.page." + tab.name());
            var button = (MenuButton) button(label, at, panelY + step + 4, w - 1,
                    () -> { page = tab; scroll = 0; status = Component.empty(); }, label);
            if (leftover < 0 && tab == Page.Camera) button.shortName = Component.translatable("playerdex.camera.page.short_camera");
            if (leftover < 0 && tab == Page.Subjects) button.shortName = Component.translatable("playerdex.camera.page.short_subjects");
            button.active = tab != page;
            at += w;
        }
    }

    private List<Row> rows() {
        var rows = new ArrayList<Row>();
        var settings = settings();
        switch (page) {
            case Photo -> {
                rows.add(option(Option.ASPECT, true));
                rows.add(option(Option.LOOK, false));
                rows.add(option(Option.TIMER, false));
                rows.add(option(Option.QUALITY, true));
                rows.add(option(Option.FLASH, false));
                rows.add(toggle("playerdex.ui.shutter_sound", settings.shutterSound(), () -> capture(0)));
                rows.add(new Row(Component.translatable("playerdex.ui.view_last_photo"), () -> {
                    if (camera != null) {
                        onClose();
                        camera.perform(minecraft, CameraAction.PLAYBACK);
                    } else {
                        var photo = new com.playerdex.data.PhotoStore(dex.folder().resolve("photos"), dex).latest();
                        if (photo != null) com.playerdex.PlayerDexClient.showPhoto(minecraft, photo);
                        else status = Component.translatable("playerdex.camera.no_saved_photo");
                    }
                }, Component.translatable("playerdex.ui.open_the_latest_local_photo_in_playback"), false));
            }
            case Camera -> {
                rows.add(new Row(Component.empty(), null, null, true));
                rows.add(option(Option.GRID, false));
                if (settings.viewfinderStyle().equals("compact")) rows.add(option(Option.COMPACT_SIZE, false));
            }
            case Scene -> {
                rows.add(option(Option.NAMETAGS, false));
                rows.add(note("playerdex.camera.nametag_note"));
                if (camera != null) rows.add(toggle("playerdex.ui.selfie", camera.isSelfie(minecraft), () -> camera.toggleSelfie(minecraft)));
                if (camera == null) rows.add(note("playerdex.camera.selfie_live"));
                rows.add(toggle("playerdex.ui.playerdex_zoom", settings.zoomEnabled(),
                        () -> dex.updateViewfinder(!settings().zoomEnabled(), null, null, null)));
                if (!CameraSettings.DEFAULT.zoomEnabled()) rows.add(note("playerdex.ui.external_zoom_mod_detected"));
            }
            case Subjects -> {
                rows.add(value(Option.MARKERS.title(), settings.preferences().label(Option.MARKERS), this::cycleMarkers, null));
                rows.add(option(Option.MAIN_ONLY, false));
                rows.add(option(Option.MARKER_NAMES, false));
                rows.add(value(UiText.get("playerdex.ui.max_subjects"), UiText.number(settings.maxSubjects()), () -> capture(3), Component.translatable("playerdex.ui.max_subjects_tip")));
                rows.add(value(UiText.get("playerdex.ui.minimum_size_suffix"), UiText.number(settings.preferences().minimumSubjectPercent()) + "%",
                        () -> {
                            var pref = settings().preferences();
                            int current = pref.minimumSubjectPercent();
                            dex.updateCameraPreferences(pref.withMinimum(current >= 50 ? 0 : current + 1 + (current % 2 == 0 ? 1 : 0)));
                        }, Component.translatable("playerdex.ui.minimum_projected_fraction_of_frame_height_for_photo_credit")));
                rows.add(value(UiText.get("playerdex.ui.photo_distance"), UiText.get("playerdex.value.blocks", UiText.number(settings.maxPhotoDistance())),
                        () -> {
                            var s = settings();
                            dex.updateCameraSettings(s.withLimits(nextDistance(s.maxPhotoDistance()), s.maxPhotosPerPlayer(), s.savedMessage()));
                        }, Component.translatable("playerdex.ui.photo_distance_tip")));
            }
            case More -> {
                rows.add(toggle("playerdex.ui.freeze_frame", settings.freezeFrame(), () -> capture(1), "playerdex.ui.freeze_frame_tip"));
                rows.add(toggle("playerdex.ui.develop_preview", settings.developPreview(), () -> capture(2), "playerdex.ui.develop_preview_tip"));
                rows.add(toggle("playerdex.ui.saved_message", settings.savedMessage(), () -> {
                    var s = settings();
                    dex.updateCameraSettings(s.withLimits(s.maxPhotoDistance(), s.maxPhotosPerPlayer(), !s.savedMessage()));
                }));
                rows.add(value(UiText.get("playerdex.ui.max_zoom"), settings.maxZoom() + "×", () -> capture(4), null));
                rows.add(toggle("playerdex.ui.scale_sensitivity", settings.scaleSensitivity(),
                        () -> dex.updateViewfinder(null, !settings().scaleSensitivity(), null, null)));
                rows.add(option(Option.SCALE, false));
                rows.add(option(Option.DIMMING, false));
                rows.add(option(Option.HOOKS, false));
            }
        }
        return rows;
    }

    static int nextDistance(int current) {
        for (int blocks : new int[]{8, 16, 24, 32, 48, 64}) if (blocks > current) return blocks;
        return 8;
    }

    private void cycleMarkers() {
        var preferences = settings().preferences();
        String next = switch (preferences.get(Option.MARKERS)) {
            case "brackets" -> "dot";
            case "dot" -> "name_only";
            case "name_only" -> "off";
            default -> "brackets";
        };
        dex.updateCameraPreferences(preferences.with(Option.MARKERS, next));
    }

    private void style(String key, String style, int index, int y) {
        int w = (panelWidth - 10) / 3;
        var label = Component.translatable(key);
        var card = (MenuButton) button(label, panelX + 5 + index * w, y, w - 2,
                () -> dex.updateCameraPreferences(settings().preferences().with(Option.STYLE, style)), label);
        card.styleIcon = index;
        card.active = !settings().viewfinderStyle().equals(style);
    }

    private CameraSettings settings() { return dex.cameraSettings(); }

    private void capture(int field) {
        var s = settings();
        dex.updateCameraSettings(s.withCapture(s.shutterSound() ^ (field == 0), s.freezeFrame() ^ (field == 1),
                s.developPreview() ^ (field == 2), field == 3 ? s.maxSubjects() % 12 + 1 : s.maxSubjects(),
                field == 4 ? (s.maxZoom() >= 8 ? 1 : Math.min(8, s.maxZoom() + 1)) : s.maxZoom()));
    }

    private Row option(Option option, boolean advanced) {
        var pref = settings().preferences();
        Component tip = switch (option) {
            case QUALITY -> Component.literal(pref.quality().estimate());
            case LOOK -> Component.translatable("playerdex.ui.look_tip");
            case TIMER -> Component.translatable("playerdex.ui.timer_tip");
            case HOOKS -> Component.translatable("playerdex.ui.camera_enabled_tip");
            case MARKER_NAMES -> Component.translatable("playerdex.ui.other_marker_names_tip");
            case MAIN_ONLY -> Component.translatable("playerdex.ui.main_marker_only_tip");
            case DIMMING -> Component.translatable("playerdex.ui.viewfinder_dimming_tip");
            default -> null;
        };
        return value(option.title(), pref.label(option),
                () -> dex.updateCameraPreferences(settings().preferences().cycle(option, advanced)), tip);
    }

    private static Row toggle(String key, boolean enabled, Runnable action) {
        return value(UiText.get(key), UiText.get(enabled ? "playerdex.ui.on_suffix" : "playerdex.ui.off_suffix"), action, null);
    }
    private static Row toggle(String key, boolean enabled, Runnable action, String tip) {
        return value(UiText.get(key), UiText.get(enabled ? "playerdex.ui.on_suffix" : "playerdex.ui.off_suffix"), action, Component.translatable(tip));
    }
    private static Row value(String label, String value, Runnable action, Component tip) {
        return new Row(Component.translatable("playerdex.settings.value", label, value), action, tip, false);
    }
    private static Row note(String key) { return new Row(Component.translatable(key), null, null, false); }

    private Button arrow(UiIcon mark, int x, int y, int width, Runnable change, Component tip) {
        var button = (MenuButton) button(mark.controlLabel(), x, y, width, change, tip);
        button.arrow = mark;
        return button;
    }

    private Button button(Component label, int x, int y, int width, Runnable change, Component tip) {
        var button = new MenuButton(label, x, y, width, ignored -> {
            change.run();
            if (minecraft.gui.screen() == this) rebuildWidgets();
        });
        button.setTooltip(Tooltip.create(tip == null ? label : tip));
        return addRenderableWidget(button);
    }

    private final class MenuButton extends Button {
        private int styleIcon = -1;
        private UiIcon arrow;
        private Component shortName;
        MenuButton(Component label, int x, int y, int width, OnPress press) {
            super(x, y, width, step - 2, label, press, DEFAULT_NARRATION);
        }
        @Override protected void extractContents(GuiGraphicsExtractor g, int x, int y, float delta) {
            g.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), isHoveredOrFocused() ? 0xFF355058 : 0xFF27383F);
            if (!active) g.outline(getX(), getY(), getWidth(), getHeight(), 0xFF6DC6B1);
            if (arrow != null) {
                int size = Math.min(9, getHeight() - 2);
                arrow.draw(g, getX() + (getWidth() - size) / 2, getY() + (getHeight() - size) / 2, size, INK);
                return;
            }
            String label = (shortName == null ? getMessage() : shortName).getString();
            int icon = styleIcon >= 0 && getWidth() >= Math.round(font.width(label) * textScale) + 21 ? 14 : 0;
            if (icon > 0) {
                int xx = getX() + 3, yy = getY() + 4;
                if (styleIcon == 0) g.blit(PlayerDexArt.CAMERA_BACK, xx, yy - 1, xx + 11, yy + 7, 0, 1, 0, 1);
                else g.outline(xx, yy, 10, 6, styleIcon == 1 ? INK : 0x89D3F4E9);
            }
            String shortLabel = cut(label, getWidth() - 4 - icon);
            int textWidth = Math.round(textScale * font.width(shortLabel));
            scaledText(g, shortLabel, getX() + icon + (getWidth() - icon - textWidth) / 2,
                    getY() + (getHeight() - Math.round(textScale * font.lineHeight)) / 2);
            if (!shortLabel.equals(label) && isHoveredOrFocused()) g.setTooltipForNextFrame(getMessage(), x, y);
        }
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        int right = panelX + panelWidth;
        int bottom = panelY + panelHeight;
        g.fill(panelX, panelY, right, bottom, 0xFF171C20);
        g.outline(panelX + 1, panelY + 1, panelWidth - 2, panelHeight - 2, 0xFF4E565E);
        g.fill(panelX + 4, panelY + 4, right - 4, bottom - 4, 0xFF2C3138);
        g.fill(panelX + 4, panelY + 4, right - 4, panelY + 5, 0xFF58616A);
        for (int fastenerX : new int[]{panelX + 8, right - 9}) {
            g.fill(fastenerX - 2, panelY + 7, fastenerX + 2, panelY + 11, 0xFF13191D);
            g.fill(fastenerX - 1, panelY + 8, fastenerX + 1, panelY + 10, 0xFF697179);
        }
        PlayerDexArt.panel(g, PlayerDexArt.CAMERA_LCD, panelX + 13, panelY + 4, panelWidth - 26, step - 1);
        String heading = cut(status.getString().isEmpty() ? title.getString() : status.getString(), panelWidth - 34);
        scaledText(g, heading, panelX + 17, panelY + 4 + (step - Math.round(textScale * font.lineHeight)) / 2);
        for (var note : notes) {
            String text = note.message().getString();
            var shortText = cut(text, panelWidth - 12);
            scaledText(g, shortText, panelX + 6, note.y() + 3);
            if (!shortText.equals(text) && x >= panelX && x < right && y >= note.y() && y < note.y() + step)
                g.setTooltipForNextFrame(note.message(), x, y);
        }
        super.extractRenderState(g, x, y, delta);
    }

    static int menuStep(int height, int requested) {
        return Math.clamp(Math.round(15 * menuScale(requested)), 14, Math.max(14, (height - 12) / 4));
    }

    static float menuScale(int requested) {
        return requested == 0 ? 1.15f : Math.clamp(0.9f + requested * 0.15f, 1f, 1.65f);
    }

    private String cut(String label, int available) {
        return TextFit.ellipsis(font, label, (int) (Math.max(0, available) / textScale));
    }

    private void scaledText(GuiGraphicsExtractor g, String label, int x, int y) {
        g.pose().pushMatrix().translate(x, y).scale(textScale);
        g.text(font, label, 0, 0, INK, false);
        g.pose().popMatrix();
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical != 0 && x >= panelX && x < panelX + panelWidth && limit > 0) {
            scroll = Math.clamp(scroll + (vertical < 0 ? 1 : -1), 0, limit);
            rebuildWidgets();
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() {
        minecraft.setScreenAndShow(parent);
        if (camera != null) camera.menuClosed(minecraft);
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if (camera != null && controls.book().matches(event)) {
            com.playerdex.PlayerDexClient.showBook(minecraft);
            return true;
        }
        if (controls.actions().get(CameraAction.MENU).matches(event)) { onClose(); return true; }
        return super.keyPressed(event);
    }

    public enum Page { Photo, Camera, Scene, Subjects, More }
    private record Row(Component label, Runnable action, Component tip, boolean style) {}
    private record Note(Component message, int y) {}
}

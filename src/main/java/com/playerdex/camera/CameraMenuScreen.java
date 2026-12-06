package com.playerdex.camera;

import com.playerdex.DexControls;
import com.playerdex.data.CameraPreferences.Option;
import com.playerdex.data.CameraSettings;
import com.playerdex.data.DexStore;
import com.playerdex.screen.PlayerDexArt;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

public final class CameraMenuScreen extends Screen {
    private final PlayerCamera camera;
    private final DexStore dex;
    private final DexControls controls;
    private final Screen parent;
    private boolean advanced;
    private Page page = Page.Photo;
    private int scroll, row, panel, step;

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

    @Override protected void init() {
        panel = Math.min(224, width - 12);
        step = 16 + Math.min(4, settings().preferences().uiScale());
        int tabWidth = (panel - 6) / Page.values().length;
        for (var tab : Page.values()) {
            String label = com.playerdex.UiText.get("playerdex.camera.page." + tab.name());
            button(label, 9 + tab.ordinal() * tabWidth, 23, tabWidth - 1,
                    () -> { page = tab; scroll = 0; }, com.playerdex.UiText.get("playerdex.ui.open") + label).active = tab != page;
        }
        row = 43 - scroll * step;
        switch (page) {
            case Photo -> {
                for (var option : page.options) option(option);
                item(com.playerdex.UiText.get("playerdex.ui.shutter_sound"), on(settings().shutterSound()), () -> capture(0), com.playerdex.UiText.get("playerdex.ui.play_the_shutter_sound"));
                item(com.playerdex.UiText.get("playerdex.ui.freeze_frame"), on(settings().freezeFrame()), () -> capture(1), com.playerdex.UiText.get("playerdex.ui.briefly_hold_the_captured_frame"));
                item(com.playerdex.UiText.get("playerdex.ui.develop_preview"), on(settings().developPreview()), () -> capture(2), com.playerdex.UiText.get("playerdex.ui.animate_the_developing_photo"));
                item(com.playerdex.UiText.get("playerdex.ui.max_subjects"), settings().maxSubjects().toString(), () -> capture(3), com.playerdex.UiText.get("playerdex.ui.maximum_credits_per_photo"));
                if (camera != null) item(com.playerdex.UiText.get("playerdex.ui.view_last_photo"), "", () -> {
                    onClose();
                    camera.perform(minecraft, CameraAction.PLAYBACK);
                }, com.playerdex.UiText.get("playerdex.ui.open_the_latest_local_photo_in_playback"));
            }
            case Camera -> {
                if (row >= 43 && row + 31 < height - 28) {
                    styleCard(com.playerdex.UiText.get("playerdex.ui.full_body"), "camera_body", 0);
                    styleCard(com.playerdex.UiText.get("playerdex.ui.compact"), "compact", 1);
                    styleCard(com.playerdex.UiText.get("playerdex.ui.minimal"), "minimal", 2);
                }
                row += 32;
                for (var option : page.options) option(option);
            }
            case Subjects -> {
                for (var option : page.options) option(option);
                item(com.playerdex.UiText.get("playerdex.ui.advanced"), advanced ? com.playerdex.UiText.get("playerdex.ui.open_suffix") : com.playerdex.UiText.get("playerdex.ui.closed"), () -> advanced = !advanced, com.playerdex.UiText.get("playerdex.ui.additional_camera_choices"));
                if (advanced) {
                    for (var option : new Option[]{Option.MARKERS, Option.QUALITY, Option.ASPECT})
                        item(option.title(), settings().preferences().label(option),
                                () -> dex.updateCameraPreferences(settings().preferences().cycle(option, true)), option.title());
                }
                if (row >= 43 && row + 15 < height - 27) {
                    String label = com.playerdex.UiText.get("playerdex.ui.minimum_size_suffix");
                    var slider = new net.minecraft.client.gui.components.AbstractSliderButton(11, row, panel - 10, 15,
                            Component.literal(label), settings().preferences().minimumSubjectPercent() / 50.0) {
                        @Override protected void updateMessage() {
                            setMessage(Component.literal(label + " · " + Math.round(value * 50) + "%"));
                        }
                        @Override protected void applyValue() {
                            dex.updateCameraPreferences(settings().preferences().withMinimum((int) Math.round(value * 50)));
                        }
                        @Override public void extractWidgetRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
                            PlayerDexArt.panel(g, PlayerDexArt.CAMERA_LCD, getX(), getY(), getWidth(), getHeight());
                            int edge = getX() + 3 + (int) ((getWidth() - 6) * value);
                            g.fill(getX() + 3, getY() + 12, edge, getY() + 14, 0xFF6DC6B1);
                            g.centeredText(font, getMessage(), getX() + getWidth() / 2, getY() + 3, 0xFFA2EAD8);
                        }
                    };
                    slider.setMessage(Component.literal(label + " · " + settings().preferences().minimumSubjectPercent() + "%"));
                    slider.setTooltip(Tooltip.create(Component.translatable("playerdex.ui.minimum_projected_fraction_of_frame_height_for_photo_credit")));
                    addRenderableWidget(slider);
                }
                row += step;
            }
            case Scene -> {
                option(Option.NAMETAGS);
                row += step;
                if (camera != null) item(com.playerdex.UiText.get("playerdex.ui.selfie"), on(camera.isSelfie(minecraft)), () -> camera.toggleSelfie(minecraft),
                        com.playerdex.UiText.get("playerdex.ui.use_vanilla_front_facing_third_person"));
                item(com.playerdex.UiText.get("playerdex.ui.playerdex_zoom"), on(settings().zoomEnabled()),
                        () -> dex.updateViewfinder(!settings().zoomEnabled(), null, null, null),
                        CameraSettings.DEFAULT.zoomEnabled() ? com.playerdex.UiText.get("playerdex.ui.use_the_built_in_zoom") : com.playerdex.UiText.get("playerdex.ui.external_zoom_mod_detected"));
                item(com.playerdex.UiText.get("playerdex.ui.max_zoom"), settings().maxZoom() + "×", () -> capture(4), com.playerdex.UiText.get("playerdex.ui.maximum_playerdex_magnification"));
                item(com.playerdex.UiText.get("playerdex.ui.scale_sensitivity"), on(settings().scaleSensitivity()),
                        () -> dex.updateViewfinder(null, !settings().scaleSensitivity(), null, null),
                        com.playerdex.UiText.get("playerdex.ui.reduce_mouse_sensitivity_while_zoomed"));
            }
            case Data -> item(com.playerdex.UiText.get("playerdex.ui.data_and_privacy"), "", () -> minecraft.setScreenAndShow(new com.playerdex.screen.DataScreen(this, dex)), com.playerdex.UiText.get("playerdex.ui.manage_local_data"));
            case Controls -> {
                item(com.playerdex.UiText.get("playerdex.ui.minecraft_controls"), "", () -> minecraft.setScreenAndShow(new ControlsScreen(this, minecraft.options)),
                        com.playerdex.UiText.get("playerdex.ui.open_vanilla_controls_to_rebind_the_keys"));
                for (var binding : controls.bindings()) {
                    item(Component.translatable(binding.getName()).getString(), binding.getTranslatedKeyMessage().getString(),
                            null, com.playerdex.UiText.get("playerdex.ui.change_this_binding_in_minecraft_controls"));
                }
            }
        }
        button(com.playerdex.UiText.get("playerdex.ui.done"), panel - 37, height - 22, 38, this::onClose, com.playerdex.UiText.get("playerdex.ui.close_this_menu"));
        if (page != Page.Controls) button(com.playerdex.UiText.get("playerdex.ui.reset_category"), 11, height - 22, 85, this::reset, com.playerdex.UiText.get("playerdex.ui.restore_this_category_s_defaults"));
        if (scroll > 0) button("↑", panel - 79, height - 22, 18, () -> scroll--, com.playerdex.UiText.get("playerdex.ui.previous_settings"));
        if (row > height - 27) button("↓", panel - 58, height - 22, 18, () -> scroll++, com.playerdex.UiText.get("playerdex.ui.more_settings"));
    }

    private void styleCard(String label, String style, int index) {
        int w = (panel - 10) / 3;
        var card = button(label, 11 + index * w, row + 15, w - 2,
                () -> dex.updateCameraPreferences(settings().preferences().with(Option.STYLE, style)),
                com.playerdex.UiText.get("playerdex.ui.preview") + label);
        card.active = !settings().viewfinderStyle().equals(style);
    }

    private void reset() {
        var s = settings();
        var defaults = CameraSettings.DEFAULT;
        var preferences = s.preferences();
        for (var option : page.options) preferences = preferences.with(option, defaults.preferences().get(option));
        if (page == Page.Camera) preferences = preferences.with(Option.STYLE, "camera_body");
        if (page == Page.Subjects) preferences = preferences.withMinimum(6);
        dex.updateCameraPreferences(preferences);
        if (page == Page.Photo) dex.updateCameraSettings(settings().withCapture(true, true, true, 3, s.maxZoom()));
        if (page == Page.Scene) {
            dex.resetCameraZoom();
            if (camera != null && camera.isSelfie(minecraft)) camera.toggleSelfie(minecraft);
        }
    }

    private CameraSettings settings() { return dex.cameraSettings(); }
    private static String on(boolean enabled) { return enabled ? com.playerdex.UiText.get("playerdex.ui.on_suffix") : com.playerdex.UiText.get("playerdex.ui.off_suffix"); }

    private void capture(int field) {
        var s = settings();
        dex.updateCameraSettings(s.withCapture(s.shutterSound() ^ (field == 0), s.freezeFrame() ^ (field == 1),
                s.developPreview() ^ (field == 2), field == 3 ? s.maxSubjects() % 12 + 1 : s.maxSubjects(),
                field == 4 ? (s.maxZoom() >= 8 ? 1 : Math.min(8, s.maxZoom() + 1)) : s.maxZoom()));
    }

    private void option(Option option) {
        item(option.title(), settings().preferences().label(option), () -> dex.cycleCameraOption(option),
                switch (option) {
                    case QUALITY -> settings().preferences().quality().estimate();
                    case NAMETAGS -> com.playerdex.UiText.get("playerdex.ui.only_affects_label_rendering_while_camera_mode_is_open");
                    case COMPACT_SIZE -> com.playerdex.UiText.get("playerdex.ui.compact_only_a_smaller_window_captures_fewer_source_pixels_at_1_photos_never_upscale");
                    default -> com.playerdex.UiText.get("playerdex.ui.change") + option.title();
                });
    }

    private void item(String label, String value, Runnable change, String tooltip) {
        if (row >= 43 && row + 15 < height - 27) {
            button(value.isEmpty() ? label : label + " · " + value, 11, row, panel - 10, change, tooltip);
        }
        row += step;
    }

    private Button button(String label, int x, int y, int width, Runnable change, String tooltip) {
        var button = new MenuButton(label, x, y, width, ignored -> {
            if (change != null) change.run();
            if (minecraft.gui.screen() == this) rebuildWidgets();
        });
        button.setTooltip(Tooltip.create(Component.literal(tooltip)));
        return addRenderableWidget(button);
    }

    private final class MenuButton extends Button {
        MenuButton(String label, int x, int y, int width, OnPress press) {
            super(x, y, width, 15, Component.literal(label), press, DEFAULT_NARRATION);
        }
        @Override protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            PlayerDexArt.panel(g, isHoveredOrFocused() ? PlayerDexArt.CAMERA_LCD : PlayerDexArt.CAMERA_CONTROL,
                    getX(), getY(), getWidth(), getHeight());
            if (!active) g.outline(getX(), getY(), getWidth(), getHeight(), 0xFF6DC6B1);
            String label = getMessage().getString();
            int textWidth = font.width(label);
            float scale = Math.min(1, (getWidth() - 4) / (float) Math.max(1, textWidth));
            var pose = g.pose();
            pose.pushMatrix().translate(getX() + getWidth() / 2f, getY() + (getHeight() - 8 * scale) / 2f).scale(scale);
            g.text(font, label, -textWidth / 2, 0, active ? 0xFFA2EAD8 : 0xFFFFFFFF, false);
            pose.popMatrix();
        }
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        PlayerDexArt.panel(g, PlayerDexArt.CAMERA_LCD, 6, 5, panel, height - 10);
        g.text(font, title, 14, 12, 0xFFA2EAD8, false);
        if (page == Page.Camera && scroll == 0 && height > 104) {
            int w = (panel - 10) / 3;
            g.blit(PlayerDexArt.CAMERA_BACK, 11 + w / 2 - 12, 41, 11 + w / 2 + 12, 56, 0, 1, 0, 1);
            g.outline(11 + w + w / 2 - 10, 44, 20, 12, 0xFFBCCBCC);
            g.outline(11 + w * 2 + w / 2 - 7, 45, 14, 10, 0x809FEADB);
        }
        if (page == Page.Scene && scroll <= 1) {
            int noteY = 46 + (1 - scroll) * step;
            if (noteY < height - 34) g.text(font, com.playerdex.UiText.get("playerdex.camera.nametag_note"),
                    13, noteY, 0xFFA2EAD8, false);
        }
        super.extractRenderState(g, x, y, delta);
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
        if (controls.actions().get(CameraAction.MENU).matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    private enum Page {
        Photo(Option.ASPECT, Option.QUALITY, Option.FLASH),
        Camera(Option.ASPECT, Option.GRID, Option.COMPACT_SIZE, Option.SCALE, Option.DIMMING),
        Subjects(Option.MARKERS, Option.MARKER_NAMES, Option.MAIN_ONLY),
        Scene(Option.NAMETAGS), Controls, Data;
        final Option[] options;
        Page(Option... options) { this.options = options; }
    }
}

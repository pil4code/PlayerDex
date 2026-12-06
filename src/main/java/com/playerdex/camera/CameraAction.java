package com.playerdex.camera;

import com.playerdex.data.CameraPreferences.Option;
import org.lwjgl.glfw.GLFW;

public enum CameraAction {
    ASPECT("playerdex.ui.format", "◇", GLFW.GLFW_KEY_R, Option.ASPECT),
    GRID("playerdex.ui.thirds_grid", "#", GLFW.GLFW_KEY_G, Option.GRID),
    FLASH("playerdex.ui.flash", "ϟ", GLFW.GLFW_KEY_U, Option.FLASH),
    STYLE("playerdex.ui.camera_style", "◉", GLFW.GLFW_KEY_B, Option.STYLE),
    SELFIE("playerdex.ui.selfie", "↻", GLFW.GLFW_KEY_V),
    NAMETAGS("playerdex.ui.hide_nametags", "Aa", GLFW.GLFW_KEY_N, Option.NAMETAGS),
    MARKERS("playerdex.ui.markers", "□", GLFW.GLFW_KEY_H, Option.MARKERS),
    PLAYBACK("playerdex.ui.playback", "▷", GLFW.GLFW_KEY_J),
    ZOOM_IN("playerdex.ui.zoom_in", "+", GLFW.GLFW_KEY_EQUAL),
    ZOOM_OUT("playerdex.ui.zoom_out", "−", GLFW.GLFW_KEY_MINUS),
    SHUTTER("playerdex.ui.shutter", "●", GLFW.GLFW_KEY_ENTER),
    MENU("playerdex.ui.camera_menu_suffix", "≡", GLFW.GLFW_KEY_O),
    QUALITY("playerdex.ui.photo_quality", "Q", GLFW.GLFW_KEY_KP_1, Option.QUALITY),
    SCALE("playerdex.ui.camera_scale", "×", GLFW.GLFW_KEY_KP_2, Option.SCALE),
    MARKER_NAMES("playerdex.ui.marker_names", "Aa", GLFW.GLFW_KEY_KP_3, Option.MARKER_NAMES),
    MAIN_ONLY("playerdex.ui.main_marker_only", "◎", GLFW.GLFW_KEY_KP_5, Option.MAIN_ONLY),
    DELETE("playerdex.ui.delete_photo", "×", GLFW.GLFW_KEY_DELETE),
    SHOW_IN_BOOK("playerdex.ui.show_in_book", "▤", GLFW.GLFW_KEY_BACKSLASH),
    COPY_IMAGE("playerdex.ui.copy_image", "▣", GLFW.GLFW_KEY_F7),
    SAVE_PNG("playerdex.ui.save_png", "↓", GLFW.GLFW_KEY_F8);

    private final String label;
    private final String icon;
    private final int defaultKey;
    private final Option option;

    CameraAction(String label, String icon, int defaultKey) {
        this(label, icon, defaultKey, null);
    }

    CameraAction(String label, String icon, int defaultKey, Option option) {
        this.label = label;
        this.icon = icon;
        this.defaultKey = defaultKey;
        this.option = option;
    }

    public String label() { return com.playerdex.UiText.get(label); }
    String icon() { return icon; }
    public int defaultKey() { return defaultKey; }
    public Option option() { return option; }
}

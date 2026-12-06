package com.playerdex;

import com.playerdex.camera.CameraAction;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Map;
import java.util.Locale;

public record DexControls(KeyMapping book, KeyMapping shutter, KeyMapping viewfinder,
                          KeyMapping zoomIn, KeyMapping zoomOut, KeyMapping cursor, KeyMapping pause, Map<CameraAction, KeyMapping> actions) {
    static DexControls register() {
        var category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("playerdex", "controls"));
        KeyMapping book = register("open", GLFW.GLFW_KEY_P, category);
        KeyMapping shutter = register("camera", GLFW.GLFW_KEY_ENTER, category);
        KeyMapping viewfinder = register("viewfinder", GLFW.GLFW_KEY_K, category);
        KeyMapping zoomIn = register("zoom_in", GLFW.GLFW_KEY_EQUAL, category);
        KeyMapping zoomOut = register("zoom_out", GLFW.GLFW_KEY_MINUS, category);
        KeyMapping cursor = register("free_cursor", GLFW.GLFW_KEY_LEFT_ALT, category);
        var actions = new EnumMap<CameraAction, KeyMapping>(CameraAction.class);
        for (var action : CameraAction.values()) {
            var key = switch (action) {
                case SHUTTER -> shutter;
                case ZOOM_IN -> zoomIn;
                case ZOOM_OUT -> zoomOut;
                default -> register("camera_" + action.name().toLowerCase(Locale.ROOT), action.defaultKey(), category);
            };
            actions.put(action, key);
        }
        return new DexControls(book, shutter, viewfinder, zoomIn, zoomOut, cursor, register("pause", GLFW.GLFW_KEY_UNKNOWN, category), Map.copyOf(actions));
    }

    private static KeyMapping register(String name, int key, KeyMapping.Category category) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.playerdex." + name, key, category));
    }

    public List<KeyMapping> bindings() {
        var bindings = new ArrayList<>(List.of(book, shutter, viewfinder, zoomIn, zoomOut, cursor, pause));
        for (var action : CameraAction.values()) {
            var key = actions.get(action);
            if (!bindings.contains(key)) {
                bindings.add(key);
            }
        }
        return bindings;
    }
}

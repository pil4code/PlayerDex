package com.playerdex;

import com.mojang.blaze3d.platform.InputConstants;
import com.playerdex.camera.CameraAction;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Map;
import java.util.Locale;

public record DexControls(KeyMapping book, KeyMapping shutter, KeyMapping viewfinder,
                          KeyMapping zoomIn, KeyMapping zoomOut, KeyMapping cursor, KeyMapping pause, Map<CameraAction, KeyMapping> actions) {
    public static final List<Integer> ESSENTIAL_DEFAULTS = List.of(InputConstants.KEY_J, InputConstants.KEY_Y,
            InputConstants.KEY_RETURN, InputConstants.UNKNOWN.getValue(), InputConstants.UNKNOWN.getValue(), InputConstants.KEY_RSHIFT);

    static DexControls register() {
        var category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("playerdex", "controls"));
        KeyMapping book = register("open", ESSENTIAL_DEFAULTS.get(0), category);
        KeyMapping shutter = register("camera", ESSENTIAL_DEFAULTS.get(2), category);
        KeyMapping viewfinder = register("viewfinder", ESSENTIAL_DEFAULTS.get(1), category);
        KeyMapping zoomIn = register("zoom_in", ESSENTIAL_DEFAULTS.get(3), category);
        KeyMapping zoomOut = register("zoom_out", ESSENTIAL_DEFAULTS.get(4), category);
        KeyMapping cursor = register("free_cursor", ESSENTIAL_DEFAULTS.get(5), category);
        var actions = new EnumMap<CameraAction, KeyMapping>(CameraAction.class);
        for (var action : CameraAction.values()) {
            if (action.buttonOnly()) continue;
            var key = switch (action) {
                case SHUTTER -> shutter;
                case ZOOM_IN -> zoomIn;
                case ZOOM_OUT -> zoomOut;
                default -> register("camera_" + action.name().toLowerCase(Locale.ROOT), InputConstants.UNKNOWN.getValue(), category);
            };
            actions.put(action, key);
        }
        return new DexControls(book, shutter, viewfinder, zoomIn, zoomOut, cursor, register("pause", InputConstants.UNKNOWN.getValue(), category), Map.copyOf(actions));
    }

    private static KeyMapping register(String name, int key, KeyMapping.Category category) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.playerdex." + name, key, category));
    }

    public List<KeyMapping> essential() {
        return List.of(book, viewfinder, shutter, zoomIn, zoomOut, cursor);
    }

    public List<KeyMapping> bindings() {
        var bindings = new ArrayList<>(List.of(book, shutter, viewfinder, zoomIn, zoomOut, cursor, pause));
        for (var action : CameraAction.values()) {
            var key = actions.get(action);
            if (key != null && !bindings.contains(key)) {
                bindings.add(key);
            }
        }
        return bindings;
    }
}

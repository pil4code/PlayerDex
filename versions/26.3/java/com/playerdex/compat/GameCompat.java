package com.playerdex.compat;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.lwjgl.sdl.SDLProperties;
import org.lwjgl.sdl.SDLVideo;

import java.nio.file.Path;
import java.util.List;

/** Minecraft 26.3 calls that other supported versions name differently. Every version folder has the same methods. */
public final class GameCompat {
    private GameCompat() {}

    public static boolean isKeyboard(InputConstants.Key key) { return key.getType() == InputConstants.Type.KEYBOARD; }

    public static boolean isKeyDown(Window window, InputConstants.Key key) { return InputConstants.isKeyDown(key.getValue()); }

    public static boolean isFullscreen(Window window) { return Minecraft.getInstance().options.fullscreen().get(); }

    /** The native handle that the Windows clipboard needs. */
    public static long win32Handle(Window window) {
        return SDLProperties.SDL_GetPointerProperty(SDLVideo.SDL_GetWindowProperties(window.handle()),
                SDLVideo.SDL_PROP_WINDOW_WIN32_HWND_POINTER, 0);
    }

    public static void openFolder(Path folder) { Blaze3D.openPath(folder); }

    public static void blitSmooth(GuiGraphicsExtractor g, AbstractTexture texture, int left, int top, int right, int bottom) {
        g.blit(texture.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), left, top, right, bottom, 0, 1, 0, 1);
    }

    public static void tooltip(GuiGraphicsExtractor g, Font font, List<ClientTooltipComponent> lines, int x, int y,
                               ClientTooltipPositioner positioner) {
        g.tooltip(font, lines, x, y, positioner, null, false);
    }
}

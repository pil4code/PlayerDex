package com.playerdex.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.PlayerSkin;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class BookPortrait {
    private static final Vector3f OFFSET = new Vector3f(0, 0.9f, 0);
    private final AvatarRenderState avatar = new AvatarRenderState();
    private final Quaternionf orientation = new Quaternionf();
    private final Quaternionf tilt = new Quaternionf();

    BookPortrait() {
        avatar.pose = Pose.STANDING;
        avatar.scale = 1;
        avatar.ageScale = 1;
        avatar.boundingBoxWidth = 0.6f;
        avatar.boundingBoxHeight = 1.8f;
        avatar.lightCoords = LightCoordsUtil.FULL_BRIGHT;
        avatar.showHat = true;
        avatar.showJacket = true;
        avatar.showLeftPants = true;
        avatar.showRightPants = true;
        avatar.showLeftSleeve = true;
        avatar.showRightSleeve = true;
    }

    void draw(GuiGraphicsExtractor graphics, PlayerSkin skin, int x, int y, int w, int h,
              int mouseX, int mouseY, boolean motion) {
        float lookX = motion ? (float) Math.atan((x + w / 2f - mouseX) / 55) : 0;
        float lookY = motion ? (float) Math.atan((y + h / 2f - mouseY) / 55) : 0;
        avatar.skin = skin;
        avatar.bodyRot = 180 + lookX * 22;
        avatar.yRot = lookX * 18;
        avatar.xRot = -lookY * 18;
        tilt.rotationX(lookY * 0.2f);
        orientation.rotationZ((float) Math.PI).mul(tilt);
        graphics.entity(avatar, Math.min((h - 6) / 1.9f, w * 0.75f), OFFSET, orientation, tilt, x, y, x + w, y + h);
    }
}

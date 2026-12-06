package com.playerdex.screen;

import com.mojang.blaze3d.platform.NativeImage;

import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.IIOImage;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

final class TourImages {
    private TourImages() {}

    static void write(NativeImage image, Path file, boolean lossless) throws IOException {
        if (lossless) {
            image.writeToFile(file);
            return;
        }
        var writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) throw new IOException("JPEG writer unavailable");
        var writer = writers.next();
        try (var stream = ImageIO.createImageOutputStream(file.toFile())) {
            var rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
            rgb.setRGB(0, 0, rgb.getWidth(), rgb.getHeight(), image.getPixels(), 0, rgb.getWidth());
            var params = writer.getDefaultWriteParam();
            params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            params.setCompressionQuality(.92f);
            writer.setOutput(stream);
            writer.write(null, new IIOImage(rgb, null, null), params);
        } finally { writer.dispose(); }
    }
}

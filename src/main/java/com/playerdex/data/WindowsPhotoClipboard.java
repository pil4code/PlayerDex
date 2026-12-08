package com.playerdex.data;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.BaseTSD.SIZE_T;
import com.sun.jna.win32.StdCallLibrary;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

final class WindowsPhotoClipboard {
    private static final int CF_DIB = 8;
    private static final int GMEM_MOVEABLE_ZEROED = 0x42;
    private static final int HEADER_BYTES = 40;

    private WindowsPhotoClipboard() {
    }

    static void copy(BufferedImage image, long nativeWindow) throws IOException {
        if (nativeWindow == 0) {
            throw new IOException("Minecraft's clipboard window is unavailable");
        }
        var memory = Kernel.INSTANCE;
        var clipboard = Clipboard.INSTANCE;
        int bytes = bitmapSize(image);
        Pointer block = memory.GlobalAlloc(GMEM_MOVEABLE_ZEROED, new SIZE_T(bytes));
        if (block == null) {
            throw new IOException("Could not allocate image clipboard storage");
        }
        boolean transferred = false;
        try {
            Pointer pixels = memory.GlobalLock(block);
            if (pixels == null) {
                throw new IOException("Could not access image clipboard storage");
            }
            try {
                writeBitmap(image, pixels.getByteBuffer(0, bytes));
            } finally {
                memory.GlobalUnlock(block);
            }

            if (!clipboard.OpenClipboard(new Pointer(nativeWindow))) {
                throw new IOException("The clipboard is busy");
            }
            try {
                if (!clipboard.EmptyClipboard() || clipboard.SetClipboardData(CF_DIB, block) == null) {
                    throw new IOException("Windows rejected the clipboard image");
                }
                // Windows owns the movable handle after SetClipboardData.
                transferred = true;
            } finally {
                clipboard.CloseClipboard();
            }
        } finally {
            if (!transferred) {
                memory.GlobalFree(block);
            }
        }
    }

    static int bitmapSize(BufferedImage image) {
        return HEADER_BYTES + stride(image.getWidth()) * image.getHeight();
    }

    static void writeBitmap(BufferedImage image, ByteBuffer target) {
        int width = image.getWidth();
        int height = image.getHeight();
        int rowBytes = stride(width);
        target.order(ByteOrder.LITTLE_ENDIAN);
        target.putInt(HEADER_BYTES).putInt(width).putInt(height).putShort((short) 1).putShort((short) 24);
        target.putInt(0).putInt(rowBytes * height).putInt(0).putInt(0).putInt(0).putInt(0);
        int[] row = new int[width];
        for (int y = height - 1; y >= 0; y--) {
            image.getRGB(0, y, width, 1, row, 0, width);
            for (int pixel : row) {
                target.put((byte) pixel).put((byte) (pixel >>> 8)).put((byte) (pixel >>> 16));
            }
            for (int padding = width * 3; padding < rowBytes; padding++) {
                target.put((byte) 0);
            }
        }
    }

    private static int stride(int width) {
        return (width * 3 + 3) & ~3;
    }

    public interface Clipboard extends StdCallLibrary {
        Clipboard INSTANCE = Native.load("user32", Clipboard.class);

        boolean OpenClipboard(Pointer window);
        boolean EmptyClipboard();
        Pointer SetClipboardData(int format, Pointer data);
        boolean CloseClipboard();
    }

    public interface Kernel extends StdCallLibrary {
        Kernel INSTANCE = Native.load("kernel32", Kernel.class);

        Pointer GlobalAlloc(int flags, SIZE_T bytes);
        Pointer GlobalLock(Pointer block);
        boolean GlobalUnlock(Pointer block);
        Pointer GlobalFree(Pointer block);
    }
}

package com.playerdex.screen;

import com.playerdex.UiText;
import net.minecraft.network.chat.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;

final class TimeText {
    private static final DateTimeFormatter EXACT = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT);

    private TimeText() {}

    static Component relative(long timestamp) {
        return relative(timestamp, System.currentTimeMillis());
    }

    static Component relative(long timestamp, long now) {
        long minutes = Math.max(0, (now - timestamp) / 60_000);
        if (minutes == 0) return Component.translatable("playerdex.time.now");
        if (minutes < 60) return unit("minute", minutes);
        if (minutes < 1440) return unit("hour", minutes / 60);
        return unit("day", minutes / 1440);
    }

    static Component compact(long timestamp, long now) {
        long minutes = Math.max(0, (now - timestamp) / 60_000);
        if (minutes == 0) return Component.translatable("playerdex.time.now");
        if (minutes < 60) return Component.translatable("playerdex.time.compact_minutes", UiText.number(minutes));
        if (minutes < 1440) return Component.translatable("playerdex.time.compact_hours", UiText.number(minutes / 60));
        return Component.translatable("playerdex.time.compact_days", UiText.number(minutes / 1440));
    }

    private static Component unit(String unit, long amount) {
        return Component.translatable("playerdex.time." + unit + (amount == 1 ? "" : "s"), UiText.number(amount));
    }

    static String date(long timestamp) {
        return java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).withLocale(com.playerdex.UiText.locale())
                .withZone(java.time.ZoneId.systemDefault()).format(java.time.Instant.ofEpochMilli(timestamp));
    }

    static Component exact(long timestamp) {
        return Component.literal(EXACT.withLocale(UiText.locale()).withZone(ZoneId.systemDefault())
                .format(Instant.ofEpochMilli(timestamp)));
    }

    static void tooltip(net.minecraft.client.gui.GuiGraphicsExtractor g, net.minecraft.client.gui.Font font,
                        BookLayout.Rect bounds, int mouseX, int mouseY, long timestamp) {
        if (bounds.contains(mouseX, mouseY)) g.setTooltipForNextFrame(font, exact(timestamp), mouseX, mouseY);
    }
}

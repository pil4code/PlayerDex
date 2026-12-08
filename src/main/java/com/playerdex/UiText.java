package com.playerdex;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import java.util.Locale;

public final class UiText {
    private UiText() {}
    public static String get(String key, Object... args) {
        return Component.translatable(key,args).getString();
    }
    public static String number(long value) {
        return number(value, locale());
    }

    public static String number(long value, Locale locale) {
        return java.text.NumberFormat.getIntegerInstance(locale).format(value);
    }
    public static Locale locale() {
        var client = Minecraft.getInstance();
        return client == null ? Locale.US : Locale.forLanguageTag(client.getLanguageManager().getSelected().replace('_','-'));
    }
}

package com.playerdex.screen;

import com.google.gson.JsonParser;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

public final class UiIconTests {
    private static final Pattern STRING = Pattern.compile("\"((?:\\\\.|[^\"\\\\\\r\\n])*)\"");
    private static final Pattern UNICODE_ESCAPE = Pattern.compile("\\\\u+([0-9a-fA-F]{4})");
    private static final String TEXT_PUNCTUATION = "…·×–—‘’“”«»";

    private UiIconTests() {}

    public static void run() throws IOException {
        var assets = Path.of("src/main/resources/assets/playerdex");
        try (var files = Files.list(assets.resolve("lang"))) {
            for (var path : files.filter(file -> file.toString().endsWith(".json")).toList()) {
                var translations = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                translations.entrySet().forEach(entry -> checkText(entry.getValue().getAsString(), entry.getKey()));
            }
        }
        try (var files = Files.walk(Path.of("src/main/java/com/playerdex"))) {
            for (var path : files.filter(file -> file.toString().endsWith(".java")).toList()) {
                var source = UNICODE_ESCAPE.matcher(Files.readString(path)).replaceAll(match ->
                        java.util.regex.Matcher.quoteReplacement(Character.toString(Integer.parseInt(match.group(1), 16))));
                var strings = STRING.matcher(source);
                while (strings.find()) checkText(strings.group(1), path.toString());
            }
        }
        var atlas = ImageIO.read(assets.resolve("textures/gui/playerdex/ui_icons.png").toFile());
        if (atlas.getWidth() != 72 || atlas.getHeight() != 36) throw new AssertionError("Unexpected UI icon atlas size");
        for (var icon : UiIcon.values()) {
            int x = icon.ordinal() % 8 * 9;
            int y = icon.ordinal() / 8 * 9;
            boolean visible = false;
            for (int row = 0; row < 9; row++) for (int col = 0; col < 9; col++) {
                visible |= (atlas.getRGB(x + col, y + row) >>> 24) != 0;
            }
            if (!visible) throw new AssertionError("Empty atlas cell for " + icon);
        }
    }

    private static void checkText(String text, String where) {
        text.codePoints().filter(code -> code > 127 && !Character.isLetterOrDigit(code) && !Character.isWhitespace(code)
                && Character.getType(code) != Character.NON_SPACING_MARK && TEXT_PUNCTUATION.indexOf(code) < 0)
                .findFirst().ifPresent(code -> {
                    throw new AssertionError("Possible font-dependent icon U+%04X in %s".formatted(code, where));
                });
    }
}

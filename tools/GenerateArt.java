import javax.imageio.ImageIO;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.geom.Ellipse2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import java.util.function.Consumer;

// Run from PlayerDex with: java tools/GenerateArt.java
class GenerateArt {
    private static final Path OUTPUT = Path.of("src/main/resources/assets/playerdex/textures/gui/playerdex");

    private static void releaseArt() throws IOException {
        save("icon", 128, 128, g -> {
            rect(g,0,0,128,128,0x172C31);
            rect(g,22,29,84,76,0xC39968);
            rect(g,25,25,78,75,0xFFEDCD);
            rect(g,33,21,72,74,0x387374);
            rect(g,39,32,60,47,0x152E34);
            rect(g,45,39,48,33,0x91D7CB);
            rect(g,51,45,36,21,0x254751);
            rect(g,63,50,12,11,0xA4E5CB);
            rect(g,40,83,30,4,0xAFE4CC);
        });
        int[] colors = {0x626559,0x397649,0x357BA4,0x805099,0xA9621B};
        for (int i=0; i<colors.length; i++) {
            final int tier = i;
            save("gem_"+i,12,12,g -> {
                g.setColor(new Color(colors[tier]));
                switch (tier) {
                    case 0 -> g.fillOval(2,2,8,8);
                    case 1 -> g.fillPolygon(new int[]{6,11,1},new int[]{1,10,10},3);
                    case 2 -> g.fillPolygon(new int[]{6,11,6,1},new int[]{0,6,11,6},4);
                    case 3 -> g.fillPolygon(new int[]{4,8,11,8,4,1},new int[]{1,1,6,11,11,6},6);
                    case 4 -> g.fillPolygon(new int[]{0,3,6,9,11,10,1},new int[]{2,6,0,6,2,10,10},7);
                }
            });
        }
    }

    private static void ribbon(String name, int cloth, int trim) throws IOException {
        save(name, 24, 16, g -> {
            for (int y = 0; y < 16; y++) {
                int edge = Math.abs(y - 7) / 2;
                rect(g, edge, y, 24 - edge, 1, y == 0 || y == 15 ? trim : cloth);
            }
            rect(g, 3, 3, 17, 1, trim);
            rect(g, 3, 12, 17, 1, trim);
        });
    }

    private static void filterRibbons() throws IOException {
        ribbon("ribbon", 0x363536, 0xE3DBC8);
        ribbon("ribbon_active", 0x262325, 0xFFF7E4);
        String[] names = {"favorite", "photo", "note", "rarity", "tags", "length", "recent", "selfies", "group", "aspect", "zoomed"};
        int[] cloth = {0x883D49, 0x3C6270, 0x896135, 0x695B87, 0x3D6A61, 0x794F66,
                0x3F527E, 0x876052, 0x4D6840, 0x79683F, 0x496C79};
        int[] trim = {0xC87382, 0x81B1BB, 0xDEAA60, 0xB4A4C8, 0x7DBDAA, 0xC490B1,
                0x8EA6D3, 0xDBA28E, 0xA4B783, 0xD4C483, 0x9ACBD5};
        for (int i = 0; i < names.length; i++) {
            String key = "ribbon_" + names[i];
            ribbon(key, cloth[i], trim[i]);
            ribbon(key + "_active", cloth[i], 0xFFE8B0);
        }
    }

    public static void main(String[] args) throws IOException {
        Files.createDirectories(OUTPUT);
        if (args.length > 0 && args[0].equals("--ribbons")) {
            filterRibbons();
            return;
        }
        if (args.length > 0 && args[0].equals("--profile")) {
            profileArt();
            return;
        }
        if (args.length > 0 && args[0].equals("--patches")) {
            patches();
            return;
        }
        if (args.length > 0 && args[0].equals("--pocket")) {
            pocketArt();
            return;
        }
        if (args.length > 0 && args[0].equals("--camera")) {
            cameraArt();
            return;
        }
        releaseArt();
        filterRibbons();
        pocketArt();
        patches();
        profileArt();
        if (args.length > 0 && args[0].equals("--release")) return;
        cameraArt();
        panel("camera_body", 0x171A20, 0x454C56, 0x303640, 0x101318);
        panel("camera_lcd", 0x121F23, 0x4C5C5C, 0x252F31, 0x101619);
        panel("camera_control", 0x182229, 0x52696D, 0x303F45, 0x142028);
        panel("cover", 0x38231D, 0x955A40, 0x714733, 0x452820);
        panel("pages", 0xBA8D60, 0xFBEDCF, 0xF3DEB6, 0xD6B184);
        panel("widget", 0xAD8055, 0xFFEECD, 0xF0D4A7, 0xDAB688);
        panel("widget_hover", 0xA97348, 0xFFF5D3, 0xF6DFAD, 0xC99C66);
        panel("widget_pressed", 0x97613B, 0xDDAC78, 0xDEB786, 0xAC784D);
        panel("card", 0xD5AF80, 0xFBE9C7, 0xEDCFA2, 0xDDC29E);
        panel("card_selected", 0xA26942, 0xFFF1C3, 0xEABD87, 0xC68C5D);
        panel("portrait", 0x946344, 0xDCAC73, 0xD3A777, 0xB68456);
        panel("tab", 0x5D352F, 0xAA684E, 0x794B3A, 0x553029);
        panel("tab_selected", 0xA16B42, 0xFBE6B7, 0xEFC996, 0xC18B58);
        save("note", 24, 24, g -> {
            rect(g, 0, 0, 24, 24, 0xC89868);
            rect(g, 1, 1, 22, 21, 0xFAEBD0);
        });
        save("spine", 16, 24, g -> {
            for (int x = 0; x < 16; x++) {
                int opacity = (int) (114 * Math.pow(1 - Math.abs(x - 7.5) / 8, 2));
                g.setColor(new Color((opacity << 24) | 0x684224, true));
                g.fillRect(x, 0, 1, 24);
            }
        });
        save("page_stack", 28, 8, g -> {
            rect(g, 0, 0, 28, 8, 0xA67651);
            for (int y = 1; y < 7; y += 2) {
                rect(g, 0, y, 28, 1, 0xE8C79F);
            }
        });
        save("shadow", 24, 24, g -> {
            g.setColor(new Color(0x48190805, true));
            g.fillRoundRect(0, 0, 24, 24, 9, 9);
            g.setColor(new Color(0x40190805, true));
            g.fillRoundRect(2, 2, 20, 20, 8, 8);
        });
        save("page_turn", 32, 24, g -> {
            for (int x = 0; x < 32; x++) {
                float mix = (float) Math.pow(1 - x / 31.0, 3);
                rect(g, x, 0, 1, 24, new Color(248 - (int) (76 * mix),
                        225 - (int) (89 * mix), 182 - (int) (86 * mix)).getRGB());
            }
            rect(g, 31, 0, 1, 24, 0xFFF0CC);
        });
        save("bookmark", 10, 13, g -> ribbon(g, 0xA96250));
        save("bookmark_gold", 10, 13, g -> ribbon(g, 0xC78031));
        save("tape", 22, 8, g -> {
            g.setColor(new Color(0xDCCCAC73, true));
            g.fillPolygon(new int[]{1, 21, 20, 22, 1, 2}, new int[]{0, 0, 4, 7, 7, 3}, 6);
            g.setColor(new Color(0x55FFF3C9, true));
            g.fillRect(4, 1, 14, 1);
        });
        save("sparkle", 11, 11, g -> {
            g.setColor(new Color(0xA66018));
            g.fillPolygon(new int[]{5, 6, 10, 6, 5, 4, 0, 4}, new int[]{0, 4, 5, 6, 10, 6, 5, 4}, 8);
            rect(g, 5, 3, 1, 5, 0xF4BE54);
        });
        save("gallery", 12, 12, g -> {
            rect(g, 1, 2, 10, 9, 0x8B573A);
            rect(g, 2, 3, 8, 7, 0xF8E7C1);
            rect(g, 2, 7, 8, 3, 0x728D77);
            oval(g, 6, 4, 2, 2, 0xB6793C);
        });
        save("clock", 12, 12, g -> {
            oval(g, 1, 1, 10, 10, 0x8B553A);
            oval(g, 2, 2, 8, 8, 0xEDD0A5);
            rect(g, 5, 3, 1, 4, 0x6F4B39);
            rect(g, 5, 6, 3, 1, 0x6F4B39);
        });
        save("sightings", 12, 12, g -> {
            oval(g, 0, 3, 12, 7, 0x996747);
            oval(g, 4, 4, 4, 5, 0xF8DBA7);
            oval(g, 5, 5, 2, 3, 0x6F4B39);
        });
    }

    private static void panel(String name, int edge, int light, int middle, int dark) throws IOException {
        save(name, 24, 24, g -> {
            rect(g, 0, 0, 24, 24, edge);
            rect(g, 1, 1, 22, 22, dark);
            rect(g, 2, 2, 20, 19, light);
            rect(g, 3, 3, 18, 17, middle);
            for (int y = 5; y < 20; y += 3) {
                g.setColor(new Color(0x0CFFFFFF, true));
                g.fillRect(4, y, 16, 1);
            }
        });
    }

    private static void profileArt() throws IOException {
        for (boolean raised : new boolean[]{false, true}) {
            save(raised ? "profile_pennant_active" : "profile_pennant", 26, 22, g -> {
                g.setColor(new Color(0x30201C));
                g.fillPolygon(new int[]{1, 25, 25, 13, 1}, new int[]{0, 0, 22, 17, 22}, 5);
                g.setColor(new Color(raised ? 0xBC9060 : 0x86543D));
                g.fillPolygon(new int[]{2, 24, 24, 13, 2}, new int[]{1, 1, 20, 15, 20}, 5);
                rect(g, 3, 2, 1, 15, 0xDBAA69);
                rect(g, 22, 2, 1, 15, 0xDBAA69);
                rect(g, 7, 4, 12, 11, 0x452E25);
                oval(g, 11, 0, 4, 4, 0xEDC78D);
                rect(g, 11, 1, 2, 1, 0xFFF1BF);
            });
        }
    }

    private static void patches() throws IOException {
        String[] names = {"circle", "shield", "hexagon", "diamond", "square"};
        Shape[] shapes = {
            new Ellipse2D.Float(2, 2, 28, 28),
            new Polygon(new int[]{3, 29, 29, 25, 16, 7, 3}, new int[]{3, 3, 17, 24, 30, 24, 17}, 7),
            new Polygon(new int[]{9, 23, 30, 23, 9, 2}, new int[]{3, 3, 16, 29, 29, 16}, 6),
            new Polygon(new int[]{16, 31, 16, 1}, new int[]{1, 16, 31, 16}, 4),
            new RoundRectangle2D.Float(2, 2, 28, 28, 5, 5)
        };
        int[] felt = {0x9C7950, 0x8A5547, 0x457773, 0x566A94, 0x6F7252};
        for (int i = 0; i < names.length; i++) {
            Shape shape = shapes[i];
            int color = felt[i];
            save("patch_" + names[i], 32, 32, g -> patch(g, shape, color, false));
            save("patch_" + names[i] + "_slot", 32, 32, g -> patch(g, shape, 0x927254, true));
        }
        String[] icons = {"first_entry","social_butterfly","dex_master","living_library","regular","fan_club","note_taker",
                "photographer","paparazzi","group_photo","zoom_lens","say_cheese","photobomb",
                "hall_of_records","well_travelled","old_friend","inner_circle","storyteller","short_list","time_flies",
                "darkroom","full_house","selfie_star","film_buff","night_owl","number_one_fan","identity_crisis","mirror_mirror","secret"};
        for (int i = 0; i < icons.length; i++) {
            int index = i;
            save("patch_icon_" + icons[i], 16, 16, g -> patchIcon(g, index));
        }
        String[] bookmarks = {"earned", "locked", "category", "earned_recent"};
        int[] cloth = {0x4F6D4A, 0x655246, 0x645378, 0x456A75};
        for (int i = 0; i < bookmarks.length; i++) {
            ribbon("ribbon_" + bookmarks[i], cloth[i], 0xDDBD89);
            ribbon("ribbon_" + bookmarks[i] + "_active", cloth[i], 0xFFECB2);
        }
    }

    private static void patch(Graphics2D g, Shape shape, int color, boolean locked) {
        var base = new Color(color);
        var noise = new java.util.Random(454);
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            if (!shape.contains(x + .5, y + .5)) continue;
            boolean rim = !shape.contains(x - .5, y + .5) || !shape.contains(x + 1.5, y + .5)
                    || !shape.contains(x + .5, y - .5) || !shape.contains(x + .5, y + 1.5);
            boolean stitch = !shape.contains(x - 1.5, y + .5) || !shape.contains(x + 2.5, y + .5)
                    || !shape.contains(x + .5, y - 1.5) || !shape.contains(x + .5, y + 2.5);
            int innerShadow = locked && (!shape.contains(x + .5, y - 2.5) || !shape.contains(x - 2.5, y + .5)) ? 14 : 0;
            int light = locked ? (y - 16) - 14 - innerShadow : (16 - y) / 2 + noise.nextInt(13) - 6;
            int rgb = new Color(Math.clamp(base.getRed() + light, 0, 255),
                    Math.clamp(base.getGreen() + light, 0, 255), Math.clamp(base.getBlue() + light, 0, 255)).getRGB();
            if (rim) rgb = locked ? 0x6B4F39 : 0x4C342B;
            else if (locked && stitch) rgb = 0x7B5D45;
            else if (!locked && stitch && (x + y) % 4 < 2) rgb = 0xEDD3A6;
            rect(g, x, y, 1, 1, rgb);
        }
    }

    private static void patchIcon(Graphics2D g, int index) {
        int thread = 0xF7DCAC;
        int accent = 0xD6ECDA;
        switch (index) {
            case 0 -> {
                rect(g, 4, 2, 8, 12, thread);
                rect(g, 5, 3, 6, 9, 0x83614C);
                rect(g, 6, 4, 4, 1, accent);
                rect(g, 6, 7, 4, 1, thread);
            }
            case 1 -> {
                oval(g, 1, 2, 6, 8, thread); oval(g, 9, 2, 6, 8, thread);
                oval(g, 3, 8, 4, 5, accent); oval(g, 9, 8, 4, 5, accent);
                rect(g, 7, 4, 2, 9, 0x553A36);
            }
            case 2 -> {
                oval(g, 3, 2, 10, 9, thread); oval(g, 5, 4, 6, 5, 0x99743F);
                rect(g, 6, 9, 4, 4, thread); rect(g, 4, 13, 8, 2, accent);
                rect(g, 7, 4, 2, 4, accent);
            }
            case 3 -> {
                rect(g, 2, 3, 4, 10, thread); rect(g, 7, 5, 3, 8, accent);
                rect(g, 11, 2, 3, 11, 0xE6AD69); rect(g, 1, 13, 14, 2, thread);
                rect(g, 3, 6, 2, 1, 0x765536); rect(g, 12, 4, 1, 2, 0x765536);
            }
            case 4 -> {
                oval(g, 2, 2, 12, 12, thread); oval(g, 4, 4, 8, 8, 0x75533F);
                rect(g, 7, 5, 2, 4, accent); rect(g, 8, 8, 3, 1, accent);
            }
            case 5 -> {
                oval(g, 1, 3, 8, 7, thread); oval(g, 7, 3, 8, 7, thread);
                g.setColor(new Color(thread)); g.fillPolygon(new int[]{1, 8, 15}, new int[]{7, 15, 7}, 3);
                rect(g, 4, 4, 3, 1, 0xFFF1CB);
            }
            case 6 -> {
                rect(g, 3, 2, 8, 12, accent); rect(g, 4, 5, 5, 1, 0x70665B);
                rect(g, 4, 8, 5, 1, 0x70665B); rect(g, 4, 11, 5, 1, 0x70665B);
                for (int pixel = 0; pixel < 8; pixel++) rect(g, 6 + pixel, 12 - pixel, 2, 2, thread);
            }
            case 7 -> {
                rect(g, 1, 5, 14, 8, thread); rect(g, 4, 3, 5, 2, thread);
                oval(g, 5, 5, 7, 7, 0x4F6C6D); oval(g, 7, 7, 3, 3, accent);
            }
            case 8 -> {
                g.setColor(new Color(thread)); g.fillPolygon(new int[]{9, 4, 7, 3, 12, 9, 13}, new int[]{0, 7, 7, 16, 8, 8, 1}, 7);
                rect(g, 1, 3, 2, 1, accent); rect(g, 12, 12, 2, 1, accent);
            }
            case 9 -> {
                for (int x : new int[]{1, 6, 11}) { oval(g, x, 4, 4, 4, thread); rect(g, x, 9, 4, 4, accent); }
            }
            case 10 -> {
                oval(g, 1, 1, 11, 11, thread); oval(g, 3, 3, 7, 7, 0x426160);
                for (int pixel = 0; pixel < 5; pixel++) rect(g, 9 + pixel, 9 + pixel, 2, 2, accent);
            }
            case 11 -> {
                oval(g, 1, 1, 14, 14, thread);
                rect(g, 5, 5, 2, 2, 0x615647); rect(g, 10, 5, 2, 2, 0x615647);
                rect(g, 5, 9, 7, 1, 0x615647); rect(g, 6, 10, 5, 2, accent);
            }
            case 12 -> {
                oval(g, 3, 6, 10, 9, accent); rect(g, 7, 4, 4, 3, thread);
                rect(g, 10, 2, 3, 2, thread); rect(g, 13, 0, 2, 2, 0xF6A15D);
                rect(g, 6, 8, 2, 2, 0x566A69);
            }
            case 13 -> {
                g.setColor(new Color(thread)); g.fillPolygon(new int[]{1, 8, 15}, new int[]{6, 1, 6}, 3);
                rect(g, 1, 6, 14, 1, 0xE6AD69);
                for (int x : new int[]{2, 7, 12}) rect(g, x, 7, 2, 6, accent);
                rect(g, 1, 13, 14, 2, thread);
            }
            case 14 -> {
                oval(g, 1, 1, 14, 14, thread); oval(g, 3, 3, 10, 10, 0x426160);
                g.setColor(new Color(0xE6AD69)); g.fillPolygon(new int[]{8, 10, 6}, new int[]{3, 8, 8}, 3);
                g.setColor(new Color(accent)); g.fillPolygon(new int[]{8, 10, 6}, new int[]{13, 8, 8}, 3);
            }
            case 15 -> {
                for (int side = 0; side < 2; side++) {
                    int cloth = side == 0 ? thread : accent;
                    oval(g, 2 + side * 7, 2, 5, 5, cloth); rect(g, 1 + side * 7, 8, 6, 6, cloth);
                }
                rect(g, 6, 9, 4, 2, 0xE6AD69);
            }
            case 16 -> {
                for (int[] p : new int[][]{{6, 0}, {11, 3}, {11, 9}, {6, 12}, {1, 9}, {1, 3}}) oval(g, p[0], p[1], 4, 4, thread);
                rect(g, 5, 6, 2, 2, 0xEB9C7E); rect(g, 9, 6, 2, 2, 0xEB9C7E);
                rect(g, 5, 7, 6, 2, 0xEB9C7E); rect(g, 6, 9, 4, 1, 0xEB9C7E); rect(g, 7, 10, 2, 1, 0xEB9C7E);
            }
            case 17 -> {
                rect(g, 1, 3, 7, 10, thread); rect(g, 8, 3, 7, 10, accent);
                rect(g, 7, 3, 2, 11, 0x70665B);
                for (int y = 5; y < 12; y += 2) { rect(g, 2, y, 4, 1, 0x9A8160); rect(g, 10, y, 4, 1, 0x7D948A); }
            }
            case 18 -> {
                rect(g, 3, 1, 10, 14, thread);
                for (int y = 3; y < 13; y += 4) { rect(g, 5, y, 2, 2, 0xB9704E); rect(g, 8, y, 3, 1, 0x70665B); }
            }
            case 19 -> {
                rect(g, 3, 1, 10, 2, thread); rect(g, 3, 13, 10, 2, thread);
                g.setColor(new Color(accent)); g.fillPolygon(new int[]{4, 12, 8}, new int[]{3, 3, 8}, 3);
                g.fillPolygon(new int[]{8, 12, 4}, new int[]{7, 13, 13}, 3);
                rect(g, 6, 4, 4, 1, 0xE6AD69); rect(g, 5, 11, 6, 2, 0xE6AD69);
            }
            case 20 -> {
                rect(g, 0, 2, 16, 1, accent);
                for (int x : new int[]{1, 9}) {
                    rect(g, x, 4, 6, 9, thread); rect(g, x + 1, 5, 4, 5, x == 1 ? 0xB3574A : 0x4F6C6D); rect(g, x + 2, 1, 2, 3, 0xE6AD69);
                }
            }
            case 21 -> {
                for (int[] p : new int[][]{{2, 1}, {6, 1}, {10, 1}}) oval(g, p[0], p[1], 4, 4, accent);
                rect(g, 2, 5, 12, 3, accent);
                for (int x : new int[]{3, 9}) { oval(g, x, 6, 4, 4, thread); rect(g, x - 1, 10, 6, 4, thread); }
            }
            case 22 -> {
                g.setColor(new Color(thread));
                g.fillPolygon(new int[]{8, 10, 15, 11, 13, 8, 3, 5, 1, 6}, new int[]{0, 5, 6, 9, 15, 11, 15, 9, 6, 5}, 10);
                rect(g, 6, 7, 1, 2, 0x615647); rect(g, 9, 7, 1, 2, 0x615647);
            }
            case 23 -> {
                rect(g, 1, 3, 14, 10, thread);
                for (int x = 2; x < 14; x += 3) { rect(g, x, 4, 2, 1, 0x553A36); rect(g, x, 11, 2, 1, 0x553A36); }
                rect(g, 2, 6, 4, 4, 0xE08A4C); rect(g, 6, 6, 4, 4, 0xB9B19D); rect(g, 10, 6, 4, 4, 0x4A4A4A);
            }
            case 24 -> {
                var moon = new java.awt.geom.Area(new Ellipse2D.Float(1, 1, 13, 13));
                moon.subtract(new java.awt.geom.Area(new Ellipse2D.Float(5, -1, 12, 12)));
                g.setColor(new Color(thread)); g.fill(moon);
                rect(g, 10, 3, 2, 2, accent); rect(g, 13, 7, 1, 1, accent); rect(g, 8, 7, 1, 1, accent);
            }
            case 25 -> {
                rect(g, 1, 5, 9, 10, 0xC2A67C); rect(g, 4, 2, 10, 11, thread); rect(g, 5, 3, 8, 7, 0x4F6C6D);
                rect(g, 7, 4, 2, 2, 0xEB9C7E); rect(g, 10, 4, 2, 2, 0xEB9C7E); rect(g, 7, 6, 5, 1, 0xEB9C7E); rect(g, 8, 7, 3, 1, 0xEB9C7E);
            }
            case 26 -> {
                g.setColor(new Color(thread)); g.fillPolygon(new int[]{1, 8, 8, 5, 1}, new int[]{2, 2, 11, 14, 10}, 5);
                g.setColor(new Color(accent)); g.fillPolygon(new int[]{8, 15, 15, 11, 8}, new int[]{2, 2, 10, 14, 11}, 5);
                rect(g, 3, 5, 2, 2, 0x615647); rect(g, 11, 5, 2, 2, 0x615647);
                rect(g, 3, 10, 4, 1, 0x615647); rect(g, 10, 9, 3, 1, 0x615647);
            }
            case 27 -> {
                g.setColor(new Color(thread)); g.fillPolygon(new int[]{1, 6, 6}, new int[]{8, 2, 14}, 3);
                g.setColor(new Color(accent)); g.fillPolygon(new int[]{15, 10, 10}, new int[]{8, 2, 14}, 3);
                for (int y = 1; y < 15; y += 3) rect(g, 7, y, 2, 2, 0xE6AD69);
            }
            case 28 -> {
                rect(g, 4, 2, 8, 2, thread); rect(g, 3, 3, 3, 3, thread); rect(g, 10, 3, 3, 4, thread);
                rect(g, 8, 7, 4, 2, thread); rect(g, 7, 8, 3, 3, thread); rect(g, 7, 12, 3, 3, thread);
            }
            default -> throw new IllegalArgumentException("Unknown patch icon");
        }
    }

    private static void pocketArt() throws IOException {
        save("camera_pocket_lip", 96, 26, g -> {
            round(g, 0, 0, 96, 26, 6, 0x35201A, 0x693F32);
            rect(g, 3, 2, 90, 2, 0xBE8055);
            rect(g, 2, 7, 92, 3, 0x512E25);
            rect(g, 3, 11, 90, 12, 0x784936);
            var grain = new java.util.Random(122);
            for (int i = 0; i < 165; i++) rect(g, 3 + grain.nextInt(90), 12 + grain.nextInt(11), 1, 1,
                    i % 2 == 0 ? 0x81523E : 0x694032);
            for (int x = 5; x < 92; x += 6) {
                rect(g, x, 5, 3, 1, 0xD0A77E);
                rect(g, x, 20, 3, 1, 0xB98B63);
            }
        });
        save("camera_pocket_strap", 12, 20, g -> {
            rect(g, 1, 0, 10, 20, 0x292321);
            rect(g, 2, 0, 8, 20, 0x6D5C50);
            for (int y = 0; y < 20; y += 3) {
                rect(g, 3, y, 2, 1, 0xB6A38A);
                rect(g, 8, y, 1, 1, 0x8D7E69);
            }
        });
        save("camera_pocket_eyelet", 7, 9, g -> {
            oval(g, 0, 0, 7, 8, 0x422922);
            oval(g, 0, 1, 6, 6, 0xB28657);
            oval(g, 1, 2, 4, 4, 0x312725);
            rect(g, 1, 3, 2, 1, 0xD3A56F);
        });
    }

    private static void cameraArt() throws IOException {
        save("camera_back", 880, 555, GenerateArt::cameraBack);
        save("camera_shutter", 96, 32, g -> {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            shutter(g, 0, 0xF2DFCC, false);
            shutter(g, 32, 0x86DFC3, false);
            shutter(g, 64, 0xF2DFCC, true);
        });
    }

    private static void shutter(Graphics2D g, int x, int ring, boolean pressed) {
        oval(g, x + 1, 1, 30, 30, 0x12171A);
        gradient(g, new Ellipse2D.Float(x + 3, 3, 26, 26), 3, 29, 0x4B565B, 0x20262C);
        int inset = pressed ? 7 : 5;
        int diameter = 32 - inset * 2;
        oval(g, x + inset, inset, diameter, diameter, ring);
        gradient(g, new Ellipse2D.Float(x + inset + 2, inset + 2, diameter - 4, diameter - 4),
                inset + 2, 30 - inset, pressed ? 0xFFC18D : 0xF4A36A, pressed ? 0xDD8953 : 0xC36E43);
    }

    private static void cameraBack(Graphics2D g) {
        // The live LCD starts at (68, 128) and ends at (708, 488).
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        for (int spread = 19; spread > 0; spread -= 3) {
            g.setColor(new Color(0x0C040509, true));
            g.fillRoundRect(29 - spread, 95 - spread / 2, 819 + spread * 2, 442 + spread, 57, 57);
        }
        strapEye(g, 8, 112);
        strapEye(g, 835, 108);
        round(g, 23, 82, 833, 462, 49, 0x596169, 0x0B0D11);
        round(g, 28, 86, 823, 453, 45, 0x41494E, 0x16191E);
        round(g, 32, 100, 815, 430, 41, 0x343A40, 0x1F2428);
        grain(g, new RoundRectangle2D.Float(32, 100, 815, 430, 41, 41), 10, 80);

        Shape rail = new RoundRectangle2D.Float(31, 86, 816, 56, 24, 24);
        gradient(g, rail, 86, 142, 0x697176, 0x343C42);
        grain(g, rail, 14, 81);
        stroke(g, 1.5f, 0x90606970);
        g.drawLine(55, 88, 817, 88);
        stroke(g, 1.5f, 0xBE151A20);
        g.drawLine(48, 115, 824, 115);
        stroke(g, 1.4f, 0xA0D39168);
        g.drawLine(238, 93, 304, 93);
        g.drawLine(511, 93, 596, 93);
        screw(g, 46, 104);
        screw(g, 838, 112);
        screw(g, 47, 512);
        screw(g, 835, 510);

        dial(g, 545, 47, 116, 39);
        dial(g, 697, 63, 99, 27);
        button(g, 103, 96, 39, 22);
        button(g, 151, 96, 45, 22);
        button(g, 217, 96, 39, 22);

        // Rubber eyecup and its recessed glass.
        round(g, 308, 5, 190, 112, 35, 0x676B6C, 0x151619);
        round(g, 312, 9, 182, 106, 33, 0x3B3F43, 0x111519);
        grain(g, new RoundRectangle2D.Float(314, 11, 178, 101, 29, 29), 8, 82);
        round(g, 327, 21, 152, 82, 25, 0x121619, 0x606467);
        round(g, 339, 31, 128, 61, 18, 0x0C0E10, 0x2B3034);
        round(g, 366, 39, 75, 44, 9, 0x0C191D, 0x21444A);
        g.setColor(new Color(0x355DAFA7, true));
        g.fillOval(387, 49, 45, 29);
        g.setColor(new Color(0x628BC9C2, true));
        g.fillRoundRect(377, 45, 28, 5, 3, 3);
        rect(g, 377, 45, 8, 2, 0xB0DBCA);
        stroke(g, 2, 0x705F6768);
        g.drawArc(314, 10, 177, 100, 110, 62);

        // Articulating LCD bezel, grip, and rear controls.
        round(g, 47, 123, 678, 375, 26, 0x111416, 0x0C0F12);
        round(g, 53, 121, 669, 377, 23, 0x81878A, 0x292F32);
        round(g, 56, 123, 663, 372, 20, 0x181D21, 0x343B3F);
        round(g, 62, 125, 651, 366, 12, 0x111619, 0x151A1C);
        round(g, 34, 253, 15, 117, 7, 0x555D62, 0x24292D);
        for (int y = 270; y < 363; y += 16) {
            rect(g, 37, y, 8, 2, 0x252C32);
        }
        Shape grip = new RoundRectangle2D.Float(725, 251, 112, 251, 46, 46);
        round(g, 721, 247, 120, 259, 50, 0x0B0E10, 0x151A1D);
        gradient(g, grip, 251, 502, 0x53585A, 0x303639);
        var previousClip = g.getClip();
        g.clip(grip);
        var random = new Random(83L);
        for (int y = 251; y < 504; y += 8) {
            for (int x = 723; x < 837; x += 10) {
                int px = x + random.nextInt(5);
                int py = y + random.nextInt(5);
                int width = 4 + random.nextInt(7);
                int height = 3 + random.nextInt(5);
                g.setColor(new Color(0x90191D21, true));
                g.fillOval(px, py + 1, width, height);
                g.setColor(new Color(0x285B696C, true));
                g.fillOval(px, py, width - 1, height - 1);
            }
        }
        g.setClip(previousClip);
        round(g, 730, 129, 115, 108, 15, 0x13181B, 0x647071);
        round(g, 733, 133, 109, 98, 12, 0x1A2C29, 0x1A2426);
        grain(g, new RoundRectangle2D.Float(733, 133, 109, 98, 12, 12), 4, 84);
        wheel(g, 781, 334, 78);
        button(g, 741, 392, 33, 28);
        button(g, 789, 398, 32, 28);
        button(g, 765, 453, 34, 28);

        // Film slot and restrained finish details on the base plate.
        round(g, 235, 520, 260, 14, 12, 0x161A1D, 0x525B61);
        round(g, 243, 524, 244, 7, 5, 0x090C0E, 0x111518);
        stroke(g, 1.4f, 0x485C6770);
        g.drawLine(56, 536, 809, 536);
        g.setComposite(AlphaComposite.Clear);
        g.fillRect(68, 128, 640, 360);
        g.setComposite(AlphaComposite.SrcOver);
    }

    private static void gradient(Graphics2D g, Shape shape, int y, int bottom, int light, int dark) {
        g.setPaint(new GradientPaint(0, y, new Color(light), 0, bottom, new Color(dark)));
        g.fill(shape);
    }

    private static void round(Graphics2D g, int x, int y, int w, int h, int radius, int light, int dark) {
        gradient(g, new RoundRectangle2D.Float(x, y, w, h, radius, radius), y, y + h, light, dark);
    }

    private static void grain(Graphics2D g, Shape shape, int amount, long seed) {
        var previousClip = g.getClip();
        g.clip(shape);
        var area = shape.getBounds();
        var random = new Random(seed);
        for (int y = area.y; y < area.y + area.height; y += 2) {
            for (int x = area.x; x < area.x + area.width; x += 2) {
                int value = random.nextInt(amount * 2 + 1) - amount;
                int color = value < 0 ? 0 : 0xE7F1FF;
                g.setColor(new Color((Math.abs(value) << 24) | color, true));
                g.fillRect(x, y, 2, 2);
            }
        }
        g.setClip(previousClip);
    }

    private static void stroke(Graphics2D g, float width, int color) {
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(color, true));
    }

    private static void strapEye(Graphics2D g, int x, int y) {
        round(g, x, y, 38, 40, 18, 0x879195, 0x343B40);
        g.setComposite(AlphaComposite.Clear);
        g.fillOval(x + 8, y + 9, 17, 17);
        g.setComposite(AlphaComposite.SrcOver);
    }

    private static void screw(Graphics2D g, int x, int y) {
        oval(g, x - 6, y - 6, 12, 12, 0x1C2024);
        oval(g, x - 5, y - 5, 10, 10, 0x666D70);
        stroke(g, 1.5f, 0xFF2D363A);
        g.drawLine(x - 3, y + 2, x + 3, y - 2);
    }

    private static void dial(Graphics2D g, int x, int y, int w, int h) {
        round(g, x, y, w, h, 12, 0x71777B, 0x1E272B);
        round(g, x + 2, y + 6, w - 4, h - 8, 8, 0x4B5356, 0x1B2024);
        for (int i = x + 7; i < x + w - 6; i += 5) {
            rect(g, i, y + 9, 2, h - 12, 0x171D21);
            rect(g, i + 2, y + 9, 1, h - 12, 0x777E82);
        }
        round(g, x + 6, y + 1, w - 12, 6, 5, 0x889095, 0x3B4144);
    }

    private static void button(Graphics2D g, int x, int y, int w, int h) {
        round(g, x, y, w, h, h, 0x22282D, 0x13181B);
        round(g, x + 2, y + 2, w - 4, h - 4, h - 4, 0x717A7E, 0x454D50);
        round(g, x + 4, y + 4, w - 8, h - 8, h - 8, 0x42494B, 0x23292B);
    }

    private static void wheel(Graphics2D g, int x, int y, int size) {
        oval(g, x - size / 2, y - size / 2, size, size, 0x101417);
        oval(g, x - size / 2 + 3, y - size / 2 + 3, size - 6, size - 6, 0x666F72);
        oval(g, x - size / 2 + 7, y - size / 2 + 7, size - 14, size - 14, 0x2D3639);
        for (int tick = 0; tick < 20; tick++) {
            double radians = tick * Math.PI / 10;
            int dx = (int) Math.round(31 * Math.cos(radians));
            int dy = (int) Math.round(31 * Math.sin(radians));
            oval(g, x + dx - 2, y + dy - 2, 5, 5, 0x919A9B);
        }
        oval(g, x - 20, y - 20, 40, 40, 0x161D1E);
        oval(g, x - 17, y - 17, 34, 34, 0x4B5658);
        oval(g, x - 15, y - 14, 30, 29, 0x363F43);
    }

    private static void save(String name, int width, int height, Consumer<Graphics2D> paint) throws IOException {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        var graphics = image.createGraphics();
        paint.accept(graphics);
        graphics.dispose();
        ImageIO.write(image, "png", OUTPUT.resolve(name + ".png").toFile());
    }

    private static void rect(Graphics2D g, int x, int y, int w, int h, int color) {
        g.setColor(new Color(color));
        g.fillRect(x, y, w, h);
    }

    private static void oval(Graphics2D g, int x, int y, int w, int h, int color) {
        g.setColor(new Color(color));
        g.fillOval(x, y, w, h);
    }

    private static void ribbon(Graphics2D g, int color) {
        g.setColor(new Color(color));
        g.fillPolygon(new int[]{0, 9, 9, 4, 0}, new int[]{0, 0, 12, 9, 12}, 5);
        rect(g, 2, 1, 5, 1, 0xF2D69B);
    }
}

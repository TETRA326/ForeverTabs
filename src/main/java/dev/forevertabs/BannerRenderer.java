package dev.forevertabs;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** Draws one 162x18 banner row. */
public final class BannerRenderer {
    private record CustomTex(ResourceLocation rl, int width, int height, int frames) {}

    public static final int W = 162;
    public static final int H = 18;
    private static final Map<String, CustomTex> CUSTOM = new HashMap<>();

    public static void clearCache() {
        for (CustomTex t : CUSTOM.values()) {
            if (t != null) Minecraft.getInstance().getTextureManager().release(t.rl());
        }
        CUSTOM.clear();
    }

    public static void draw(GuiGraphics g, TabConfig.Section sec, String key, int x, int y, boolean collapsed, boolean showToggle) {
        TabConfig.Banner b = sec.banner != null ? sec.banner : new TabConfig.Banner();
        CustomTex ct = custom(key);
        try {
            if (ct != null) {
                int fh = ct.height() / ct.frames();
                int frame = ct.frames() > 1 ? (int) ((Util.getMillis() / 150L) % ct.frames()) : 0;
                g.blit(ct.rl(), x, y, W, H, 0f, (float) (frame * fh), ct.width(), fh, ct.width(), ct.height());
            } else if ("sprite".equals(b.type) && b.sprite != null) {
                g.blitSprite(ResourceLocation.parse(b.sprite), x, y, W, H);
            } else if ("texture".equals(b.type) && b.texture != null) {
                int frames = Math.max(1, b.frames);
                int fh = b.height / frames;
                int frame = frames > 1 ? (int) ((Util.getMillis() / Math.max(1, b.frame_ms)) % frames) : 0;
                g.blit(ResourceLocation.parse(b.texture), x, y, W, H, 0f, (float) (frame * fh), b.width, fh, b.width, b.height);
            } else {
                drawBasic(g, b, x, y);
            }
        } catch (Exception e) {
            drawBasic(g, b, x, y);
        }
        Font font = Minecraft.getInstance().font;
        boolean label = sec.label == null || sec.label;
        if (label && sec.title != null && !sec.title.isEmpty()) {
            int w = font.width(sec.title);
            g.fill(x + 2, y + 2, x + 9 + w, y + 16, 0xFF3A2F2A);
            g.fill(x + 3, y + 3, x + 8 + w, y + 15, 0xFF201A17);
            g.drawString(font, sec.title, x + 6, y + 5, 0xFFF2E6C8, true);
        }
        if (showToggle) {
            int bx = x + W - 15;
            g.fill(bx, y + 3, bx + 12, y + 15, 0xFF3A2F2A);
            g.fill(bx + 1, y + 4, bx + 11, y + 14, 0xFF201A17);
            g.fill(bx + 3, y + 8, bx + 9, y + 10, 0xFFF2E6C8);
            if (collapsed) g.fill(bx + 5, y + 6, bx + 7, y + 12, 0xFFF2E6C8);
        }
    }

    private static void drawBasic(GuiGraphics g, TabConfig.Banner b, int x, int y) {
        int c = parseColor(b.color);
        g.fill(x, y, x + W, y + H, c);
        g.fill(x, y, x + W, y + 1, shade(c, 1.35f));
        g.fill(x, y + H - 1, x + W, y + H, shade(c, 0.6f));
    }

    private static int parseColor(String s) {
        try {
            String hex = s.startsWith("#") ? s.substring(1) : s;
            return 0xFF000000 | Integer.parseInt(hex, 16);
        } catch (Exception e) {
            return 0xFF555555;
        }
    }

    private static int shade(int c, float f) {
        int r = Math.min(255, (int) (((c >> 16) & 255) * f));
        int gr = Math.min(255, (int) (((c >> 8) & 255) * f));
        int bl = Math.min(255, (int) ((c & 255) * f));
        return 0xFF000000 | (r << 16) | (gr << 8) | bl;
    }

    private static CustomTex custom(String id) {
        if (id == null) return null;
        if (CUSTOM.containsKey(id)) return CUSTOM.get(id);
        CustomTex result = null;
        Path p = TabConfig.dir().resolve("banners").resolve(id + ".png");
        if (Files.isRegularFile(p)) {
            try (InputStream in = Files.newInputStream(p)) {
                NativeImage img = NativeImage.read(in);
                int w = img.getWidth();
                int h = img.getHeight();
                int frameH = Math.max(1, Math.round(w / 9f));
                int frames = (h > frameH && h % frameH == 0) ? h / frameH : 1;
                ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(ForeverTabs.MODID, "banner/" + TabConfig.sanitize(id));
                Minecraft.getInstance().getTextureManager().register(rl, new DynamicTexture(img));
                result = new CustomTex(rl, w, h, frames);
            } catch (Exception e) {
                ForeverTabs.LOG.warn("[Forever Tabs] Could not load banner {}", p, e);
            }
        }
        CUSTOM.put(id, result);
        return result;
    }
}

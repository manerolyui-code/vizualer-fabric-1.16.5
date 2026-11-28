package dev.vizualer;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Matrix4f;
import org.lwjgl.opengl.GL11;

/** Мелкие помощники для 2D-рисования и цветов. */
public final class RenderUtil {
    private static final long T0 = System.nanoTime();

    private RenderUtil() {
    }

    public static double time() {
        return (System.nanoTime() - T0) / 1.0e9;
    }

    /** HSV (все 0..1) -> 0xRRGGBB */
    public static int hsv(float h, float s, float v) {
        h = h - (float) Math.floor(h);
        float hh = h * 6f;
        int i = (int) Math.floor(hh);
        float f = hh - i;
        float p = v * (1f - s);
        float q = v * (1f - f * s);
        float t = v * (1f - (1f - f) * s);
        float r, g, b;
        switch (i % 6) {
            case 0: r = v; g = t; b = p; break;
            case 1: r = q; g = v; b = p; break;
            case 2: r = p; g = v; b = t; break;
            case 3: r = p; g = q; b = v; break;
            case 4: r = t; g = p; b = v; break;
            default: r = v; g = p; b = q; break;
        }
        return ((int) (r * 255f + 0.5f) << 16) | ((int) (g * 255f + 0.5f) << 8) | (int) (b * 255f + 0.5f);
    }

    public static float[] toHsv(int rgb) {
        float r = ((rgb >> 16) & 255) / 255f, g = ((rgb >> 8) & 255) / 255f, b = (rgb & 255) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        float d = max - min;
        float h = 0f;
        if (d > 0f) {
            if (max == r) h = ((g - b) / d) % 6f;
            else if (max == g) h = (b - r) / d + 2f;
            else h = (r - g) / d + 4f;
            h /= 6f;
            if (h < 0f) h += 1f;
        }
        float s = max == 0f ? 0f : d / max;
        return new float[]{h, s, max};
    }

    public static int lerp(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return ((int) (ar + (br - ar) * t) << 16) | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }

    /** 0xRRGGBB + alpha 0..1 -> 0xAARRGGBB */
    public static int argb(int rgb, float alpha) {
        int a = (int) (Math.max(0f, Math.min(1f, alpha)) * 255f);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    /** Умножает альфа-канал ARGB на mul. */
    public static int mulAlpha(int argb, float mul) {
        int a = (int) (((argb >>> 24) & 255) * Math.max(0f, Math.min(1f, mul)));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    public static int accent(boolean rainbow, int custom, float offset) {
        if (rainbow) return hsv((float) (time() * 0.12 + offset), 0.65f, 1f);
        return custom & 0xFFFFFF;
    }

    public static void roundRect(MatrixStack m, float fx, float fy, float fw, float fh, int r, int color) {
        int x = Math.round(fx), y = Math.round(fy), w = Math.round(fw), h = Math.round(fh);
        if (w <= 0 || h <= 0 || ((color >>> 24) & 255) == 0) return;
        r = Math.min(r, Math.min(w, h) / 2);
        if (r <= 0) {
            DrawableHelper.fill(m, x, y, x + w, y + h, color);
            return;
        }
        DrawableHelper.fill(m, x, y + r, x + w, y + h - r, color);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = (int) Math.round(r - Math.sqrt(Math.max(0.0, r * r - dy * dy)));
            DrawableHelper.fill(m, x + inset, y + i, x + w - inset, y + i + 1, color);
            DrawableHelper.fill(m, x + inset, y + h - i - 1, x + w - inset, y + h - i, color);
        }
    }

    /** Прямоугольник с градиентом (ARGB). */
    public static void gradient(MatrixStack m, float x1, float y1, float x2, float y2, int c1, int c2, boolean horizontal) {
        Matrix4f mat = m.peek().getModel();
        RenderSystem.enableBlend();
        RenderSystem.disableTexture();
        RenderSystem.defaultBlendFunc();
        RenderSystem.shadeModel(7425);
        BufferBuilder b = Tessellator.getInstance().getBuffer();
        b.begin(7, VertexFormats.POSITION_COLOR);
        int tl = c1, tr = horizontal ? c2 : c1, bl = horizontal ? c1 : c2, br = c2;
        b.vertex(mat, x1, y2, 0f).color((bl >> 16) & 255, (bl >> 8) & 255, bl & 255, (bl >>> 24) & 255).next();
        b.vertex(mat, x2, y2, 0f).color((br >> 16) & 255, (br >> 8) & 255, br & 255, (br >>> 24) & 255).next();
        b.vertex(mat, x2, y1, 0f).color((tr >> 16) & 255, (tr >> 8) & 255, tr & 255, (tr >>> 24) & 255).next();
        b.vertex(mat, x1, y1, 0f).color((tl >> 16) & 255, (tl >> 8) & 255, tl & 255, (tl >>> 24) & 255).next();
        Tessellator.getInstance().draw();
        RenderSystem.shadeModel(7424);
        RenderSystem.disableBlend();
        RenderSystem.enableTexture();
    }

    /** Scissor в GUI-координатах. Обязательно вызывать endScissor(). */
    public static void scissor(float x, float y, float w, float h) {
        MinecraftClient mc = MinecraftClient.getInstance();
        double s = mc.getWindow().getScaleFactor();
        int fbH = mc.getWindow().getFramebufferHeight();
        int sx = (int) Math.floor(x * s);
        int sw = (int) Math.ceil(w * s);
        int sy = (int) Math.floor(fbH - (y + h) * s);
        int sh = (int) Math.ceil(h * s);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(Math.max(0, sx), Math.max(0, sy), Math.max(0, sw), Math.max(0, sh));
    }

    public static void endScissor() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    public static void text(MatrixStack m, String s, float x, float y, int color) {
        MinecraftClient.getInstance().textRenderer.drawWithShadow(m, s, x, y, color);
    }

    public static void textCentered(MatrixStack m, String s, float cx, float y, int color) {
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.textRenderer.drawWithShadow(m, s, cx - mc.textRenderer.getWidth(s) / 2f, y, color);
    }

    public static int width(String s) {
        return MinecraftClient.getInstance().textRenderer.getWidth(s);
    }
}

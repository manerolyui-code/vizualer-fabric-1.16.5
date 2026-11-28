package dev.vizualer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Matrix3f;
import net.minecraft.util.math.Matrix4f;

/** Китайская соломенная шляпа (доули) на голове игрока. */
public class ChinaHatFeature extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
    private static final int SEG = 28;
    private static final float TAU = (float) (Math.PI * 2.0);
    private static final float[] BANDS = {0f, 0.34f, 0.68f, 1f};
    private static final float R = 0.62f;     // радиус полей
    private static final float APEX = -0.30f; // верхушка (вверх = минус, модель перевёрнута)
    private static final float RIM = 0.04f;   // нижний край
    private static final float Q = 1.18f;     // вогнутость профиля

    private static final float[] COS = new float[SEG + 1];
    private static final float[] SIN = new float[SEG + 1];

    static {
        for (int i = 0; i <= SEG; i++) {
            COS[i] = (float) Math.cos(i * TAU / SEG);
            SIN[i] = (float) Math.sin(i * TAU / SEG);
        }
    }

    public ChinaHatFeature(FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> context) {
        super(context);
    }

    private static float yAt(float t) {
        return RIM + (APEX - RIM) * (float) Math.pow(1.0 - t, Q);
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                       AbstractClientPlayerEntity player, float limbAngle, float limbDistance, float tickDelta,
                       float animationProgress, float headYaw, float headPitch) {
        VConfig c = VConfig.get();
        if (!c.hatEnabled || player.isInvisible() || player.isSpectator()) return;
        boolean self = player == MinecraftClient.getInstance().player;
        if (self && !c.hatSelf) return;
        if (!self && !c.hatOthers) return;

        VertexConsumer vc = vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(HatTexture.get()));
        matrices.push();
        this.getContextModel().head.rotate(matrices);
        boolean helmet = !player.getEquippedStack(EquipmentSlot.HEAD).isEmpty();
        matrices.translate(0.0, -0.5 - (helmet ? 0.07 : 0.0) + 0.02, 0.0);
        float s = c.hatScale;
        matrices.scale(s, s, s);

        MatrixStack.Entry entry = matrices.peek();
        Matrix4f mat = entry.getModel();
        Matrix3f nor = entry.getNormal();
        float time = (float) RenderUtil.time();
        float dY = RIM - APEX;

        for (int k = 0; k < BANDS.length - 1; k++) {
            float t0 = BANDS[k], t1 = BANDS[k + 1];
            float r0 = R * t0, r1 = R * t1;
            float y0 = yAt(t0), y1 = yAt(t1);
            for (int i = 0; i < SEG; i++) {
                int j = i + 1;
                vertex(vc, mat, nor, c, r0 * COS[i], y0, r0 * SIN[i], (float) i / SEG, t0, i, t0, time, light, dY);
                vertex(vc, mat, nor, c, r0 * COS[j], y0, r0 * SIN[j], (float) j / SEG, t0, j, t0, time, light, dY);
                vertex(vc, mat, nor, c, r1 * COS[j], y1, r1 * SIN[j], (float) j / SEG, t1, j, t1, time, light, dY);
                vertex(vc, mat, nor, c, r1 * COS[i], y1, r1 * SIN[i], (float) i / SEG, t1, i, t1, time, light, dY);
            }
        }
        matrices.pop();
    }

    private static void vertex(VertexConsumer vc, Matrix4f mat, Matrix3f nor, VConfig c,
                               float x, float y, float z, float u, float v, int seg, float t, float time, int light, float dY) {
        int rgb;
        if (c.hatColorMode == 1) {
            rgb = c.hatColor;
        } else if (c.hatColorMode == 2) {
            rgb = RenderUtil.hsv(seg / (float) SEG + time * 0.15f + t * 0.25f, 0.7f, 1f);
        } else {
            rgb = 0xFFFFFF;
        }
        float cr = ((rgb >> 16) & 255) / 255f, cg = ((rgb >> 8) & 255) / 255f, cb = (rgb & 255) / 255f;
        float nx = COS[seg] * dY, ny = -R, nz = SIN[seg] * dY;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        vc.vertex(mat, x, y, z).color(cr, cg, cb, 1.0f).texture(u, v)
                .overlay(OverlayTexture.DEFAULT_UV).light(light).normal(nor, nx / len, ny / len, nz / len).next();
    }

    /** Текстура соломы, рисуется кодом при первом использовании. */
    public static final class HatTexture {
        private static final Identifier ID = new Identifier("vizualer", "dynamic/hat");
        private static boolean ready = false;

        private HatTexture() {
        }

        public static Identifier get() {
            if (!ready) {
                ready = true;
                build();
            }
            return ID;
        }

        private static void build() {
            NativeImage img = new NativeImage(64, 64, false);
            for (int y = 0; y < 64; y++) {
                for (int x = 0; x < 64; x++) {
                    int rgb = pixel(x, y);
                    int abgr = 0xFF000000 | ((rgb & 0xFF) << 16) | (rgb & 0xFF00) | ((rgb >> 16) & 0xFF);
                    img.setPixelColor(x, y, abgr);
                }
            }
            MinecraftClient.getInstance().getTextureManager().registerTexture(ID, new NativeImageBackedTexture(img));
        }

        private static int shade(int rgb, float f) {
            int r = Math.min(255, (int) (((rgb >> 16) & 255) * f));
            int g = Math.min(255, (int) (((rgb >> 8) & 255) * f));
            int b = Math.min(255, (int) ((rgb & 255) * f));
            return (r << 16) | (g << 8) | b;
        }

        private static int pixel(int x, int y) {
            if (y < 4) return 0xE0B040;                       // золотой шпиль
            if (y == 59) return 0xE0B040;                     // золотая линия
            if (y > 59) return 0xA82222;                      // красная окантовка
            boolean a = (((x >> 2) + (y >> 1)) & 1) == 0;     // плетение
            int base = a ? 0xE8C77A : 0xC4994A;
            if ((x & 3) == 0) base = shade(base, 0.88f);
            if (((x * 7 + y * 13) % 11) == 0) base = shade(base, 1.07f);
            return base;
        }
    }
}

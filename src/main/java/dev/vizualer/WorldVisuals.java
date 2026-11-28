package dev.vizualer;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.Vector4f;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Matrix4f;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Всё, что рисуется в мире: обводка блока, круги при прыжке, рамки друзей. */
public final class WorldVisuals {
    private static Matrix4f view;
    private static Matrix4f proj;
    public static double camX, camY, camZ;

    private static final class Ring {
        double x, y, z;
        float start, dur, maxR, thick;
    }

    private interface Col {
        int at(double x, double y, double z);
    }

    private static final List<Ring> rings = new ArrayList<>();
    private static boolean wasOnGround = true;
    private static int airTicks = 0;
    private static double gx, gy, gz;

    private static Box curBox;
    private static float fade = 0f;
    private static VoxelShape lastShape;
    private static BlockPos lastPos;
    private static long lastNs = System.nanoTime();

    private WorldVisuals() {
    }

    public static void register() {
        // отключаем ванильную обводку, когда включена наша
        WorldRenderEvents.BEFORE_BLOCK_OUTLINE.register((ctx, hit) -> !VConfig.get().outlineEnabled);
        WorldRenderEvents.LAST.register(WorldVisuals::onLast);
    }

    public static void reset() {
        rings.clear();
        wasOnGround = true;
        airTicks = 0;
        fade = 0f;
        curBox = null;
    }

    // ------------------------------------------------------------ проекция мир -> экран
    public static float[] project(double wx, double wy, double wz) {
        if (view == null || proj == null) return null;
        MinecraftClient mc = MinecraftClient.getInstance();
        Vector4f v = new Vector4f((float) (wx - camX), (float) (wy - camY), (float) (wz - camZ), 1.0f);
        v.transform(view);
        v.transform(proj);
        float w = v.getW();
        if (w <= 0.05f) return null;
        float nx = v.getX() / w, ny = v.getY() / w;
        if (nx < -1.3f || nx > 1.3f || ny < -1.3f || ny > 1.3f) return null;
        int sw = mc.getWindow().getScaledWidth(), sh = mc.getWindow().getScaledHeight();
        return new float[]{(nx * 0.5f + 0.5f) * sw, (1f - (ny * 0.5f + 0.5f)) * sh};
    }

    // ------------------------------------------------------------ тик: прыжки
    public static void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (p == null) return;
        VConfig c = VConfig.get();
        boolean onGround = p.isOnGround();
        if (onGround) {
            gx = p.getX();
            gy = p.getY();
            gz = p.getZ();
        }
        boolean skip = p.isTouchingWater() || p.isInLava() || p.hasVehicle() || p.abilities.flying || p.isSpectator();
        if (!skip) {
            if (wasOnGround && !onGround && p.getVelocity().y > 0.1) {
                if (c.jumpCircle) addRing(gx, gy, gz, c.jumpCircleSize, c.jumpCircleTime, c.jumpCircleThick);
                ParticleFx.jumpBurst(gx, gy, gz);
            }
            if (!wasOnGround && onGround && airTicks >= 6 && c.jumpCircle && c.jumpCircleLanding) {
                addRing(p.getX(), p.getY(), p.getZ(), c.jumpCircleSize * 0.65f, c.jumpCircleTime * 0.8f, c.jumpCircleThick * 0.8f);
            }
        }
        airTicks = onGround ? 0 : airTicks + 1;
        wasOnGround = onGround;
    }

    private static void addRing(double x, double y, double z, float maxR, float seconds, float thick) {
        Ring r = new Ring();
        r.x = x;
        r.y = y;
        r.z = z;
        r.start = VizualerClient.ticks;
        r.dur = Math.max(6f, seconds * 20f);
        r.maxR = maxR;
        r.thick = thick;
        rings.add(r);
        if (rings.size() > 12) rings.remove(0);
    }

    // ------------------------------------------------------------ отрисовка
    private static void onLast(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) return;
        view = ctx.matrixStack().peek().getModel().copy();
        proj = ctx.projectionMatrix().copy();
        Vec3d cam = ctx.camera().getPos();
        camX = cam.x;
        camY = cam.y;
        camZ = cam.z;
        float td = ctx.tickDelta();
        VConfig c = VConfig.get();

        boolean doOutline = c.outlineEnabled && ctx.blockOutlines() && !mc.options.hudHidden;
        boolean any = doOutline || fade > 0f || !rings.isEmpty() || (c.friendsEnabled && c.friendsBox && !c.friends.isEmpty());
        if (!any) return;

        setup3D();
        try {
            if (c.outlineEnabled && !mc.options.hudHidden) drawOutline(mc, c, doOutline);
            drawRings(c, td);
            drawFriendBoxes(mc, c, td);
        } finally {
            end3D();
        }
    }

    private static void setup3D() {
        RenderSystem.pushMatrix();
        RenderSystem.matrixMode(5888);
        RenderSystem.loadIdentity();
        RenderSystem.multMatrix(view);
        RenderSystem.scalef(0.9996f, 0.9996f, 0.9996f);
        RenderSystem.disableTexture();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableAlphaTest();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(515);
        RenderSystem.depthMask(false);
        RenderSystem.disableFog();
    }

    private static void end3D() {
        RenderSystem.depthMask(true);
        RenderSystem.enableAlphaTest();
        RenderSystem.enableCull();
        RenderSystem.enableTexture();
        RenderSystem.disableBlend();
        RenderSystem.lineWidth(1.0f);
        RenderSystem.popMatrix();
    }

    private static void vtx(BufferBuilder b, double x, double y, double z, int argb) {
        b.vertex(x - camX, y - camY, z - camZ)
                .color((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, (argb >>> 24) & 255).next();
    }

    private static void line(BufferBuilder b, Col col, double x1, double y1, double z1, double x2, double y2, double z2) {
        vtx(b, x1, y1, z1, col.at(x1, y1, z1));
        vtx(b, x2, y2, z2, col.at(x2, y2, z2));
    }

    private static void boxLines(BufferBuilder b, Col col, Box bx) {
        double x1 = bx.minX, y1 = bx.minY, z1 = bx.minZ, x2 = bx.maxX, y2 = bx.maxY, z2 = bx.maxZ;
        line(b, col, x1, y1, z1, x2, y1, z1);
        line(b, col, x1, y1, z2, x2, y1, z2);
        line(b, col, x1, y2, z1, x2, y2, z1);
        line(b, col, x1, y2, z2, x2, y2, z2);
        line(b, col, x1, y1, z1, x1, y2, z1);
        line(b, col, x2, y1, z1, x2, y2, z1);
        line(b, col, x1, y1, z2, x1, y2, z2);
        line(b, col, x2, y1, z2, x2, y2, z2);
        line(b, col, x1, y1, z1, x1, y1, z2);
        line(b, col, x2, y1, z1, x2, y1, z2);
        line(b, col, x1, y2, z1, x1, y2, z2);
        line(b, col, x2, y2, z1, x2, y2, z2);
    }

    private static int setA(int argb, float a) {
        return (((int) (Math.max(0f, Math.min(1f, a)) * 255f)) << 24) | (argb & 0xFFFFFF);
    }

    private static void quad(BufferBuilder b, Col col, float a, double x1, double y1, double z1, double x2, double y2, double z2,
                             double x3, double y3, double z3, double x4, double y4, double z4) {
        vtx(b, x1, y1, z1, setA(col.at(x1, y1, z1), a));
        vtx(b, x2, y2, z2, setA(col.at(x2, y2, z2), a));
        vtx(b, x3, y3, z3, setA(col.at(x3, y3, z3), a));
        vtx(b, x4, y4, z4, setA(col.at(x4, y4, z4), a));
    }

    private static void boxFill(BufferBuilder b, Col col, float a, Box bx) {
        double x1 = bx.minX, y1 = bx.minY, z1 = bx.minZ, x2 = bx.maxX, y2 = bx.maxY, z2 = bx.maxZ;
        quad(b, col, a, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2);
        quad(b, col, a, x1, y2, z1, x2, y2, z1, x2, y2, z2, x1, y2, z2);
        quad(b, col, a, x1, y1, z1, x2, y1, z1, x2, y2, z1, x1, y2, z1);
        quad(b, col, a, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2);
        quad(b, col, a, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1);
        quad(b, col, a, x2, y1, z1, x2, y1, z2, x2, y2, z2, x2, y2, z1);
    }

    private static Box lerpBox(Box a, Box b, float k) {
        return new Box(
                a.minX + (b.minX - a.minX) * k, a.minY + (b.minY - a.minY) * k, a.minZ + (b.minZ - a.minZ) * k,
                a.maxX + (b.maxX - a.maxX) * k, a.maxY + (b.maxY - a.maxY) * k, a.maxZ + (b.maxZ - a.maxZ) * k);
    }

    // ------------------------------------------------------------ обводка блока
    private static int outlineColor(VConfig c, HudOverlays.CropInfo ci, double x, double y, double z, float alpha) {
        double t = RenderUtil.time();
        int rgb;
        float a = alpha;
        if (ci != null) {
            float p = 0.5f + 0.5f * (float) Math.sin(t * 4.0);
            rgb = ci.ripe ? RenderUtil.lerp(0x22E55E, 0xB6FFCB, p * 0.5f) : RenderUtil.lerp(0xFFB020, 0xFFE08A, p * 0.5f);
        } else if (c.outlineMode == 0) {
            rgb = c.outlineColor;
        } else if (c.outlineMode == 1) {
            rgb = RenderUtil.hsv((float) (t * 0.12 * c.outlineSpeed + (x + y + z) * 0.12), 0.75f, 1f);
        } else if (c.outlineMode == 2) {
            float p = 0.5f + 0.5f * (float) Math.sin(t * 3.0 * c.outlineSpeed);
            rgb = RenderUtil.lerp(c.outlineColor, 0xFFFFFF, p * 0.7f);
            a *= 0.55f + 0.45f * p;
        } else {
            float p = 0.5f + 0.5f * (float) Math.sin(t * 1.5 * c.outlineSpeed + (x + y + z) * 0.8);
            rgb = RenderUtil.lerp(c.outlineColor, c.outlineColor2, p);
        }
        return RenderUtil.argb(rgb, a);
    }

    private static void drawOutline(MinecraftClient mc, VConfig c, boolean allowTarget) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNs) / 1.0e9f);
        lastNs = now;

        boolean has = false;
        HitResult hit = mc.crosshairTarget;
        if (allowTarget && hit != null && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos bp = ((BlockHitResult) hit).getBlockPos();
            BlockState st = mc.world.getBlockState(bp);
            if (!st.isAir() && mc.world.getWorldBorder().contains(bp)) {
                VoxelShape shape = st.getOutlineShape(mc.world, bp);
                if (!shape.isEmpty()) {
                    has = true;
                    lastShape = shape;
                    lastPos = bp;
                    Box target = shape.getBoundingBox().offset(bp);
                    float k = 1f - (float) Math.exp(-18f * dt);
                    if (curBox == null || fade < 0.05f || c.outlineAnim == 0) curBox = target;
                    else curBox = lerpBox(curBox, target, k);
                }
            }
        }
        fade = has ? Math.min(1f, fade + dt * 9f) : Math.max(0f, fade - dt * 7f);
        if (fade <= 0.01f || lastShape == null || lastPos == null || curBox == null) return;

        final HudOverlays.CropInfo ci = c.outlineCrops ? HudOverlays.cropAt(mc.world, lastPos) : null;
        final float alpha = fade * (c.outlineAlpha / 100f);
        final Col col = (x, y, z) -> outlineColor(c, ci, x, y, z, alpha);
        final BlockPos bp = lastPos;
        final VoxelShape shape = lastShape;
        final boolean slide = c.outlineAnim == 1;
        final Box box = curBox;
        final double ox = bp.getX(), oy = bp.getY(), oz = bp.getZ();

        BufferBuilder b = Tessellator.getInstance().getBuffer();

        // заливка граней
        if (c.outlineFill > 0) {
            float fa = (c.outlineFill / 100f) * 0.5f;
            Col fcol = (x, y, z) -> outlineColor(c, ci, x, y, z, fade);
            b.begin(7, VertexFormats.POSITION_COLOR);
            if (slide) {
                boxFill(b, fcol, fa, box.expand(0.003));
            } else {
                for (Box part : shape.getBoundingBoxes()) {
                    boxFill(b, fcol, fa, part.offset(bp).expand(0.003));
                }
            }
            Tessellator.getInstance().draw();
        }

        // свечение + линии
        for (int pass = c.outlineGlow ? 0 : 1; pass < 2; pass++) {
            final float mul = pass == 0 ? 0.22f : 1f;
            Col pcol = (x, y, z) -> setA(col.at(x, y, z), ((col.at(x, y, z) >>> 24) / 255f) * mul);
            RenderSystem.lineWidth(pass == 0 ? c.outlineWidth * 2.6f : c.outlineWidth);
            b.begin(1, VertexFormats.POSITION_COLOR);
            if (slide) {
                boxLines(b, pcol, box);
            } else {
                shape.forEachEdge((x1, y1, z1, x2, y2, z2) ->
                        line(b, pcol, ox + x1, oy + y1, oz + z1, ox + x2, oy + y2, oz + z2));
            }
            Tessellator.getInstance().draw();
        }
    }

    // ------------------------------------------------------------ круги при прыжке
    private static int ringColor(VConfig c, double ang, float now) {
        if (c.jumpCircleMode == 1) {
            return RenderUtil.hsv((float) (ang / (Math.PI * 2.0)) + now * 0.015f, 0.7f, 1f);
        }
        return c.jumpCircleColor;
    }

    private static void drawRings(VConfig c, float td) {
        if (rings.isEmpty()) return;
        float now = VizualerClient.ticks + td;
        Iterator<Ring> it = rings.iterator();
        while (it.hasNext()) {
            Ring r = it.next();
            if ((now - r.start) / r.dur >= 1f) it.remove();
        }
        if (rings.isEmpty()) return;

        final int seg = 72;
        BufferBuilder b = Tessellator.getInstance().getBuffer();
        b.begin(7, VertexFormats.POSITION_COLOR);
        for (Ring r : rings) {
            float age = Math.max(0f, (now - r.start) / r.dur);
            float e = 1f - (1f - age) * (1f - age) * (1f - age);
            float radius = 0.2f + (r.maxR - 0.2f) * e;
            float alpha = (float) Math.pow(1f - age, 1.3);
            float w = r.thick * (0.5f + 0.5f * (1f - age));
            float inner = Math.max(0.02f, radius - w);
            float outer = radius + w * 0.45f;
            double y = r.y + 0.02;
            for (int i = 0; i < seg; i++) {
                double a0 = i * Math.PI * 2.0 / seg, a1 = (i + 1) * Math.PI * 2.0 / seg;
                double c0 = Math.cos(a0), s0 = Math.sin(a0), c1 = Math.cos(a1), s1 = Math.sin(a1);
                int rgb0 = ringColor(c, a0, now), rgb1 = ringColor(c, a1, now);
                int mid0 = RenderUtil.argb(rgb0, alpha * 0.9f), mid1 = RenderUtil.argb(rgb1, alpha * 0.9f);
                int edge0 = RenderUtil.argb(rgb0, 0f), edge1 = RenderUtil.argb(rgb1, 0f);
                // внутренняя часть (прозрачный -> яркий)
                vtx(b, r.x + c0 * inner, y, r.z + s0 * inner, edge0);
                vtx(b, r.x + c1 * inner, y, r.z + s1 * inner, edge1);
                vtx(b, r.x + c1 * radius, y, r.z + s1 * radius, mid1);
                vtx(b, r.x + c0 * radius, y, r.z + s0 * radius, mid0);
                // внешняя часть (яркий -> прозрачный)
                vtx(b, r.x + c0 * radius, y, r.z + s0 * radius, mid0);
                vtx(b, r.x + c1 * radius, y, r.z + s1 * radius, mid1);
                vtx(b, r.x + c1 * outer, y, r.z + s1 * outer, edge1);
                vtx(b, r.x + c0 * outer, y, r.z + s0 * outer, edge0);
            }
        }
        Tessellator.getInstance().draw();
    }

    // ------------------------------------------------------------ рамки друзей (с проверкой глубины: сквозь стены не видно)
    private static void drawFriendBoxes(MinecraftClient mc, VConfig c, float td) {
        if (!c.friendsEnabled || !c.friendsBox || c.friends.isEmpty()) return;
        List<Box> boxes = new ArrayList<>();
        for (AbstractClientPlayerEntity p : mc.world.getPlayers()) {
            if (p == mc.player || p.isInvisible() || p.isSpectator() || !Friends.isFriend(p)) continue;
            if (p.squaredDistanceTo(camX, camY, camZ) > 64.0 * 64.0) continue;
            double x = MathHelper.lerp(td, p.prevX, p.getX());
            double y = MathHelper.lerp(td, p.prevY, p.getY());
            double z = MathHelper.lerp(td, p.prevZ, p.getZ());
            boxes.add(p.getBoundingBox().offset(x - p.getX(), y - p.getY(), z - p.getZ()).expand(0.04));
        }
        if (boxes.isEmpty()) return;
        final int rgb = c.friendsColor;
        float pulse = 0.75f + 0.25f * (float) Math.sin(RenderUtil.time() * 3.0);
        BufferBuilder b = Tessellator.getInstance().getBuffer();

        final int fillCol = RenderUtil.argb(rgb, 1f);
        b.begin(7, VertexFormats.POSITION_COLOR);
        for (Box bx : boxes) boxFill(b, (x, y, z) -> fillCol, 0.14f * pulse, bx);
        Tessellator.getInstance().draw();

        final int lineCol = RenderUtil.argb(rgb, 0.95f);
        RenderSystem.lineWidth(2.5f);
        b.begin(1, VertexFormats.POSITION_COLOR);
        for (Box bx : boxes) boxLines(b, (x, y, z) -> lineCol, bx);
        Tessellator.getInstance().draw();
    }
}

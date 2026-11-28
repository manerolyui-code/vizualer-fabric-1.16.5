package dev.vizualer;

import dev.vizualer.gui.VizualerScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendereregistry.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.event.client.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.text.LiteralText;
import net.minecraft.util.ActionResult;

/** Точка входа Vizualer. */
public class VizualerClient implements ClientModInitializer {
    public static long ticks = 0;
    private static boolean mediaOn = false;

    @Override
    public void onInitializeClient() {
        VConfig.load();
        MediaTracker.setMode(VConfig.get().musicSource);

        ClientTickEvents.END_CLIENT_TICK.register(VizualerClient::tick);
        HudRenderCallback.EVENT.register(VizualerClient::hud);
        WorldVisuals.register();

        // китайская шляпа на всех игроков
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((entityType, entityRenderer, helper) -> {
            if (entityRenderer instanceof PlayerEntityRenderer) {
                helper.register(new ChinaHatFeature((PlayerEntityRenderer) entityRenderer));
            }
        });

        // удар: партиклы, звук, защита друзей
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (!world.isClient) return ActionResult.PASS;
            VConfig c = VConfig.get();
            if (c.friendsEnabled && c.friendsNoHit && Friends.isFriend(entity)) {
                player.sendMessage(new LiteralText("\u00a7aЭто ваш друг: удар отменён"), true);
                return ActionResult.FAIL;
            }
            if (entity instanceof LivingEntity) {
                if (c.hitEnabled) ParticleFx.hit(entity);
                Sfx.hit();
            }
            return ActionResult.PASS;
        });

        Runtime.getRuntime().addShutdownHook(new Thread(MediaTracker::stop));
    }

    private static void tick(MinecraftClient mc) {
        ticks++;
        VConfig c = VConfig.get();
        boolean inWorld = mc.player != null && mc.world != null;

        boolean wantMedia = inWorld && c.islandEnabled && c.islandMusic;
        if (wantMedia != mediaOn) {
            mediaOn = wantMedia;
            if (wantMedia) MediaTracker.start();
            else MediaTracker.stop();
        }
        MediaTracker.setMode(c.musicSource);

        if (!inWorld) {
            WorldVisuals.reset();
            return;
        }
        CameraControl.tick(mc);
        ParticleFx.tick(mc);
        WorldVisuals.tick(mc);
        HudOverlays.tick(mc);
    }

    private static void hud(MatrixStack m, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null || mc.options.hudHidden) return;
        IslandHud.render(m, tickDelta);
        HudOverlays.render(m, tickDelta);
    }

    /** Вызывается из KeyboardMixin. true = событие поглощено. */
    public static boolean onKey(int key, int action) {
        if (action != 1) return false; // только нажатие
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.currentScreen != null) return false;
        VConfig c = VConfig.get();
        if (key == c.menuKey) {
            mc.openScreen(new VizualerScreen());
            return true;
        }
        if (c.friendsEnabled && key == c.friendKey && Friends.tryMarkTarget(mc)) {
            return true;
        }
        if (c.spinKey > 0 && key == c.spinKey) {
            c.camSpin = !c.camSpin;
            VConfig.save();
            mc.player.sendMessage(new LiteralText(c.camSpin ? "\u00a7aАвто-вращение камеры: вкл" : "\u00a7cАвто-вращение камеры: выкл"), true);
            return true;
        }
        return false;
    }
}

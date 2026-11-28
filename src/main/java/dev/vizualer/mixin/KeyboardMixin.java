package dev.vizualer.mixin;

import dev.vizualer.VizualerClient;
import net.minecraft.client.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ловит нажатия: открытие меню, метка друга. */
@Mixin(Keyboard.class)
public class KeyboardMixin {
    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    private void vizualer$onKey(long window, int key, int scancode, int action, int modifiers, CallbackInfo ci) {
        if (VizualerClient.onKey(key, action)) {
            ci.cancel();
        }
    }
}

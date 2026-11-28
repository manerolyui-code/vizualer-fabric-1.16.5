package dev.vizualer.mixin;

import dev.vizualer.CameraControl;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Во время свободного обзора мышь вращает камеру, а не игрока. */
@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true)
    private void vizualer$look(double cursorDeltaX, double cursorDeltaY, CallbackInfo ci) {
        if (CameraControl.freeLookActive && (Object) this instanceof ClientPlayerEntity) {
            CameraControl.rotate(cursorDeltaX, cursorDeltaY);
            ci.cancel();
        }
    }
}

package com.pvpvisuals.mixin;

import com.pvpvisuals.Config;
import net.minecraft.client.render.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class AspectRatioMixin {
    @Shadow
    public abstract float getFarPlaneDistance();

    @Inject(method = "getBasicProjectionMatrix", at = @At("HEAD"), cancellable = true, require = 0)
    private void goldi$aspectRatio(float fovDegrees, CallbackInfoReturnable<Matrix4f> cir) {
        if (!Config.ASPECT_RATIO.enabled) return;
        Matrix4f m = new Matrix4f();
        m.perspective(fovDegrees * ((float) Math.PI / 180f), Config.aspectRatioValue(), 0.05f, this.getFarPlaneDistance());
        cir.setReturnValue(m);
    }
}

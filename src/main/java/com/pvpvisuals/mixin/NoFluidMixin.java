package com.pvpvisuals.mixin;

import com.pvpvisuals.Config;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameOverlayRenderer.class)
public class NoFluidMixin {
    @Inject(method = "renderUnderwaterOverlay", at = @At("HEAD"), cancellable = true, require = 0)
    private static void goldi$noUnderwater(CallbackInfo ci) {
        if (Config.NO_FLUID.enabled) ci.cancel();
    }

    @Inject(method = "renderFireOverlay", at = @At("HEAD"), cancellable = true, require = 0)
    private static void goldi$lowFire(CallbackInfo ci) {
        if (Config.LOW_FIRE.enabled) ci.cancel();
    }
}

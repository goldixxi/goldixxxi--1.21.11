package com.pvpvisuals.mixin;

import com.pvpvisuals.Config;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPlayerEntity.class)
public class WaterVisibilityMixin {
    @Inject(method = "getUnderwaterVisibility", at = @At("HEAD"), cancellable = true, require = 0)
    private void goldi$clearWater(CallbackInfoReturnable<Float> cir) {
        if (Config.NO_FLUID.enabled) cir.setReturnValue(1.0f);
    }
}

package com.pvpvisuals.mixin;

import com.pvpvisuals.Config;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
public class HeldItemRendererMixin {
    @Inject(method = "applyEquipOffset", at = @At("TAIL"), require = 0)
    private void goldi$handTransform(MatrixStack matrices, Arm arm, float equipProgress, CallbackInfo ci) {
        if (!Config.SWING_ANIM.enabled) return;
        float dir = arm == Arm.RIGHT ? 1f : -1f;
        matrices.translate(Config.handX * dir, Config.handY, Config.handZ);
        float sc = Config.handScale;
        matrices.scale(sc, sc, sc);
    }
}

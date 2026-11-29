package com.pvpvisuals;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.text.Text;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.ActionResult;
import org.lwjgl.glfw.GLFW;

public class PvpVisualsClient implements ClientModInitializer {
    private static KeyBinding openKey;

    @Override
    public void onInitializeClient() {
        Config.load();
        Hud.loadPositions();

        openKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.goldi.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, KeyBinding.Category.MISC));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (openKey.wasPressed()) {
                if (mc.currentScreen == null) mc.setScreen(new GoldiScreen());
            }
            Automation.tick(mc);
        });

        HudRenderCallback.EVENT.register(Hud::render);
        WorldVisuals.init();

        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof HandledScreen<?>) {
                ScreenMouseEvents.allowMouseScroll(screen).register(
                        (s, mx, my, ha, va) -> Automation.onScroll(client, s));
            }
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommandManager.literal("gps")
                    .then(ClientCommandManager.literal("off").executes(ctx -> {
                        Config.gpsActive = false;
                        Config.save();
                        ctx.getSource().sendFeedback(Text.literal("[goldi] GPS OFF"));
                        return 1;
                    }))
                    .then(ClientCommandManager.argument("x", IntegerArgumentType.integer())
                            .then(ClientCommandManager.argument("z", IntegerArgumentType.integer())
                                    .executes(ctx -> {
                                        Config.gpsX = IntegerArgumentType.getInteger(ctx, "x");
                                        Config.gpsZ = IntegerArgumentType.getInteger(ctx, "z");
                                        Config.gpsActive = true;
                                        Config.GPS.enabled = true;
                                        Config.save();
                                        ctx.getSource().sendFeedback(Text.literal("[goldi] GPS -> " + Config.gpsX + ", " + Config.gpsZ));
                                        return 1;
                                    }))));
        });

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClient() && entity instanceof LivingEntity le) {
                WorldVisuals.onHit(world, entity);
                Hud.setTarget(le);
            }
            return ActionResult.PASS;
        });
    }
}

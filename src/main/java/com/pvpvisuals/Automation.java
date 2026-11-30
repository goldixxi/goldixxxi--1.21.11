package com.pvpvisuals;

import com.pvpvisuals.mixin.HandledScreenAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.InputUtil;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public final class Automation {
    private static boolean tapeActive, fullbrightApplied;
    private static final Set<Integer> VISITED = new HashSet<>();

    private Automation() {}

    public static void tick(MinecraftClient mc) {
        Hud.tick(mc);
        Locator.tick(mc);
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null) {
            tapeActive = false;
            fullbrightApplied = false;
            return;
        }

        handleBinds(mc, p);

        if (Config.AUTO_RESPAWN.enabled && mc.currentScreen instanceof DeathScreen) {
            p.requestRespawn();
        }

        if (Config.SPRINT.enabled && mc.currentScreen == null && mc.options.forwardKey.isPressed()
                && !p.isSneaking() && !p.horizontalCollision && !p.isUsingItem()
                && p.getHungerManager().getFoodLevel() > 6) {
            p.setSprinting(true);
        }

        // Remove negative visual effects (Blindness, Darkness, Nausea)
        if (Config.NO_BAD_FX.enabled) {
            p.removeStatusEffect(StatusEffects.BLINDNESS);
            p.removeStatusEffect(StatusEffects.DARKNESS);
            p.removeStatusEffect(StatusEffects.NAUSEA);
        }

        // Fullbright
        if (Config.FULLBRIGHT.enabled) {
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 260, 0, false, false, false));
            fullbrightApplied = true;
        } else if (fullbrightApplied) {
            p.removeStatusEffect(StatusEffects.NIGHT_VISION);
            fullbrightApplied = false;
        }

        if (Config.OPTIMIZATION.enabled && mc.options.getEntityShadows().getValue()) {
            mc.options.getEntityShadows().setValue(false);
        }

        tapeMouse(mc, p);
        dragScroller(mc, p);
    }

    private static void handleBinds(MinecraftClient mc, ClientPlayerEntity p) {
        long h = mc.getWindow().getHandle();
        for (Config.Module m : Config.ALL) {
            if (m.bind < 0 || m.placeholder || m.isOption()) {
                m.bindDown = false;
                continue;
            }
            boolean down = m.bind >= 1000
                    ? GLFW.glfwGetMouseButton(h, m.bind - 1000) == GLFW.GLFW_PRESS
                    : InputUtil.isKeyPressed(mc.getWindow(), m.bind);
            if (down && !m.bindDown && mc.currentScreen == null) {
                if (m.action) {
                    if (m.enabled) runAction(m, mc, p);
                } else {
                    m.enabled = !m.enabled;
                    p.sendMessage(Text.literal("[goldy] " + m.name + ": " + (m.enabled ? "ON" : "OFF")), true);
                }
            }
            m.bindDown = down;
        }
    }

    private static void runAction(Config.Module m, MinecraftClient mc, ClientPlayerEntity p) {
        if (m == Config.ELYTRA_SWAP) elytraSwap(mc, p);
        else if (m == Config.ITEM_SWAP) itemSwap(mc, p);
        else if (m == Config.CLICK_PEARL) clickPearl(mc, p);
        else if (m == Config.MACRO) runMacro(p);
    }

    private static void runMacro(ClientPlayerEntity p) {
        if (p.networkHandler == null || Config.macroMessage == null) return;
        String msg = Config.macroMessage.trim();
        if (msg.isEmpty()) return;
        if (msg.startsWith("/")) {
            String cmd = msg.substring(1).trim();
            if (!cmd.isEmpty()) p.networkHandler.sendChatCommand(cmd);
        } else {
            p.networkHandler.sendChatMessage(msg);
        }
    }

    // ---------- Click Pearl ----------
    private static void clickPearl(MinecraftClient mc, ClientPlayerEntity p) {
        if (mc.interactionManager == null) return;
        if (p.getOffHandStack().isOf(Items.ENDER_PEARL)) {
            mc.interactionManager.interactItem(p, Hand.OFF_HAND);
            p.swingHand(Hand.OFF_HAND);
            return;
        }
        var inv = p.getInventory();
        for (int i = 0; i < 9; i++) {
            if (inv.getStack(i).isOf(Items.ENDER_PEARL)) {
                int prev = inv.getSelectedSlot();
                inv.setSelectedSlot(i);
                mc.interactionManager.interactItem(p, Hand.MAIN_HAND);
                p.swingHand(Hand.MAIN_HAND);
                inv.setSelectedSlot(prev);
                return;
            }
        }
        p.sendMessage(Text.literal("[goldy] Ender Pearl not found in hotbar"), true);
    }

    private static void tapeMouse(MinecraftClient mc, ClientPlayerEntity p) {
        boolean on = Config.TAPE_MOUSE.enabled && mc.currentScreen == null && mc.interactionManager != null;
        if (!on) {
            if (tapeActive) {
                mc.options.attackKey.setPressed(false);
                tapeActive = false;
            }
            return;
        }
        HitResult hr = mc.crosshairTarget;
        if (hr instanceof EntityHitResult ehr && ehr.getEntity() instanceof LivingEntity le && le.isAlive()) {
            if (tapeActive) {
                mc.options.attackKey.setPressed(false);
                tapeActive = false;
            }
            if (p.getAttackCooldownProgress(0f) >= 0.92f) {
                mc.interactionManager.attackEntity(p, ehr.getEntity());
                p.swingHand(Hand.MAIN_HAND);
            }
        } else {
            mc.options.attackKey.setPressed(true);
            tapeActive = true;
        }
    }

    private static void dragScroller(MinecraftClient mc, ClientPlayerEntity p) {
        Screen s = mc.currentScreen;
        if (!Config.ITEM_SCROLLER.enabled || !(s instanceof HandledScreen<?> hs) || mc.interactionManager == null) {
            VISITED.clear();
            return;
        }
        long h = mc.getWindow().getHandle();
        boolean shift = InputUtil.isKeyPressed(mc.getWindow(), GLFW.GLFW_KEY_LEFT_SHIFT) || InputUtil.isKeyPressed(mc.getWindow(), GLFW.GLFW_KEY_RIGHT_SHIFT);
        boolean down = GLFW.glfwGetMouseButton(h, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (shift && down) {
            Slot slot = ((HandledScreenAccessor) (Object) hs).getFocusedSlot();
            if (slot != null && slot.hasStack() && VISITED.add(slot.id)) {
                mc.interactionManager.clickSlot(hs.getScreenHandler().syncId, slot.id, 0, SlotActionType.QUICK_MOVE, p);
            }
        } else {
            VISITED.clear();
        }
    }

    public static boolean onScroll(MinecraftClient mc, Screen s) {
        if (!Config.ITEM_SCROLLER.enabled || mc.player == null || mc.interactionManager == null) return true;
        if (!(s instanceof HandledScreen<?> hs)) return true;
        Slot slot = ((HandledScreenAccessor) (Object) hs).getFocusedSlot();
        if (slot == null || !slot.hasStack()) return true;
        mc.interactionManager.clickSlot(hs.getScreenHandler().syncId, slot.id, 0, SlotActionType.QUICK_MOVE, mc.player);
        return false;
    }

    private static boolean matchesType(ItemStack s, int type) {
        if (s.isEmpty()) return false;
        return switch (type) {
            case 0 -> s.isOf(Items.TOTEM_OF_UNDYING);
            case 1 -> s.isOf(Items.GOLDEN_APPLE);
            case 2 -> s.isOf(Items.ENCHANTED_GOLDEN_APPLE);
            default -> {
                if (s.isOf(Items.PLAYER_HEAD)) yield true;
                String n = s.getName().getString().toLowerCase(Locale.ROOT);
                yield n.contains("сфер") || n.contains("sphere");
            }
        };
    }

    private static void itemSwap(MinecraftClient mc, ClientPlayerEntity p) {
        if (mc.interactionManager == null) return;
        int item1 = Config.SWAP_ITEM.index;
        int item2 = Config.SWAP_ITEM_2.index - 1;
        ItemStack off = p.getOffHandStack();

        int wanted = item1;
        String wantedName = Config.SWAP_ITEM.value();
        if (item2 >= 0 && matchesType(off, item1)) {
            wanted = item2;
            wantedName = Config.SWAP_ITEM_2.value();
        } else if (item2 < 0 && matchesType(off, item1)) {
            return;
        }

        var inv = p.getInventory();
        for (int i = 0; i < 36; i++) {
            if (matchesType(inv.getStack(i), wanted)) {
                int slot = i < 9 ? 36 + i : i;
                mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, slot, 40, SlotActionType.SWAP, p);
                return;
            }
        }
        p.sendMessage(Text.literal("[goldy] " + wantedName + " not found"), true);
    }

    private static boolean isChestplate(ItemStack s) {
        if (s.isEmpty() || s.isOf(Items.ELYTRA)) return false;
        EquippableComponent eq = s.get(DataComponentTypes.EQUIPPABLE);
        return eq != null && eq.slot() == EquipmentSlot.CHEST;
    }

    private static void elytraSwap(MinecraftClient mc, ClientPlayerEntity p) {
        if (mc.interactionManager == null) return;
        var inv = p.getInventory();
        boolean wearingElytra = p.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA);
        int target = -1;
        for (int i = 0; i < 36; i++) {
            ItemStack s = inv.getStack(i);
            if (wearingElytra ? isChestplate(s) : s.isOf(Items.ELYTRA)) {
                target = i;
                break;
            }
        }
        if (target < 0) {
            p.sendMessage(Text.literal("[goldy] " + (wearingElytra ? "Chestplate" : "Elytra") + " not found"), true);
            return;
        }
        int slot = target < 9 ? 36 + target : target;
        int id = p.playerScreenHandler.syncId;
        mc.interactionManager.clickSlot(id, slot, 0, SlotActionType.PICKUP, p);
        mc.interactionManager.clickSlot(id, 6, 0, SlotActionType.PICKUP, p);
        mc.interactionManager.clickSlot(id, slot, 0, SlotActionType.PICKUP, p);
    }
}

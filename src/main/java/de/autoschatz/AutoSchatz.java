package de.autoschatz;

import com.mojang.blaze3d.platform.InputConstants;
import de.autoschatz.mixin.BossOverlayAccessor;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public class AutoSchatz implements ClientModInitializer {
    private static final Pattern SCHATZ = Pattern.compile(
        "Schatz[\\s\\S]*?([\\d.]+)\\s*Bl\u00f6cke[\\s\\S]*?(Nordosten|Nordwesten|S\u00fcdosten|S\u00fcdwesten|Norden|S\u00fcden|Osten|Westen)");

    private KeyMapping key;
    private boolean active;
    private int ticks, strafe, stuckCount;
    private double lastX, lastZ;
    private float lastHealth;

    @Override
    public void onInitializeClient() {
        key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "AutoSchatz an/aus", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, KeyMapping.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null) { active = false; return; }

        while (key.consumeClick()) {
            if (active) { stop(mc, "AutoSchatz aus"); continue; }
            active = true;
            ticks = strafe = stuckCount = 0;
            lastX = p.getX();
            lastZ = p.getZ();
            lastHealth = p.getHealth();
            p.displayClientMessage(Component.literal("AutoSchatz an"), true);
        }
        if (!active) return;

        if (p.getHealth() < lastHealth) { stop(mc, "Gestoppt: Du hast Schaden bekommen!"); return; }
        lastHealth = p.getHealth();
        if (mc.screen != null) { release(mc); return; }

        Matcher m = find(mc);
        if (m == null) { stop(mc, "Gestoppt: Keine Schatz-Anzeige gefunden"); return; }

        int distance = Integer.parseInt(m.group(1).replace(".", ""));
        if (distance <= 10) { stop(mc, "Du bist fast da! Den Rest selbst suchen."); return; }

        // Minecraft: 0 = Sueden, 90 = Westen, 180 = Norden, -90 = Osten
        float yaw = switch (m.group(2)) {
            case "S\u00fcden" -> 0;
            case "S\u00fcdwesten" -> 45;
            case "Westen" -> 90;
            case "Nordwesten" -> 135;
            case "Norden" -> 180;
            case "Nordosten" -> -135;
            case "Osten" -> -90;
            default -> -45;
        };
        p.setYRot(yaw);

        if (++ticks >= 100) {
            ticks = 0;
            if (Math.hypot(p.getX() - lastX, p.getZ() - lastZ) < 4) {
                if (++stuckCount > 4) { stop(mc, "Gestoppt: Ich stecke fest"); return; }
                strafe = 40;
            } else {
                stuckCount = 0;
            }
            lastX = p.getX();
            lastZ = p.getZ();
        }

        boolean side = strafe > 0;
        if (side) strafe--;
        mc.options.keyUp.setDown(true);
        mc.options.keySprint.setDown(true);
        mc.options.keyLeft.setDown(side && stuckCount % 2 == 1);
        mc.options.keyRight.setDown(side && stuckCount % 2 == 0);
        mc.options.keyJump.setDown(p.horizontalCollision || p.isInWater());
    }

    private Matcher find(Minecraft mc) {
        BossOverlayAccessor bars = (BossOverlayAccessor) mc.gui.getBossOverlay();
        for (LerpingBossEvent bar : bars.autoschatz$events().values()) {
            String text = bar.getName().getString().replaceAll("\u00a7.", "");
            Matcher m = SCHATZ.matcher(text);
            if (m.find()) return m;
        }
        return null;
    }

    private void release(Minecraft mc) {
        mc.options.keyUp.setDown(false);
        mc.options.keySprint.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        mc.options.keyJump.setDown(false);
    }

    private void stop(Minecraft mc, String message) {
        active = false;
        release(mc);
        mc.player.displayClientMessage(Component.literal(message), true);
    }
}

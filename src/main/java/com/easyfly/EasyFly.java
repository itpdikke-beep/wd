package com.easyfly;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;

public class EasyFly implements ModInitializer {
    private static final float BASE_SPEED = 0.05f;
    private final Set<UUID> off = new HashSet<>();
    private final Set<UUID> landing = new HashSet<>();
    private final Map<UUID, Integer> speeds = new HashMap<>();

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> dispatcher.register(
            Commands.literal("fly")
                .executes(c -> toggle(c.getSource().getPlayerOrException()))
                .then(Commands.literal("speed")
                    .then(Commands.argument("level", IntegerArgumentType.integer(1, 10))
                        .executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            int level = IntegerArgumentType.getInteger(c, "level");
                            speeds.put(p.getUUID(), level);
                            p.sendSystemMessage(Component.literal("Fly speed: " + level));
                            return 1;
                        })))));

        // Reapplied every tick, so it survives death, portals and gamemode changes
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) update(p);
        });
    }

    private int toggle(ServerPlayer p) {
        UUID id = p.getUUID();
        boolean enable = off.remove(id);
        if (enable) {
            landing.remove(id);
        } else {
            off.add(id);
            landing.add(id);
            if (!p.isCreative() && !p.isSpectator()) {
                p.getAbilities().mayfly = false;
                p.getAbilities().flying = false;
            }
            p.getAbilities().setFlyingSpeed(BASE_SPEED);
            p.onUpdateAbilities();
        }
        p.sendSystemMessage(Component.literal(enable ? "Flight ON" : "Flight OFF (safe landing)"));
        return 1;
    }

    private void update(ServerPlayer p) {
        UUID id = p.getUUID();
        if (off.contains(id)) {
            // No fall damage until you touch ground or water
            if (landing.contains(id)) {
                p.resetFallDistance();
                if (p.onGround() || p.isInWater()) landing.remove(id);
            }
            return;
        }
        float speed = BASE_SPEED * speeds.getOrDefault(id, 1);
        var abilities = p.getAbilities();
        if (!abilities.mayfly || abilities.getFlyingSpeed() != speed) {
            abilities.mayfly = true;
            abilities.setFlyingSpeed(speed);
            p.onUpdateAbilities();
        }
        p.resetFallDistance();
    }
}

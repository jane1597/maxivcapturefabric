package com.maxivcapture;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.pokemon.experience.BattleExperienceSource;
import kotlin.Unit;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Party-wide battle EXP share. Non-participating, non-fainted party members receive the configured share. */
public final class ExpShare {
    private ExpShare() {}

    private static final class Gain {
        int max;
        final Set<Object> got = new HashSet<>();
        Object owner;
        UUID ownerId;
    }

    private static final Map<UUID, Gain> GAINS = new HashMap<>();
    private static Object SERVER;

    public static void register() {
        try {
            CobblemonEvents.EXPERIENCE_GAINED_EVENT_PRE.subscribe(Priority.LOWEST, event -> {
                try {
                    if (!event.isCanceled() && event.getSource() instanceof BattleExperienceSource) {
                        onGain(event.getPokemon(), event.getExperience());
                    }
                } catch (Throwable t) {
                    MaxIvCapture.LOGGER.warn("Exp share: failed to record battle EXP", t);
                }
                return Unit.INSTANCE;
            });
            MaxIvCapture.LOGGER.info("Exp share: subscribed to Cobblemon battle EXP.");
        } catch (Throwable t) {
            MaxIvCapture.LOGGER.error("Exp share: could not subscribe to Cobblemon EXP event; feature disabled.", t);
            return;
        }
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            SERVER = server;
            flush();
        });
    }

    private static Object call(Object target, String method) throws Exception {
        return target.getClass().getMethod(method).invoke(target);
    }

    private static void onGain(Object pokemon, int xp) throws Exception {
        if (!Config.expShare() || xp <= 0) return;

        UUID ownerId = null;
        try {
            ownerId = (UUID) call(pokemon, "getOwnerUUID");
        } catch (Throwable ignored) { }
        if (ownerId == null) {
            try {
                Object owner = call(pokemon, "getOwnerPlayer");
                if (owner != null) ownerId = (UUID) call(owner, "getUUID");
            } catch (Throwable ignored) { }
        }
        if (ownerId == null || SERVER == null) return;

        Object playerList = call(SERVER, "getPlayerList");
        Object owner = playerList.getClass().getMethod("getPlayer", UUID.class).invoke(playerList, ownerId);
        if (owner == null) return;

        Gain gain = GAINS.computeIfAbsent(ownerId, ignored -> new Gain());
        gain.owner = owner;
        gain.ownerId = ownerId;
        gain.max = Math.max(gain.max, xp);
        gain.got.add(pokemon);
    }

    private static void flush() {
        if (GAINS.isEmpty()) return;
        Map<UUID, Gain> pending = new HashMap<>(GAINS);
        GAINS.clear();
        for (Gain gain : pending.values()) {
            try {
                award(gain);
            } catch (Throwable t) {
                MaxIvCapture.LOGGER.error("Exp share: failed to distribute party EXP for {}", gain.ownerId, t);
            }
        }
    }

    private static Object findParty(Object storage, Gain gain) throws Exception {
        // Cobblemon versions expose party lookup by either player UUID or ServerPlayer.
        for (Method method : storage.getClass().getMethods()) {
            if (!method.getName().equals("getParty") || method.getParameterCount() != 1) continue;
            Class<?> parameter = method.getParameterTypes()[0];
            Object argument = null;
            if (parameter == UUID.class) argument = gain.ownerId;
            else if (parameter.isInstance(gain.owner)) argument = gain.owner;
            if (argument == null) continue;
            Object party = method.invoke(storage, argument);
            if (party != null) return party;
        }
        throw new NoSuchMethodException("Cobblemon storage getParty(UUID or ServerPlayer)");
    }

    private static void award(Gain gain) throws Exception {
        int xp = (int) Math.round(gain.max * Config.expShareRatio());
        if (xp <= 0) return;

        Class<?> cobblemonClass = Class.forName("com.cobblemon.mod.common.Cobblemon");
        Object cobblemon = cobblemonClass.getField("INSTANCE").get(null);
        Object storage = call(cobblemon, "getStorage");
        Object party = findParty(storage, gain);

        Class<?> sourceClass = Class.forName("com.cobblemon.mod.common.api.pokemon.experience.SidemodExperienceSource");
        Constructor<?> sourceConstructor = sourceClass.getConstructor(String.class);
        Object source = sourceConstructor.newInstance("maxivcapture");

        int given = 0;
        for (Object pokemon : (Iterable<?>) party) {
            if (pokemon == null || gain.got.contains(pokemon)) continue;
            if (Boolean.TRUE.equals(call(pokemon, "isFainted"))) continue;

            Method withPlayer = null;
            Method plain = null;
            for (Method method : pokemon.getClass().getMethods()) {
                if (method.getName().equals("addExperienceWithPlayer") && method.getParameterCount() == 3) withPlayer = method;
                if (method.getName().equals("addExperience") && method.getParameterCount() == 2) plain = method;
            }

            if (withPlayer != null) withPlayer.invoke(pokemon, gain.owner, source, xp);
            else if (plain != null) plain.invoke(pokemon, source, xp);
            else throw new NoSuchMethodException("Pokemon addExperience method");

            given++;
        }

        if (given > 0) {
            try {
                Object message = Class.forName("net.minecraft.network.chat.Component")
                        .getMethod("literal", String.class)
                        .invoke(null, "§aExp. Share: " + given + " other Pokémon got " + xp + " EXP.");
                gain.owner.getClass()
                        .getMethod("sendSystemMessage", Class.forName("net.minecraft.network.chat.Component"))
                        .invoke(gain.owner, message);
            } catch (Throwable ignored) { }
        }
    }
}

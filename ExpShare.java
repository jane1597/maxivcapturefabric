package com.maxivcapture;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.pokemon.experience.BattleExperienceSource;
import kotlin.Unit;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Gives every other healthy Pokemon in the player's party a bonus share of battle EXP. */
public final class ExpShare {
    private ExpShare() {}

    private static final class Gain {
        int max;
        Object owner;
        UUID ownerId;
    }

    private static final Map<UUID, Gain> GAINS = new HashMap<>();
    private static Object SERVER;
    private static Object SHARE_SOURCE;
    private static boolean experienceBoostLogged;

    public static void register() {
        // Capture the server before battle events can be processed.
        ServerTickEvents.START_SERVER_TICK.register(server -> SERVER = server);
        ServerTickEvents.END_SERVER_TICK.register(server -> flush());

        CobblemonEvents.EXPERIENCE_GAINED_EVENT_PRE.subscribe(Priority.LOWEST, event -> {
            try {
                if (!event.isCanceled()) {
                    Object source = event.getSource();
                    int experience = event.getExperience();

                    // Boost normal Pokémon EXP rewards. Exclude our own party-share
                    // awards because their amount is already calculated from boosted EXP.
                    if (source != SHARE_SOURCE) {
                        experience = applyExperienceMultiplier(event, experience);
                    }

                    if (source instanceof BattleExperienceSource) {
                        recordGain(event.getPokemon(), experience);
                    }
                }
            } catch (Throwable t) {
                MaxIvCapture.LOGGER.error("EXP boost / Exp Share: could not process experience event", t);
            }
            return Unit.INSTANCE;
        });
        MaxIvCapture.LOGGER.info("Exp share: battle EXP listener registered.");
    }

    private static Object invokeNoArgs(Object target, String name) throws Exception {
        return target.getClass().getMethod(name).invoke(target);
    }

    /**
     * Multiplies the mutable EXP amount in Cobblemon's ExperienceGainedEvent.Pre.
     * Reflection keeps this sidemod tolerant of minor event API signature changes.
     */
    private static int applyExperienceMultiplier(Object event, int original) throws Exception {
        double multiplier = Config.expGainMultiplier;
        if (original <= 0 || multiplier <= 1.0) return original;

        long rounded = Math.round(original * multiplier);
        int boosted = (int) Math.min(Integer.MAX_VALUE, Math.max(original, rounded));
        if (boosted == original) return original;

        try {
            Method setter = event.getClass().getMethod("setExperience", int.class);
            setter.invoke(event, boosted);
        } catch (NoSuchMethodException noSetter) {
            java.lang.reflect.Field field = null;
            Class<?> type = event.getClass();
            while (type != null && field == null) {
                try {
                    field = type.getDeclaredField("experience");
                } catch (NoSuchFieldException ignored) {
                    type = type.getSuperclass();
                }
            }
            if (field == null) throw new NoSuchFieldException("ExperienceGainedEvent.Pre has no setExperience(int) or experience field");
            field.setAccessible(true);
            field.setInt(event, boosted);
        }

        if (!experienceBoostLogged) {
            experienceBoostLogged = true;
            MaxIvCapture.LOGGER.info("Pokémon EXP boost active: x{} (battle, candy and other Cobblemon EXP events).", multiplier);
        }
        return boosted;
    }

    private static synchronized Object getShareSource() throws Exception {
        if (SHARE_SOURCE == null) {
            Class<?> sourceClass = Class.forName("com.cobblemon.mod.common.api.pokemon.experience.SidemodExperienceSource");
            SHARE_SOURCE = sourceClass.getConstructor(String.class).newInstance("maxivcapture");
        }
        return SHARE_SOURCE;
    }

    private static UUID findOwnerId(Object pokemon) {
        for (String name : new String[]{"getOwnerUUID", "getOwnerUuid"}) {
            try {
                Object value = invokeNoArgs(pokemon, name);
                if (value instanceof UUID id) return id;
            } catch (Throwable ignored) {}
        }
        try {
            Object player = invokeNoArgs(pokemon, "getOwnerPlayer");
            if (player != null) {
                Object value = invokeNoArgs(player, "getUUID");
                if (value instanceof UUID id) return id;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static void recordGain(Object pokemon, int xp) throws Exception {
        if (!Config.expShare() || xp <= 0) return;
        if (SERVER == null) {
            MaxIvCapture.LOGGER.warn("Exp share diagnostic: received battle EXP before server reference was available.");
            return;
        }

        UUID ownerId = findOwnerId(pokemon);
        if (ownerId == null) {
            MaxIvCapture.LOGGER.warn("Exp share diagnostic: battle EXP event received ({} EXP), but Pokemon {} has no owner UUID. Source type: {}.", xp, pokemon, pokemon.getClass().getName());
            return;
        }

        Object playerList = invokeNoArgs(SERVER, "getPlayerList");
        Object owner = playerList.getClass().getMethod("getPlayer", UUID.class).invoke(playerList, ownerId);
        if (owner == null) { MaxIvCapture.LOGGER.warn("Exp share diagnostic: owner {} is not online; cannot distribute {} EXP.", ownerId, xp); return; }

        Gain gain = GAINS.computeIfAbsent(ownerId, ignored -> new Gain());
        gain.owner = owner;
        gain.ownerId = ownerId;
        gain.max = Math.max(gain.max, xp);
        MaxIvCapture.LOGGER.info("Exp share diagnostic: captured {} battle EXP for player {} from source {}.", xp, ownerId, "BattleExperienceSource");
    }

    private static void flush() {
        if (GAINS.isEmpty()) return;
        Map<UUID, Gain> pending = new HashMap<>(GAINS);
        GAINS.clear();
        for (Gain gain : pending.values()) {
            try {
                distribute(gain);
            } catch (Throwable t) {
                MaxIvCapture.LOGGER.error("Exp share: distribution failed for player {}", gain.ownerId, t);
                sendMessage(gain.owner, "§cMax IV Capture: EXP Share failed; check the latest.log.");
            }
        }
    }

    private static Object findParty(Object storage, Gain gain) throws Exception {
        for (Method method : storage.getClass().getMethods()) {
            if (!method.getName().equals("getParty") || method.getParameterCount() != 1) continue;
            Class<?> parameter = method.getParameterTypes()[0];
            Object argument = parameter == UUID.class ? gain.ownerId
                    : parameter.isInstance(gain.owner) ? gain.owner : null;
            if (argument == null) continue;
            Object result = method.invoke(storage, argument);
            if (result != null && result instanceof Iterable<?>) return result;
        }
        throw new NoSuchMethodException("Could not find iterable Cobblemon party using player UUID or ServerPlayer");
    }

    private static boolean isFainted(Object pokemon) {
        try {
            return Boolean.TRUE.equals(invokeNoArgs(pokemon, "isFainted"));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void addExp(Object pokemon, Object owner, Object source, int xp) throws Exception {
        Method plain = null;
        for (Method method : pokemon.getClass().getMethods()) {
            Class<?>[] p = method.getParameterTypes();
            if (method.getName().equals("addExperienceWithPlayer") && p.length == 3
                    && p[0].isInstance(owner)
                    && p[1].isInstance(source)
                    && (p[2] == int.class || p[2] == Integer.class)) {
                method.invoke(pokemon, owner, source, xp);
                return;
            }
            if (method.getName().equals("addExperience") && p.length == 2
                    && p[0].isInstance(source)
                    && (p[1] == int.class || p[1] == Integer.class)) {
                plain = method;
            }
        }
        if (plain != null) {
            plain.invoke(pokemon, source, xp);
            return;
        }
        throw new NoSuchMethodException("No compatible Cobblemon addExperience method found");
    }

    private static void sendMessage(Object player, String message) {
        if (player == null) return;
        try {
            Class<?> component = Class.forName("net.minecraft.network.chat.Component");
            Object text = component.getMethod("literal", String.class).invoke(null, message);
            player.getClass().getMethod("sendSystemMessage", component).invoke(player, text);
        } catch (Throwable ignored) {}
    }

    private static void distribute(Gain gain) throws Exception {
        int xp = (int) Math.round(gain.max * Config.expShareRatio());
        if (xp <= 0) return;

        Class<?> cobblemonClass = Class.forName("com.cobblemon.mod.common.Cobblemon");
        Object cobblemon = cobblemonClass.getField("INSTANCE").get(null);
        Object storage = invokeNoArgs(cobblemon, "getStorage");
        Object party = findParty(storage, gain);
        MaxIvCapture.LOGGER.info("Exp share diagnostic: party lookup succeeded for player {} using {}.", gain.ownerId, party.getClass().getName());

        Object source = getShareSource();

        int attempted = 0;
        for (Object pokemon : (Iterable<?>) party) {
            if (pokemon == null || isFainted(pokemon)) continue;
            attempted++;
            addExp(pokemon, gain.owner, source, xp);
        }

        MaxIvCapture.LOGGER.info("Exp share: awarded/attempted {} bonus EXP for {} other healthy party Pokemon for {}.",
                xp, attempted, gain.ownerId);
        if (attempted > 0) {
            sendMessage(gain.owner, "§aEXP Share: " + xp + " bonus EXP sent to " + attempted + " other party Pokémon.");
        } else {
            sendMessage(gain.owner, "§eEXP Share: no eligible other Pokémon in your party (fainted or gained battle EXP).");
        }
    }
}

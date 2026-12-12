package com.maxivcapture;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.pokemon.experience.BattleExperienceSource;
import kotlin.Unit;

import java.lang.reflect.Method;

/**
 * Automatic party EXP Share, with the classic held-item behavior but no item needed.
 * Uses the event Pokemon's direct PlayerPartyStore relationship instead of searching
 * global storage by a guessed owner identifier.
 */
public final class ExpShare {
    private ExpShare() {}

    private static final ThreadLocal<Boolean> DISTRIBUTING = ThreadLocal.withInitial(() -> false);
    private static Object SHARE_SOURCE;
    private static boolean experienceBoostLogged;
    private static boolean expShareLogged;

    public static void register() {
        CobblemonEvents.EXPERIENCE_GAINED_EVENT_PRE.subscribe(Priority.LOWEST, event -> {
            try {
                // Our own party rewards re-enter this event. Do not amplify them again
                // or recursively distribute them a second time.
                if (event.isCanceled() || DISTRIBUTING.get()) {
                    return Unit.INSTANCE;
                }

                int experience = applyExperienceMultiplier(event, event.getExperience());

                if (Config.expShare() && event.getSource() instanceof BattleExperienceSource) {
                    distributePartyShare(event.getPokemon(), experience);
                }
            } catch (Throwable t) {
                MaxIvCapture.LOGGER.error("EXP boost / party EXP Share: experience event processing failed", t);
            }
            return Unit.INSTANCE;
        });

        MaxIvCapture.LOGGER.info("Automatic party EXP Share registered (no held item required).");
    }

    /** Changes the amount on Cobblemon's pre-EXP event before Cobblemon applies it. */
    private static int applyExperienceMultiplier(Object event, int original) throws Exception {
        double multiplier = Config.expGainMultiplier;
        if (original <= 0 || multiplier <= 1.0) return original;

        long rounded = Math.round(original * multiplier);
        int boosted = (int) Math.min(Integer.MAX_VALUE, Math.max(original, rounded));
        if (boosted == original) return original;

        try {
            // ExperienceGainedPreEvent exposes a mutable experience property.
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
            if (field == null) {
                throw new NoSuchFieldException("ExperienceGainedPreEvent has no experience setter or field");
            }
            field.setAccessible(true);
            field.setInt(event, boosted);
        }

        if (!experienceBoostLogged) {
            experienceBoostLogged = true;
            MaxIvCapture.LOGGER.info("Pokémon EXP multiplier active: x{}.", multiplier);
        }
        return boosted;
    }

    /**
     * Gives each other non-fainted Pokémon in the same player's party a share of
     * the experience earned by the Pokémon that triggered the battle EXP event.
     */
    private static void distributePartyShare(Object earningPokemon, int earnedExperience) throws Exception {
        double ratio = Config.expShareRatio();
        int share = (int) Math.round(earnedExperience * ratio);
        if (earnedExperience <= 0 || share <= 0) return;

        // Cobblemon's Pokemon.storeCoordinates is a SettableObservable containing
        // StoreCoordinates; those coordinates hold the actual party store.
        Object coordinatesObservable = invokeNoArgs(earningPokemon, "getStoreCoordinates");
        if (coordinatesObservable == null) return;
        Object coordinates = invokeNoArgs(coordinatesObservable, "get");
        if (coordinates == null) return;
        Object store = invokeNoArgs(coordinates, "getStore");
        if (store == null) return;

        Class<?> playerPartyStore = Class.forName(
                "com.cobblemon.mod.common.api.storage.party.PlayerPartyStore");
        if (!playerPartyStore.isInstance(store)) return;
        if (!(store instanceof Iterable<?> party)) return;

        Object owner = invokeNoArgs(earningPokemon, "getOwnerPlayer");
        if (owner == null) {
            MaxIvCapture.LOGGER.warn("EXP Share: found a player party, but its owner is not online.");
            return;
        }

        Object source = getShareSource();
        int awarded = 0;
        DISTRIBUTING.set(true);
        try {
            for (Object member : party) {
                if (member == null || member == earningPokemon || isFainted(member) || !canLevelUpFurther(member)) {
                    continue;
                }
                addExperienceWithPlayer(member, owner, source, share);
                awarded++;
            }
        } finally {
            DISTRIBUTING.set(false);
        }

        if (awarded > 0) {
            if (!expShareLogged) {
                expShareLogged = true;
                MaxIvCapture.LOGGER.info("Automatic party EXP Share active: {} EXP to each eligible party member (ratio x{}).",
                        share, ratio);
            }
            sendMessage(owner, "§aEXP Share: " + share + " EXP awarded to " + awarded + " other eligible party Pokémon.");
        }
    }

    private static Object invokeNoArgs(Object target, String name) throws Exception {
        return target.getClass().getMethod(name).invoke(target);
    }

    private static boolean isFainted(Object pokemon) {
        try {
            return Boolean.TRUE.equals(invokeNoArgs(pokemon, "isFainted"));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean canLevelUpFurther(Object pokemon) {
        try {
            return Boolean.TRUE.equals(invokeNoArgs(pokemon, "canLevelUpFurther"));
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static synchronized Object getShareSource() throws Exception {
        if (SHARE_SOURCE == null) {
            Class<?> sourceClass = Class.forName(
                    "com.cobblemon.mod.common.api.pokemon.experience.SidemodExperienceSource");
            SHARE_SOURCE = sourceClass.getConstructor(String.class).newInstance("maxivcapture-exp-share");
        }
        return SHARE_SOURCE;
    }

    private static void addExperienceWithPlayer(Object pokemon, Object owner, Object source, int xp) throws Exception {
        for (Method method : pokemon.getClass().getMethods()) {
            Class<?>[] parameters = method.getParameterTypes();
            if (method.getName().equals("addExperienceWithPlayer")
                    && parameters.length == 3
                    && parameters[0].isInstance(owner)
                    && parameters[1].isInstance(source)
                    && (parameters[2] == int.class || parameters[2] == Integer.class)) {
                method.invoke(pokemon, owner, source, xp);
                return;
            }
        }
        throw new NoSuchMethodException("Cobblemon Pokemon.addExperienceWithPlayer(ServerPlayer, ExperienceSource, int) not found");
    }

    private static void sendMessage(Object player, String message) {
        try {
            Class<?> component = Class.forName("net.minecraft.network.chat.Component");
            Object text = component.getMethod("literal", String.class).invoke(null, message);
            player.getClass().getMethod("sendSystemMessage", component).invoke(player, text);
        } catch (Throwable ignored) {
        }
    }
}

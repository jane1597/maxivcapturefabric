package com.maxivcapture;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import kotlin.Unit;

import java.lang.reflect.Method;

/**
 * Applies the configurable Pokémon EXP multiplier.
 *
 * Party EXP Share itself is intentionally handled in PokemonBattleExpShareMixin:
 * that mixin turns on Cobblemon's own battle-end party EXP Share branch. This is
 * important because that branch runs even when the battling Pokémon is level-capped.
 */
public final class ExpShare {
    private ExpShare() {}

    private static boolean experienceBoostLogged;

    public static void register() {
        CobblemonEvents.EXPERIENCE_GAINED_EVENT_PRE.subscribe(Priority.LOWEST, event -> {
            try {
                if (!event.isCanceled()) {
                    applyExperienceMultiplier(event, event.getExperience());
                }
            } catch (Throwable t) {
                MaxIvCapture.LOGGER.error("Pokémon EXP multiplier: could not process experience event", t);
            }
            return Unit.INSTANCE;
        });

        MaxIvCapture.LOGGER.info("Pokémon EXP multiplier listener registered. Automatic party EXP Share uses Cobblemon's native battle reward path.");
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
}

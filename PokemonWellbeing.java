package com.maxivcapture;

import com.cobblemon.mod.common.api.pokemon.stats.Stat;
import com.cobblemon.mod.common.api.pokemon.stats.Stats;
import com.cobblemon.mod.common.pokemon.Pokemon;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Maintains settings for Pokemon stored by each online player.
 * This deliberately reads only that player's party and PC stores, never wild or NPC trainer teams.
 */
public final class PokemonWellbeing {
    private PokemonWellbeing() {}
    private static long ticks;

    private static final Stat[] ALL_IV_STATS = {
            Stats.HP, Stats.ATTACK, Stats.DEFENCE,
            Stats.SPECIAL_ATTACK, Stats.SPECIAL_DEFENCE, Stats.SPEED
    };

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            long now = ++ticks;
            boolean updateHappiness = Config.keepPokemonHappy && now % 20 == 0;
            // IVs only need a low-frequency sweep: new catches, trades and PC transfers are picked up automatically.
            boolean updateIvs = Config.maxIVsOwnedPokemon && now % 100 == 0;
            if (!updateHappiness && !updateIvs) return;

            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                try {
                    updatePlayer(player, updateHappiness, updateIvs);
                } catch (Throwable t) {
                    MaxIvCapture.LOGGER.warn("Owned Pokemon maintenance: could not update Pokemon for {}: {}",
                            player.getGameProfile().getName(), t.toString());
                }
            }
        });
        MaxIvCapture.LOGGER.info("Pokemon wellbeing / owned-IV maintenance registered (player party + PC only).");
    }

    private static Object call(Object target, String name, Class<?>[] types, Object... args) throws Exception {
        return target.getClass().getMethod(name, types).invoke(target, args);
    }

    private static Object findStore(Object storage, String name, ServerPlayer player) throws Exception {
        UUID id = player.getUUID();
        for (Method method : storage.getClass().getMethods()) {
            if (!method.getName().equals(name)) continue;
            Class<?>[] p = method.getParameterTypes();
            Object[] args;
            if (p.length == 1 && p[0] == UUID.class) args = new Object[]{id};
            else if (p.length == 2 && p[0] == UUID.class && p[1].isInstance(player.registryAccess()))
                args = new Object[]{id, player.registryAccess()};
            else if (p.length == 1 && p[0].isInstance(player)) args = new Object[]{player};
            else continue;
            Object result = method.invoke(storage, args);
            if (result instanceof Iterable<?>) return result;
        }
        return null;
    }

    private static int readIv(Pokemon pokemon, Stat stat) {
        // Avoid repeatedly marking unchanged PC Pokemon as dirty. Fall back to a write if this
        // Cobblemon build exposes its IV map through a different accessor.
        for (String accessor : new String[]{"getIvs", "getIVs"}) {
            try {
                Object ivs = pokemon.getClass().getMethod(accessor).invoke(pokemon);
                Object value = ivs.getClass().getMethod("get", Stat.class).invoke(ivs, stat);
                if (value instanceof Number number) return number.intValue();
            } catch (Throwable ignored) {
            }
        }
        return -1;
    }

    private static void updatePokemon(Object value, boolean updateHappiness, boolean updateIvs) throws Exception {
        if (value == null) return;
        Pokemon pokemon = (Pokemon) value;

        if (updateIvs) {
            for (Stat stat : ALL_IV_STATS) {
                if (readIv(pokemon, stat) != 31) pokemon.setIV(stat, 31);
            }
        }

        if (updateHappiness) {
            try {
                pokemon.getClass().getMethod("setFriendship", int.class, boolean.class).invoke(pokemon, 255, true);
            } catch (NoSuchMethodException e) {
                pokemon.getClass().getMethod("setFriendship", int.class).invoke(pokemon, 255);
            }
            int maxFullness = ((Number) call(pokemon, "getMaxFullness", new Class<?>[0])).intValue();
            call(pokemon, "setCurrentFullness", new Class<?>[]{int.class}, maxFullness);
        }
    }

    private static void updatePlayer(ServerPlayer player, boolean updateHappiness, boolean updateIvs) throws Exception {
        Class<?> cobblemonClass = Class.forName("com.cobblemon.mod.common.Cobblemon");
        Object cobblemon = cobblemonClass.getField("INSTANCE").get(null);
        Object storage = call(cobblemon, "getStorage", new Class<?>[0]);
        int updated = 0;

        Object party = findStore(storage, "getParty", player);
        if (party instanceof Iterable<?> list) {
            for (Object pokemon : list) {
                updatePokemon(pokemon, updateHappiness, updateIvs);
                if (pokemon != null) updated++;
            }
        }

        Object pc = findStore(storage, "getPC", player);
        if (pc instanceof Iterable<?> list) {
            for (Object pokemon : list) {
                updatePokemon(pokemon, updateHappiness, updateIvs);
                if (pokemon != null) updated++;
            }
        }

        if (updated > 0 && ticks % 1200 == 0) {
            MaxIvCapture.LOGGER.info("Owned Pokemon maintenance: checked {} party/PC entries for {}.",
                    updated, player.getGameProfile().getName());
        }
    }
}

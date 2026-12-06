package com.maxivcapture;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;

import java.lang.reflect.Method;
import java.util.UUID;

/** Keeps online players' party and PC Pokemon at maximum friendship and fullness. */
public final class PokemonWellbeing {
    private PokemonWellbeing() {}
    private static long ticks;

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!Config.keepPokemonHappy || ++ticks % 20 != 0) return;
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                try { updatePlayer(player); }
                catch (Throwable t) {
                    MaxIvCapture.LOGGER.warn("Pokemon wellbeing: could not update owned Pokemon for {}: {}",
                            player.getGameProfile().getName(), t.toString());
                }
            }
        });
        MaxIvCapture.LOGGER.info("Pokemon wellbeing: enabled (party + PC, max friendship + fullness).");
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

    private static void updatePokemon(Object pokemon) throws Exception {
        if (pokemon == null) return;
        try {
            pokemon.getClass().getMethod("setFriendship", int.class, boolean.class).invoke(pokemon, 255, true);
        } catch (NoSuchMethodException e) {
            pokemon.getClass().getMethod("setFriendship", int.class).invoke(pokemon, 255);
        }
        int maxFullness = ((Number) call(pokemon, "getMaxFullness", new Class<?>[0])).intValue();
        call(pokemon, "setCurrentFullness", new Class<?>[]{int.class}, maxFullness);
    }

    private static void updatePlayer(ServerPlayer player) throws Exception {
        Class<?> cobblemonClass = Class.forName("com.cobblemon.mod.common.Cobblemon");
        Object cobblemon = cobblemonClass.getField("INSTANCE").get(null);
        Object storage = call(cobblemon, "getStorage", new Class<?>[0]);
        int updated = 0;
        Object party = findStore(storage, "getParty", player);
        if (party instanceof Iterable<?> list) {
            for (Object pokemon : list) { updatePokemon(pokemon); updated++; }
        }
        Object pc = findStore(storage, "getPC", player);
        if (pc instanceof Iterable<?> list) {
            for (Object pokemon : list) { updatePokemon(pokemon); updated++; }
        }
        if (updated > 0 && ticks % 1200 == 0)
            MaxIvCapture.LOGGER.info("Pokemon wellbeing: kept {} owned Pokemon full for {}.", updated, player.getGameProfile().getName());
    }
}

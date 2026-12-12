package com.maxivcapture.mixin;

import com.cobblemon.mod.common.api.pokemon.experience.ExperienceCalculator;
import com.cobblemon.mod.common.api.tags.CobblemonItemTags;
import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.maxivcapture.Config;
import com.maxivcapture.MaxIvCapture;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Set;

/**
 * Makes Cobblemon's native held-item EXP Share check act as though every
 * eligible player-owned non-participant holds the EXP Share item.
 *
 * It changes only the existing native decision in PokemonBattle.end(). That
 * way Cobblemon still owns the reward loop: active participants receive their
 * normal reward, while every other non-fainted Pokémon in the player's party
 * gets the configured share, even if the active Pokémon is level-capped.
 */
@Mixin(PokemonBattle.class)
public abstract class PokemonBattleExpShareMixin {

    @Unique
    private static final ThreadLocal<BattlePokemon> maxivcapture$currentRecipient = new ThreadLocal<>();

    @Unique
    private static boolean maxivcapture$loggedNativeShare;

    /**
     * Capture which battle Pokémon is currently being checked for participation.
     * The next ItemStack.is(EXPERIENCE_SHARE) call in this method belongs to it.
     */
    @Redirect(
            method = "end",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/cobblemon/mod/common/battles/pokemon/BattlePokemon;getFacedOpponents()Ljava/util/Set;",
                    remap = false
            ),
            remap = false,
            require = 1
    )
    private Set<BattlePokemon> maxivcapture$captureRecipient(BattlePokemon battlePokemon) {
        maxivcapture$currentRecipient.set(battlePokemon);
        return battlePokemon.getFacedOpponents();
    }

    @Redirect(
            method = "end",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/tags/TagKey;)Z"
            ),
            require = 1
    )
    private boolean maxivcapture$enablePartyWideShare(ItemStack stack, TagKey<Item> tag) {
        BattlePokemon recipient = maxivcapture$currentRecipient.get();
        maxivcapture$currentRecipient.remove();

        boolean isPlayersPokemon = false;
        if (recipient != null) {
            try {
                isPlayersPokemon = recipient.getEffectedPokemon().getOwnerPlayer() != null;
            } catch (Throwable ignored) {
            }
        }

        if (Config.expShare() && isPlayersPokemon && CobblemonItemTags.EXPERIENCE_SHARE.equals(tag)) {
            if (!maxivcapture$loggedNativeShare) {
                maxivcapture$loggedNativeShare = true;
                MaxIvCapture.LOGGER.info("EXP Share: Cobblemon's native party reward path is enabled for player-owned Pokémon (no held item required).");
            }
            return true;
        }
        return stack.is(tag);
    }

    @Redirect(
            method = "end",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/cobblemon/mod/common/api/pokemon/experience/ExperienceCalculator;calculate(Lcom/cobblemon/mod/common/battles/pokemon/BattlePokemon;Lcom/cobblemon/mod/common/battles/pokemon/BattlePokemon;D)I",
                    remap = false
            ),
            remap = false,
            require = 1
    )
    private int maxivcapture$useConfiguredShareRatio(
            ExperienceCalculator calculator,
            BattlePokemon receivingPokemon,
            BattlePokemon defeatedPokemon,
            double participationMultiplier
    ) {
        if (Config.expShare()
                && receivingPokemon.getEffectedPokemon().getOwnerPlayer() != null
                && !receivingPokemon.getFacedOpponents().contains(defeatedPokemon)) {
            participationMultiplier = Config.expShareRatio();
        }
        maxivcapture$currentRecipient.remove();
        return calculator.calculate(receivingPokemon, defeatedPokemon, participationMultiplier);
    }
}

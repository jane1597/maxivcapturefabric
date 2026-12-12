package com.maxivcapture.mixin;

import com.cobblemon.mod.common.api.pokemon.experience.ExperienceCalculator;
import com.cobblemon.mod.common.api.tags.CobblemonItemTags;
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
import com.cobblemon.mod.common.api.battles.model.PokemonBattle;

/**
 * Makes Cobblemon's native EXP Share item check apply to every eligible
 * non-participating party Pokémon when Max IV Capture's setting is enabled.
 *
 * Crucially, this runs in PokemonBattle.end(), before the individual Pokemon's
 * addExperience call. Therefore a participating Pokémon at the level cap can
 * receive zero EXP while this loop still awards the native party share to
 * non-participating teammates.
 */
@Mixin(PokemonBattle.class)
public abstract class PokemonBattleExpShareMixin {

    @Unique
    private static boolean maxivcapture$loggedNativeShare;

    @Redirect(
            method = "end",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/tags/TagKey;)Z"
            ),
            require = 1
    )
    private boolean maxivcapture$enablePartyWideShare(ItemStack stack, TagKey<Item> tag) {
        if (Config.expShare() && CobblemonItemTags.EXPERIENCE_SHARE.equals(tag)) {
            if (!maxivcapture$loggedNativeShare) {
                maxivcapture$loggedNativeShare = true;
                MaxIvCapture.LOGGER.info("EXP Share: Cobblemon's native party reward path is enabled (no held item required).");
            }
            return true;
        }
        return stack.is(tag);
    }

    @Redirect(
            method = "end",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/cobblemon/mod/common/api/pokemon/experience/ExperienceCalculator;calculate(Lcom/cobblemon/mod/common/battles/pokemon/BattlePokemon;Lcom/cobblemon/mod/common/battles/pokemon/BattlePokemon;D)I"
            ),
            require = 1
    )
    private int maxivcapture$useConfiguredShareRatio(
            ExperienceCalculator calculator,
            BattlePokemon receivingPokemon,
            BattlePokemon defeatedPokemon,
            double participationMultiplier
    ) {
        if (Config.expShare() && !receivingPokemon.getFacedOpponents().contains(defeatedPokemon)) {
            participationMultiplier = Config.expShareRatio();
        }
        return calculator.calculate(receivingPokemon, defeatedPokemon, participationMultiplier);
    }
}

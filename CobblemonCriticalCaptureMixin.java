package com.maxivcapture.mixin;

import com.maxivcapture.Config;
import com.cobblemon.mod.common.api.pokeball.catching.calculators.CriticalCaptureProvider;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Forces Cobblemon's critical-capture decision to true without changing its
 * shake probability. A critical capture still has to pass the normal one-shake
 * check; it is not an automatic catch.
 */
@Mixin(targets = "com.cobblemon.mod.common.pokeball.catching.calculators.CobblemonCaptureCalculator")
public abstract class CobblemonCriticalCaptureMixin {

    @Redirect(
            method = "processCapture",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/cobblemon/mod/common/api/pokeball/catching/calculators/CriticalCaptureProvider;shouldHaveCriticalCapture(Lnet/minecraft/server/level/ServerPlayer;F)Z"
            ),
            require = 0
    )
    private boolean maxivcapture$alwaysCriticalCapture(
            CriticalCaptureProvider provider,
            ServerPlayer player,
            float modifiedCatchRate
    ) {
        return Config.alwaysCriticalCapture || provider.shouldHaveCriticalCapture(player, modifiedCatchRate);
    }
}

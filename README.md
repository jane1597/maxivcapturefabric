# Max IV Capture (Fabric 1.21.1, for Cobblemon / Cobbleverse)

Every Pokemon you catch with a Poke Ball gets 31 IVs in all six stats.
Wild Pokemon you did not catch, trades and starters are not changed.
Put the jar in `mods`. Needs Cobblemon and Fabric API (Cobbleverse has both).

## v1.1.36
- Adds a Max IVs for owned Pokémon setting, enabled by default. Every Pokémon in your player party and PC is kept at 31 IVs in all six stats, including Pokémon you already owned, later catch, receive or trade for.
- The owned-Pokémon IV sweep reads each player's Cobblemon party and PC stores only. Wild Pokémon and AI/NPC trainer teams are not modified by this feature.
- Keeps the existing perfect-IV-on-capture behavior.
- Makes all seven colors of fully grown Apricorns always drop their matching Apricorn Sprout (the seed item), instead of the normal chance-based seed drop.
- Adds the owned-Pokémon IV toggle to Mod Menu and /maxiv set.

## v1.1.35
- Adds an Infinite Gems setting, enabled by default, that lets player-owned Pokémon activate type Gems without consuming or removing the held Gem.
- Covers all Cobblemon type Gems (Normal, Fire, Water, Grass, Electric, Ice, Fighting, Poison, Ground, Flying, Psychic, Bug, Rock, Ghost, Dragon, Dark, Steel and Fairy).
- The Gem's normal one-move boost still activates; it can trigger again on later matching moves while the same Gem remains held.
- Adds the toggle to Mod Menu, config/maxivcapture.properties, and /maxiv set.

## v1.1.34
- Increases the default held-item bonus power from the previous 2x-style boost to a configurable 3x bonus-strength setting.
- Scales positive held-item modifiers more strongly (for example Choice Band-style boosts), makes damage-reduction modifiers stronger too (with a 90% damage-reduction cap), and multiplies item-based healing by the same setting.
- Keeps Quick Claw and Focus Band activations guaranteed while the held-item boost toggle is enabled.
- Adds a Held item power control to Mod Menu (1x, 2x, 3x, 5x, 10x); updates apply to newly started battles.

## v1.1.33
- Marks Cobblemon method invocation targets as non-Minecraft mappings while preserving Minecraft's ItemStack method mapping.

## v1.1.32
- Fixes Mixin annotation mapping for Cobblemon-specific battle reward methods.

## v1.1.31
- Restricts the native EXP Share override to player-owned Pokémon so NPC and enemy parties are not boosted.
- Keeps EXP Share tied to Cobblemon's own battle-end reward loop, including when the active Pokémon is level-capped.

## v1.1.30
- Replaces the custom EXP distribution attempt with Cobblemon's own native battle-end EXP Share path.
- Every eligible non-participating Pokémon in the party receives the configured EXP Share portion without holding an item.
- A participating Pokémon at the level cap receives no EXP, but this no longer blocks the party from receiving its EXP Share.
- Participating Pokémon keep their normal EXP; the EXP Share ratio applies only to Pokémon that did not face the defeated opponent.
- Keeps the configurable Pokémon EXP multiplier and CobbleDollars income multiplier.

## v1.1.29
- Rebuilds automatic party EXP Share to read the Pokémon's direct Cobblemon PlayerPartyStore and award the party share immediately during the battle EXP event. No held item is required.
- Prevents recursive EXP sharing and duplicate EXP multiplication when the mod awards its own party share.
- Keeps the configurable Pokémon EXP multiplier and CobbleDollars battle-income multiplier from v1.1.28.

## v1.1.28
- Adds a configurable Pokémon EXP multiplier for battle, candy, and other Cobblemon EXP rewards.
- Adds a configurable CobbleDollars income multiplier that multiplies the existing `cobbleDollarsIncomeMultiplier` setting for wild, NPC and Quick Battle rewards. The original pack value is backed up once so repeated launches do not compound the multiplier.
- Adds both controls to the Mod Menu screen. EXP applies immediately; the money setting is applied before CobbleDollars loads on the next game launch.

## v1.1.27
- Adds an always-critical-capture option: eligible Poké Ball throws use Cobblemon's one-shake critical-capture path, while the normal one-shake catch check still decides whether the Pokémon is caught.
- Adds the option to the Mod Menu configuration screen and `/maxiv set` command.

## v1.1.26
- Fixes the Fabric API Maven group and artifact coordinates so Gradle can resolve Fabric API.
- Restricts Fabric API and Mod Menu to their official Maven repositories.
- Uses CurseMaven for the Cobblemon compile dependency.
- Keeps the Mod Menu configuration screen; Mod Menu remains optional.

## Previous features
All existing Max IV Capture features remain included: perfect IVs on capture, party EXP share, Poké Ball catch-rate multiplier, crop growth boost, guaranteed Pokémon drops, Pasture Loot adjustment, battle enhancements, and optional max friendship/fullness for owned Pokémon.

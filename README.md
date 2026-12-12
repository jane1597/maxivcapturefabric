# Max IV Capture (Fabric 1.21.1, for Cobblemon / Cobbleverse)

Every Pokemon you catch with a Poke Ball gets 31 IVs in all six stats.
Wild Pokemon you did not catch, trades and starters are not changed.
Put the jar in `mods`. Needs Cobblemon and Fabric API (Cobbleverse has both).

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

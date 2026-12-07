# Advancement Rewards 1.1.0 — delivery and validation

## Delivered

- Installable Forge mod: `advancement-rewards-1.1.0.jar`.
- Complete Java source, Gradle wrapper, resources, five loot tables and MIT license.
- `README.md`: installation, player commands, configuration and data-pack customization.
- `TEST_PLAN.md`: manual single-player and multiplayer checks.

## Build results

Compiled successfully with **OpenJDK 17**, **Gradle 8.8**, **ForgeGradle 6**, official Minecraft **1.20.1** mappings and **Forge 47.2.0**.

`./gradlew --no-daemon clean build` completed successfully, including the Forge `reobfJar` task. The delivered JAR is the reobfuscated runtime artifact, not a development-only JAR. Version 1.1.0 includes the supplied gift icon, explicit creative-safe token consumption, stale-token cleanup and additional permission-checked commands.

**Automated tests:** 4 passed; 0 failures, errors or skipped tests. These tests exercise the pure difficulty-score helper, not Minecraft's GUI, save system or networking. JSON resources were parsed for syntax validity. Build output and JUnit XML are included under `validation/`.

## Installation

1. Back up your world. Start with a disposable test world.
2. Install Minecraft 1.20.1, Forge 47.2.0 and Java 17.
3. Place the JAR in the server's and every player's `mods` folders.
4. Start a world. Server settings appear in `<world>/serverconfig/advrewards-server.toml`.
5. Earn a new advancement. Right-click the reward chest to collect its loot.
6. If your inventory was full or you left loot behind, run `/advrewards recover`.

## Important boundaries

- **Not gameplay-tested:** no interactive Minecraft session or live multiplayer server has been run. Complete `TEST_PLAN.md` before production use.
- Difficulty is a predicate/structure-based heuristic; unknown mod-specific objectives may need manual overrides.
- Recipe advancements are excluded by default to avoid overwhelming players. Set `excludeRecipes=false` to include them.
- The chest-style screen uses Minecraft's standard six-row layout with custom reward behavior and title, not a new client-side screen design. The custom item uses the supplied gift PNG and is neither placeable nor a vehicle.
- Loot pools and stack quantities are edited with standard loot-table JSON/data packs. TOML settings control the table ID and minimum/maximum draws per tier.
- Progress is independent per player and survives death. Existing completions are not retroactively rewarded. Chests are owner-bound.
- Ordinary copied-token rerolls are blocked by a server-owned UUID ledger. Minecraft inventory files and world data are not an atomic transaction: abrupt crashes or partial backup restores can still roll back, lose or duplicate recent transfers. This is not a crash-proof transaction system.
- The ledger retains receipts and consumed-token records permanently; very large servers should monitor its size and save performance.

See the README for details, including recovery behavior, configurable repeat rewards, trusted administrator controls and loot customization.

# Advancement Rewards

## Version 1.1.0 changes

- Uses the supplied 16×16 gift texture instead of the chest-minecart icon.
- Opening a chest removes its token and matching copies from the player's inventory, including the offhand. Successful item use returns an empty stack so creative-mode handling cannot restore the consumed chest.
- Old already-opened tokens are removed when used, or with `/advrewards cleanup`. Their unclaimed loot remains available through `/advrewards recover`.
- Adds help, status, classification lookup, safe cleanup and operator-only reward grants. Version 1.0.0 world ledger and existing unopened chests remain compatible. Replace the old JAR; do not install both versions.

### Commands

| Command | Purpose | Access |
| --- | --- | --- |
| `/advrewards` or `/advrewards help` | Show available commands | Everyone |
| `/advrewards recover` | Deliver waiting chests and reopen one unclaimed loot inventory | Own rewards only |
| `/advrewards status` | Show waiting, unopened, unclaimed and collected reward counts | Own rewards only |
| `/advrewards cleanup` | Remove already-opened tokens; never deletes pending loot | Own tokens only |
| `/advrewards classify <advancement>` | Show the resolved tier and whether rewards are excluded/disabled | Everyone |
| `/advrewards give <players> <tier> [count]` | Create real ledger-backed chests; overflow waits for recovery | Permission level 2 / console |

Examples: `/advrewards classify minecraft:end/kill_dragon`, `/advrewards give @s legendary`, `/advrewards give Alex rare 3`. Tiers: `common`, `uncommon`, `rare`, `epic`, `legendary`. Count defaults to 1, range 1–64 per player. The console must use a name or suitable player selector instead of `@s`. Admin grants bypass new-award enable/exclusion settings deliberately and are labeled `advrewards:admin/<tier>`; they do not mark any real advancement complete. Bare vanilla `/give` cannot mint an authorized chest.

`status` counts ledger records: deliberately destroyed unopened tokens still count as unopened. Recovery does not replace destroyed tokens. Tab completion is available for subcommands, tiers, player targets and advancement IDs. No destructive progression-reset command is provided.

Forge **1.20.1 / 47.2.0**, official mappings, **Java 17**. No runtime libraries beyond Forge/Minecraft.

Completing a vanilla or modded advancement awards an owner-bound, nonplaceable reward chest item. Five tiers contain progressively better, randomized rewards. Right-click a chest to consume its token and open a titled six-row reward inventory. Uncollected contents survive closing, disconnecting and normal server restarts.

## Build and install

Use a Java 17 JDK. The included Gradle 8.8 wrapper downloads the build tool automatically. From this directory:

```sh
./gradlew test build
# Windows:
gradlew.bat test build
```

Gradle downloads Forge/Minecraft artifacts on the first run. The distributable is `build/libs/advancement-rewards-1.1.0.jar`, reobfuscated by ForgeGradle. Install the jar on **both server and every client**, using matching Minecraft/Forge versions. A dedicated server requires no graphical classes. Existing worlds are supported; existing completed advancements are not awarded retroactively. Only new completion events count.

Development: `./gradlew runClient` or `./gradlew runServer`. Accept the development server EULA yourself when prompted. The supplied gift icon is at `assets/advrewards/textures/item/reward_chest.png`. Resource packs can replace it; the reward itself is not a vehicle or block.

## Player use

* Complete an advancement to receive a chest directly in a normal inventory slot. No chest blocks are placed.
* Right-click it in either hand. The token is consumed even in creative mode. Take rewards normally or shift-click them.
* Reward slots are withdrawal-only. You cannot insert inventory items by clicking, shift-click, drag or number-key swaps. As a safety exception, any stack still on your cursor at close (even one picked up from your own inventory) returns to your owner-bound reward escrow rather than being dropped.
* If the inventory was full when the award was issued, free a slot and run **`/advrewards recover`**. No operator permission is necessary; this command can only access its caller's rewards.
* The same command reopens **one** unclaimed reward inventory. Repeat after closing it to process additional rewards. Rewards are processed in issuance order.
* Closing with a cursor stack returns that stack to reward escrow, not to the ground. Shift-click with a full inventory leaves the stack in escrow. This also applies on ordinary disconnect. Dropping items deliberately with the drop key/outside the GUI remains normal Minecraft behavior.
* Data packs that produce more than 54 stacks are supported: the first page is shown; close and recover again to access remaining stacks. No overflow is discarded. There is no next-page button.
* Chests are owner-bound. A recipient of a traded/stolen/copied chest cannot use it. Issued tokens that you deliberately destroy are not automatically replaced. Pending **loot** and never-delivered **tokens** can be recovered; arbitrary item loss is not an insurance mechanism.

## Configuration

Forge generates `<world>/serverconfig/advrewards-server.toml` on first world load. This is a **server** config and is synchronized to clients. For new-world defaults, put a copy in `defaultconfigs/`. Edit with the server stopped for predictable administration; Forge config reload events invalidate classification cache. `/reload` reloads data packs and also invalidates classification cache, but does not guarantee TOML rereading.

Representative settings (the actual generated file includes all five tier sections):

```toml
enabled = true
duplicateProtection = true
excludeRecipes = true
excludedAdvancements = ["examplemod:technical/*", "minecraft:story/root"]
difficultyOverrides = ["minecraft:end/kill_dragon=legendary", "minecraft:nether/all_effects=legendary", "minecraft:adventure/kill_all_mobs=epic", "examplemod:boss_victory=epic"]

[tiers.common]
enabled = true
minRolls = 2
maxRolls = 3
lootTable = "advrewards:rewards/common"
```

Sections: `common`, `uncommon`, `rare`, `epic`, `legendary`. Minimum/maximum rolls are 1–9; reversed values are normalized. These count independent table draws, **not guaranteed item stacks**. Built-ins each draw one weighted entry, and their `set_count` functions control item quantity. Customize stack quantity ranges in the loot JSON. Tier toggles/global enable affect **new awards** only, not recovery or existing chests. A completion while disabled/excluded is not queued for later backfill.

Exclusions match exact IDs or a single trailing `*` prefix wildcard; no regex or general glob. Recipes (`namespace:recipes/...`) are excluded by default, including modded recipes. Other hidden/root advancements are included unless explicitly excluded. Overrides are exact `namespace:path=tier`, case-insensitive tier names; the last valid matching override wins. Invalid overrides are ignored. Use valid names: common, uncommon, rare, epic, legendary.

`duplicateProtection=true` records a per-player advancement receipt in the world ledger, independent of player entity/death. Revoke/regrant does not farm rewards. Setting it to `false` intentionally permits each repeated completion event to create a **new UUID**, useful for reset-based servers. Receipts are still recorded, so turning it back on suppresses repeats. **This option never disables chest UUID anti-duplication or owner checks.**

## Loot customization with data packs

Built-in tables live at `data/advrewards/loot_tables/rewards/{tier}.json`. Override those paths with a world data pack, or point `lootTable` at your own ID. Use pack format 15 and loot type `minecraft:chest`. All normal vanilla/modded registered items and loot functions are available. Example world pack:

```text
<world>/datapacks/my_rewards/
  pack.mcmeta
  data/advrewards/loot_tables/rewards/common.json
```

`pack.mcmeta`:
```json
{"pack":{"pack_format":15,"description":"Custom advancement rewards"}}
```

Example table:
```json
{"type":"minecraft:chest","pools":[{"rolls":1,"entries":[
  {"type":"minecraft:item","name":"minecraft:bread","weight":4,
   "functions":[{"function":"minecraft:set_count","count":{"type":"minecraft:uniform","min":2,"max":6}}]},
  {"type":"minecraft:item","name":"minecraft:iron_ingot","weight":1}
]}]}
```

Use `/reload` after changes and inspect server log errors. A nonexistent/invalid configured table ID refuses opening without consuming the chest. A valid table whose conditions yield nothing legitimately awards nothing. Tables execute with `ORIGIN`, `THIS_ENTITY` and player luck using the vanilla chest parameter set. Loot is generated once **on first successful opening**, not on award; data-pack changes affect unopened chests, but never reroll opened ones. The tier is fixed when earned. Server operators/data packs are trusted and should not configure enormous or recursive tables.

Built-ins: common food/coal/basic tools; uncommon iron gear/gold/food/building blocks; rare diamonds/emeralds/enchantment-level books/materials; epic enchanted diamond gear/treasure-capable books/apples; legendary netherite materials/occasional gear, explicit high-level enchantments, mending and rare resources. Each draw is weighted, not a guarantee of every listed item. Tune these defaults to your server economy.

## How classification works

The classifier reads the advancement's actual criterion serialization (trigger and nested predicates), AND requirement-group count, parent depth and display frame. It does **not** score the advancement ID/title. Serialized boss entity predicates weigh heavily; dimension, rare material, count, item/effect cardinality and certain trigger predicates contribute. Parent depth and requirement complexity are capped so giant generated trees do not automatically become legendary. Challenge/goal frames add weight. Serialized predicates that mention a boss only indirectly can overestimate difficulty; a mod's opaque/custom criterion semantics cannot be inferred reliably. Use overrides for these cases. Default exact overrides demonstrate key major vanilla achievements.

Structure: `score = capped depth + capped (AND groups - 1) + frame weight + predicate effort`. Tier thresholds are 5/10/16/24. OR alternatives within one requirement group do not count as independent mandatory tasks. Results are cached by advancement ID and invalidated on data-pack sync/reload/server stop/config reload. Unknown predicates still receive structural scoring, so all modded advancement triggers work without integration code.

## Persistence, security and durability

`<world>/data/advrewards_ledger.dat` is overworld `SavedData`, shared across dimensions. It contains owner UUIDs, advancement receipts, reward UUIDs, immutable authoritative tier/source, state and pending item NBT. Back up **the entire world**, including player data and this file, together.

State machine:

```text
WAITING (durable intent; inventory full is fine)
  -> ISSUED (physical chest delivered)
  -> OPENED (loot rolled once, held in ledger; token consumed)
  -> CLAIMED (empty, permanent UUID tombstone)
```

A token left from an interrupted delivery can also open a WAITING record. Every transition occurs on the server game thread. A per-UUID session lock prevents concurrent views. A record already OPENED/CLAIMED can never be rolled using a copied token. `/recover` opens its stored loot only. Item NBT (`RewardId`, `Owner`, `Tier`, `Advancement`) is **not trusted** for ownership, tier, source or loot. Only the ID selects an existing ledger record, checked against the authenticated player's UUID. A forged `/give` item cannot mint a reward. Changing decorative NBT can change its displayed name but never its actual contents. Operators in creative mode can already create arbitrary loot; this is not an anti-cheat replacement.

The ledger is marked dirty for slot changes and explicitly saved at issuance, opening and close. Loot generation errors preserve the unopened token. Full delivery never spawns reward tokens on the ground. There is **no cross-file transactional filesystem** in Minecraft: player inventories, ledger, chunks and cursor packets do not commit atomically. An OS crash/kill/power failure between saves may roll back recent transfers, lose a just-delivered token or duplicate already-withdrawn items if player data and the ledger land at different checkpoints. Ledger-before-consume favors recoverability and prevents ordinary copied-token rerolling, but cannot promise crash-exactly-once item transfers. Vanilla autosaves/clean shutdowns are supported; use consistent backups and `/save-all flush` before planned restarts. Manual partial-file rollback has the same limitation. An external transactional inventory system would be required for stronger guarantees.

Receipts and UUID tombstones are intentionally retained; storage grows with total awards (plus pending loot). Do not prune records or edit state casually: deleting receipts allows repeat awards, and restoring old OPENED snapshots can duplicate claims. No SQL/database or client custom packet handlers are needed.

## Project map and validation

`AdvancementRewards` registers item/events/config; `RewardCommands` registers commands; `RewardConfig` defines TOML; `DifficultyClassifier` + pure `DifficultyScore` implement classification; `Tier` owns tier presentation; `RewardLedger` owns persistent authority; `RewardService` handles issuance, loot and recovery; `RewardChestItem` is the token; `RewardContainer`/`RewardMenu` expose escrow safely via vanilla GUI protocol.

JUnit covers pure scoring boundaries, clamping and structural/predicate contribution. It is not an integration test of Minecraft menus or persistence. Follow `TEST_PLAN.md` on a disposable dedicated server, especially GUI edge cases and modded criteria. See `BUILD_REPORT.md` for the delivered artifact's compilation and test results. Interactive Minecraft and multiplayer gameplay have not been verified.


## Features added in 1.3.0

| System | How it works | Config section |
|---|---|---|
| Guaranteed rewards | Every chest also rolls `rewards/guaranteed/<tier>` once. | `tiers.<tier>.guaranteedTable` |
| Bonus rewards | Chance of one extra roll from the next tier's table. | `tiers.<tier>.bonusChance` |
| Category loot | Advancement ID prefix selects a category table (mining, farming, nether, end, exploration, combat). | `loot.categoryTables`, `loot.categoryRollChance` |
| Hidden advancements | Secret advancements add a roll from `rewards/hidden`. | `loot.hiddenAdvancementRewards` |
| Jackpot | Per-tier chance of a roll from `rewards/jackpot`; broadcast to the server. | `tiers.<tier>.jackpotChance`, `loot.jackpotTable` |
| Milestone bonus | Every N Epic/Legendary advancements grants a bonus chest. | `bonus.*` |
| Chest upgrade | `/advrewards upgrade <tier>` | `upgrades.*` |
| Mimic | Chance per opened chest; kill it for extra loot. | `mimic.*` |
| Collection | Open every tier once for a completion chest. | `multiplayer.collection.*` |
| Reward history | `/advrewards history [count]` | n/a |
| Server First | Extra chest for the first player to complete an advancement. | `multiplayer.serverFirst.*` |
| Legendary announcement | Global chat message. | `multiplayer.announceLegendary` |
| Leaderboard | `/advrewards leaderboard` (Legendary first, then Epic). | n/a |
| Team rewards | Scoreboard-team members get a chest for listed cooperative advancements. | `multiplayer.team.*` |

Item drop probabilities and min/max quantities live in the loot tables (`data/advrewards/loot_tables/rewards/`), so a data pack can override any of them.
Chests stack to 1 on purpose: each carries a unique ledger ID, which is what prevents duplication.

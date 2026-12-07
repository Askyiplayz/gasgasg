# Changelog

## 1.3.1
- Fixed: players received two chests per advancement. The Server First bonus chest fired for every advancement when only one player existed (always in singleplayer). It now only applies once at least two different players are known, and its default minimum tier is Rare.

## 1.3.0
Implements the remaining items from the feature checklist.
- Loot: per-tier guaranteed rolls, random bonus rolls (chance of a roll from the next tier's table), category tables (exploration, combat, mining, farming, nether, end), an exclusive hidden-advancement table, and a Jackpot table with a per-tier chance.
- Chest Upgrade: `/advrewards upgrade <tier>` consumes 3 unopened chests (configurable) for one chest of the next tier.
- Mimic: configurable chance that an opened chest spawns a tier-scaled Mimic; killing it drops extra loot. Rewards are never withheld.
- Collection: open one chest of every tier for a one-time completion chest. `/advrewards collection`.
- Reward History: `/advrewards history [count]`.
- Milestone bonus: every N Epic/Legendary advancements grants a bonus chest.
- Multiplayer: Server First extra chest, Legendary chat announcement, `/advrewards leaderboard`, and Team Rewards for cooperative advancements (vanilla scoreboard teams).
- Opening now prints a chat summary with each item coloured by its rarity, and jackpots are broadcast.
- Config: separate particle and sound toggles, per-tier open sound, jackpot/bonus chances, guaranteed table, plus sections for every new system.
- Ledger schema is now 2; 1.2 data loads unchanged.

## 1.2.0
- New mod icon (`logo.png`) and a pixel-art gift-box item texture.
- Each tier has its own ribbon colour: Common red, Uncommon green, Rare blue, Epic purple, Legendary gold. Models switch client-side from the stack's `Tier` NBT, so existing chests update too.
- Epic and Legendary chests have the enchantment glint.
- Tier-specific particles and sounds on delivery, on opening, and a faint aura while a chest is held. Toggle with `effects` in the server config.

## 1.1.0

- Replaced the chest-minecart item icon with the user's original 16×16 gift PNG.
- Removed consumed tokens explicitly across the owner's inventory and offhand, including duplicate copies of the same reward UUID.
- Returned an empty item-use result after consumption to prevent vanilla creative stack restoration.
- Added automatic stale-token removal when an already-opened token is used. Unclaimed loot remains in recovery.
- Added `/advrewards help`, `status`, `cleanup`, `classify <advancement>` and permission-level-2 `give <players> <tier> [count]`.
- Preserved `/advrewards recover` and version 1.0.0 world-data compatibility.

Compilation and the existing four score tests pass. New consumption, command permission and texture behavior still require the manual checks in `TEST_PLAN.md` on a Minecraft client/server.

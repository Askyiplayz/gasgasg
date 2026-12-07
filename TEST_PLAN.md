# Manual acceptance / regression plan

Use a disposable Minecraft 1.20.1 Forge 47.2.0 dedicated server, Java 17, two clients with this mod, and a clean world. Back up before testing. Run `gradle test build` first; check loot/data-pack logs at startup and on reload.

## Issuance and per-player receipts

1. As an operator use `/advancement grant @s only minecraft:story/mine_stone`. Expect one nonplaceable item with Common or configured tier name. `/data get entity @s Inventory` shows RewardId, Owner, Tier and Advancement.
2. Revoke that advancement and grant it again: no second chest with default duplicate protection. Die/respawn, change dimension, disconnect/reconnect and repeat: still no second chest.
3. Second player completes the same advancement: independent chest and unique UUID. First player's token cannot open for the second player.
4. Grant an ordinary recipe advancement: no reward by default. Disable recipe exclusion/restart and use a previously unreceived recipe advancement: reward appears.
5. Disable global rewards, or one tier, restart and grant a new eligible advancement: no award. Existing chests/recovery still function.
6. Set duplicateProtection false/restart, revoke/regrant an eligible advancement twice: two unique UUID rewards. Restore true and repeat: no new reward.

## Full inventory and GUI safety

7. Fill all 36 inventory slots, grant a new eligible advancement. No dropped entity and no replaced inventory item. Notification says pending. Free one slot, `/advrewards recover`: chest delivered exactly once; repeat command does not issue it again. Restart with a WAITING award and test again.
8. Open in main hand, then a different chest in offhand; each token consumed once and opens titled 54-slot GUI. Creative also consumes the actual token. Opening inside another menu is refused.
9. Take some loot, close, `/advrewards recover`: only remainder appears. Take all and close; subsequent recovery does not reopen the empty award. Restart with partial loot and verify exact item NBT persists.
10. Fill inventory and shift-click a reward: it stays in its slot. Put a reward on the cursor, close/disconnect: it returns to pending loot rather than dropping. Free space and recover, including after server restart.
11. Attempt insertion via normal click, shift-click from player inventory, number-key hotbar swap, offhand swap, drag, double-click collect and creative clicks. Reward slots never accept foreign stacks. Withdrawals remain correct. Explicit intentional dropping behaves like vanilla.
12. Disconnect or die with reward menu open. Recover as the same UUID after reconnect/respawn; no stale session lock, no reroll, no disappeared unclaimed stacks. Test server clean stop with open menu.
13. Make a custom loot table emit >54 stacks, including an oversized stack. Open, close and repeatedly recover: every stack reachable, no truncation, no oversized stack remains in a slot. Cursor return works even with page overflow.

## UUID authority and stale tokens

14. Before opening, copy a token with creative saved hotbar or operator NBT commands. First copy rolls once. Every other copy is refused after OPENED or CLAIMED; recovery uses the same previously rolled remainder, never new loot. Try rapid use packets, both hands, and `/recover` while menu is open.
15. Set duplicateProtection false: repeat copied-token test, still refused.
16. Forge/change Tier, Advancement and Owner NBT on a valid token: actual tier/owner/source still taken from ledger. Random RewardId or `/give advrewards:reward_chest` without UUID is refused. A token belonging to another player is refused even if decorative Owner NBT is edited.

## Classification and data packs

17. Grant several first-time vanilla advancements: sleeping/basic resources low, exploration/gear higher, boss kills/major achievements high. Default Ender Dragon override is legendary. Inspect actual rewards, not just editable item labels.
18. Add a test mod or data pack with custom advancement IDs, nested vanilla criterion predicates, goal/challenge frames, deep parents, AND and OR requirements. Completion receives a reward without hard-coded integration. Identical predicates under different IDs should get the same score absent depth/frame differences or overrides.
19. Override a mod advancement to epic in TOML; exclude another exact ID and namespace prefix. Restart and test previously unreceived advancements. Unknown custom triggers should still work, with structural fallback; configure ambiguous cases.
20. Replace common table through data pack with a recognizable item/count, `/reload`, open an unopened common chest: new contents. Partially opened old chest keeps original contents. Check all five default tables for item validity and enchanted books/equipment with real enchantment NBT.
21. Configure missing table ID: open fails, logs error, token remains. Fix config/restart and retry same token: succeeds. Reverse min/max and test bounded draw counts. Valid table that conditionally rolls nothing is allowed and consumes token without rerolls.

## Durability / operational limits

22. Complete awards and make partial claims; `/save-all flush`, clean restart: receipts, issued tokens and exact pending loot remain consistent across dimensions and player death.
23. Optional destructive test: kill server between open/claim/save, compare with README crash limitations. No guarantee of atomic rollback between player data and SavedData is claimed. Never treat partial-file backups as safe transactional restores.
24. Check server log and client log for exceptions throughout; profile a batch of advancement completions on a large test world if using a large modpack. Ledger saves are synchronous at lifecycle checkpoints and tombstones deliberately accumulate.

## Version 1.1.0 regression checks (manual; not yet executed)

1. Replace the 1.0.0 JAR on server and clients with 1.1.0; keep the same world. Existing unopened chests must still work and use the supplied gift icon, with transparent background.
2. In survival, open a chest in the main hand and then one in the offhand. The chest must disappear immediately; closing/reopening the player inventory and reconnecting must not bring it back. Uncollected rewards must remain recoverable.
3. Repeat in creative. Vanilla creative-mode stack preservation must not restore the chest. Test both hands, reconnect and inspect the slot.
4. As operator, copy an unopened chest's full NBT to another inventory slot. Open one copy: all matching tokens in your inventory/offhand must vanish, and exactly one reward inventory must be generated. A copy kept in an external container must never roll more loot when retrieved and used; it should be cleaned up instead.
5. Put a stale token from a previous opening in inventory and run `/advrewards cleanup`. Only owned OPENED/CLAIMED tokens should disappear. Unopened, another player's and unknown tokens must remain. Existing pending loot must be unaffected.
6. Check `/advrewards`, `help`, `status` and `classify minecraft:end/kill_dragon`. Try an unknown advancement ID. Check tab suggestions. `status` must never reveal another player's counts.
7. With permission level 2, run `/advrewards give @s rare 3`. Each item must have a distinct reward UUID, be owner-bound and open once. Try a full inventory: waiting tokens must be delivered after space is freed via `recover`. Test an online player name, multiple targets and console grants.
8. As a non-operator, ensure `give` is unavailable and cannot execute even if entered manually. Counts 0, negative numbers and 65 must be rejected. Self-service commands remain available.
9. Disable new advancement awards and verify admin grants remain explicitly usable while normal advancement awards stop; old chests and recovery remain usable.


## 1.3.0 additions (manual, not yet run)
- Set a tier's `jackpotChance` to 1.0: opening shows the jackpot broadcast and extra loot.
- Set `mimic.chance` to 1.0: a Mimic spawns; killing it drops items once only; peaceful difficulty spawns none.
- `/advrewards give @s common 3`, then `/advrewards upgrade common`: 3 chests consumed, 1 uncommon issued, with a full inventory too.
- Open one chest of each tier (not admin-given): the collection chest arrives exactly once.
- Two players on a scoreboard team, one completes `minecraft:nether/summon_wither`: the other receives a lower-tier chest, and no second chest when they complete it later.
- Complete an advancement as the first player: Server First chest and broadcast; a second player gets none.
- Obtain a Legendary chest: global chat announcement. Check `/advrewards leaderboard` and `/advrewards history`.
- Restart the server: history, collection, server-first claims and milestone counters persist.

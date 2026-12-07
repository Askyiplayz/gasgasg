package dev.skycompany.advrewards;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.Advancement;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

public final class RewardService {
    private RewardService() {}
    private record Issued(RewardLedger.Reward reward, Component label) {}
    private record Generated(List<ItemStack> items, boolean jackpot) {}

    // ---------------------------------------------------------------- awarding

    public static void award(ServerPlayer player, Advancement advancement) {
        if (!RewardConfig.ENABLED.get() || DifficultyClassifier.excluded(advancement.getId())) return;
        Tier tier = DifficultyClassifier.classify(advancement);
        if (!enabled(tier)) return;
        RewardLedger ledger = RewardLedger.get(player.server);
        ledger.rememberName(player.getUUID(), player.getGameProfile().getName());
        ResourceLocation id = advancement.getId();
        RewardLedger.Reward main = ledger.award(player.getUUID(), id, tier, RewardConfig.DUPLICATE_PROTECTION.get());
        if (main == null) return;
        Component label = advancement.getChatComponent();
        List<Issued> issued = new ArrayList<>();
        issued.add(new Issued(main, label));

        // Server First: extra chest for the first player ever to complete this advancement.
        // "First" is meaningless with a single player (singleplayer would pay a bonus chest for every advancement),
        // so it only applies once the ledger has seen at least two different players.
        if (RewardConfig.SERVER_FIRST.get() && ledger.knownPlayers() >= 2
            && tier.ordinal() >= Tier.parse(RewardConfig.SERVER_FIRST_MIN_TIER.get()).ordinal()
            && ledger.claimFirst(id.toString(), player.getUUID())) {
            Tier boosted = usable(tier.shift(RewardConfig.SERVER_FIRST_BOOST.get()), tier);
            RewardLedger.Reward first = ledger.issue(player.getUUID(), id.toString(), boosted, "first");
            issued.add(new Issued(first, label));
            player.server.getPlayerList().broadcastSystemMessage(
                Component.translatable("message.advrewards.first", player.getDisplayName(), label).withStyle(ChatFormatting.YELLOW), false);
        }
        // Bonus for stacking up difficult advancements.
        int every = RewardConfig.MILESTONE_EVERY.get();
        if (every > 0 && tier.ordinal() >= Tier.EPIC.ordinal() && ledger.bumpDifficult(player.getUUID()) % every == 0) {
            Tier bonusTier = usable(Tier.parse(RewardConfig.MILESTONE_TIER.get()), tier);
            issued.add(new Issued(ledger.issue(player.getUUID(), "advrewards:milestone", bonusTier, "milestone"),
                Component.translatable("label.advrewards.milestone")));
            player.sendSystemMessage(Component.translatable("message.advrewards.milestone", every).withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        deliverAll(player, ledger, issued);
        shareWithTeam(player, advancement, tier, ledger, label);
    }
    private static boolean enabled(Tier tier) { return RewardConfig.TIERS.get(tier).enabled().get(); }
    private static Tier usable(Tier wanted, Tier fallback) { return enabled(wanted) ? wanted : fallback; }

    private static void shareWithTeam(ServerPlayer player, Advancement advancement, Tier tier, RewardLedger ledger, Component label) {
        if (!RewardConfig.TEAM_ENABLED.get() || player.getTeam() == null
            || !DifficultyClassifier.matches(RewardConfig.TEAM_ADVANCEMENTS.get(), advancement.getId())) return;
        Tier shared = tier.shift(-RewardConfig.TEAM_TIER_DROP.get());
        if (!enabled(shared)) return;
        int radius = RewardConfig.TEAM_RADIUS.get();
        for (ServerPlayer other : new ArrayList<>(player.server.getPlayerList().getPlayers())) {
            if (other == player || other.getTeam() != player.getTeam()) continue;
            if (radius > 0 && (other.level() != player.level() || other.distanceToSqr(player) > (double) radius * radius)) continue;
            RewardLedger.Reward reward = ledger.award(other.getUUID(), advancement.getId(), shared, RewardConfig.DUPLICATE_PROTECTION.get());
            if (reward == null) continue;
            reward.source = "team";
            ledger.rememberName(other.getUUID(), other.getGameProfile().getName());
            other.sendSystemMessage(Component.translatable("message.advrewards.team", player.getDisplayName(), label).withStyle(ChatFormatting.AQUA));
            deliverAll(other, ledger, List.of(new Issued(reward, label)));
        }
    }

    private static void deliverAll(ServerPlayer player, RewardLedger ledger, List<Issued> issued) {
        ledger.checkpoint(player.server); // Write the intent before attempting delivery.
        boolean waiting = false;
        for (Issued item : issued) {
            if (!deliver(player, ledger, item.reward())) waiting = true;
            announceLegendary(player, item.reward(), item.label());
        }
        if (waiting) player.sendSystemMessage(Component.translatable("message.advrewards.pending"));
    }
    private static void announceLegendary(ServerPlayer player, RewardLedger.Reward reward, Component label) {
        if (!RewardConfig.ANNOUNCE_LEGENDARY.get() || reward.tier != Tier.LEGENDARY || "admin".equals(reward.source)) return;
        player.server.getPlayerList().broadcastSystemMessage(
            Component.translatable("message.advrewards.legendary", player.getDisplayName(), label).withStyle(ChatFormatting.GOLD), false);
    }
    private static boolean deliver(ServerPlayer player, RewardLedger ledger, RewardLedger.Reward reward) {
        if (reward.state != RewardLedger.State.WAITING) return false;
        // Inventory.add may partially insert general stacks; ours has max stack size/count 1.
        if (!player.getInventory().add(RewardChestItem.create(reward))) return false;
        reward.state = RewardLedger.State.ISSUED;
        RewardEffects.delivered(player, reward.tier);
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        ledger.checkpoint(player.server);
        return true;
    }
    public static int recover(ServerPlayer player) {
        if (player.containerMenu != player.inventoryMenu) {
            player.sendSystemMessage(Component.translatable("message.advrewards.busy"));
            return 0;
        }
        RewardLedger ledger = RewardLedger.get(player.server);
        int delivered = 0;
        RewardLedger.Reward pending = null;
        for (RewardLedger.Reward reward : ledger.owned(player.getUUID())) {
            if (reward.state == RewardLedger.State.WAITING && deliver(player, ledger, reward)) delivered++;
            if (pending == null && reward.state == RewardLedger.State.OPENED && !ledger.active(reward.id)) pending = reward;
        }
        if (pending != null) openMenu(player, ledger, pending);
        player.sendSystemMessage(Component.translatable("message.advrewards.recover", delivered));
        return delivered + (pending == null ? 0 : 1);
    }

    // ----------------------------------------------------------------- opening

    public static boolean openItem(ServerPlayer player, ItemStack stack) {
        if (player.containerMenu != player.inventoryMenu) {
            player.sendSystemMessage(Component.translatable("message.advrewards.busy")); return false;
        }
        RewardLedger ledger = RewardLedger.get(player.server);
        RewardLedger.Reward reward = stack.hasTag() && stack.getTag().hasUUID("RewardId")
            ? ledger.find(stack.getTag().getUUID("RewardId")) : null;
        if (reward == null || !reward.owner.equals(player.getUUID()) || ledger.active(reward.id)) {
            player.sendSystemMessage(Component.translatable("message.advrewards.invalid")); return false;
        }
        if (reward.state == RewardLedger.State.OPENED || reward.state == RewardLedger.State.CLAIMED) {
            removeTokens(player, reward.id);
            player.sendSystemMessage(Component.literal("Already-opened chest removed. Use /advrewards recover for unclaimed loot."));
            return true;
        }
        Generated generated;
        try { generated = generate(player, reward); }
        catch (RuntimeException ex) {
            AdvancementRewards.LOGGER.error("Could not roll reward {} for {}", reward.id, reward.owner, ex);
            player.sendSystemMessage(Component.translatable("message.advrewards.loot_error")); return false;
        }
        // All of this runs on the server thread: authority changes before the physical token is consumed.
        reward.loot = generated.items();
        reward.state = RewardLedger.State.OPENED;
        ledger.checkpoint(player.server);
        removeTokens(player, reward.id); // Remove this token and any copies, including the offhand.
        RewardEffects.opened(player, reward.tier);
        if (generated.jackpot()) {
            RewardEffects.jackpot(player);
            if (RewardConfig.JACKPOT_ANNOUNCE.get()) player.server.getPlayerList().broadcastSystemMessage(
                Component.translatable("message.advrewards.jackpot", player.getDisplayName(), reward.tier.title()).withStyle(ChatFormatting.GOLD), false);
        }
        checkCollection(player, ledger, reward);
        openMenu(player, ledger, reward);
        summarize(player, reward.tier, generated.items());
        Mimic.maybeSpawn(player, reward.tier);
        return true;
    }

    private static void checkCollection(ServerPlayer player, RewardLedger ledger, RewardLedger.Reward reward) {
        if (!RewardConfig.COLLECTION_ENABLED.get() || "admin".equals(reward.source)) return;
        var got = ledger.collect(player.getUUID(), reward.tier);
        for (Tier t : Tier.values()) if (enabled(t) && !got.contains(t.id())) return;
        if (!ledger.markCollectionDone(player.getUUID())) return;
        Tier prize = usable(Tier.parse(RewardConfig.COLLECTION_TIER.get()), reward.tier);
        player.sendSystemMessage(Component.translatable("message.advrewards.collection").withStyle(ChatFormatting.GOLD));
        deliverAll(player, ledger, List.of(new Issued(ledger.issue(player.getUUID(), "advrewards:collection", prize, "collection"),
            Component.translatable("label.advrewards.collection"))));
    }

    /** Chat summary with each item coloured by its own rarity. */
    private static void summarize(ServerPlayer player, Tier tier, List<ItemStack> items) {
        MutableComponent line = Component.translatable("message.advrewards.contents", tier.title());
        int shown = 0;
        for (ItemStack s : items) {
            if (s.isEmpty()) continue;
            if (shown++ >= 10) { line.append(Component.literal(" ...").withStyle(ChatFormatting.GRAY)); break; }
            line.append(Component.literal(shown == 1 ? " " : ", "));
            line.append(Component.literal(s.getCount() + "x ").withStyle(ChatFormatting.GRAY));
            line.append(s.getHoverName().copy().withStyle(s.getRarity().color));
        }
        player.sendSystemMessage(line);
    }

    private static void removeTokens(ServerPlayer player, UUID id) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack candidate = player.getInventory().getItem(i);
            if (candidate.is(AdvancementRewards.CHEST.get()) && candidate.hasTag()
                && candidate.getTag().hasUUID("RewardId") && id.equals(candidate.getTag().getUUID("RewardId")))
                player.getInventory().setItem(i, ItemStack.EMPTY);
        }
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        player.containerMenu.broadcastChanges();
    }
    public static int cleanup(ServerPlayer player) {
        if (player.containerMenu != player.inventoryMenu) {
            player.sendSystemMessage(Component.translatable("message.advrewards.busy")); return 0;
        }
        RewardLedger ledger = RewardLedger.get(player.server);
        int removed = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.is(AdvancementRewards.CHEST.get()) || !stack.hasTag() || !stack.getTag().hasUUID("RewardId")) continue;
            RewardLedger.Reward r = ledger.find(stack.getTag().getUUID("RewardId"));
            if (r != null && r.owner.equals(player.getUUID())
                && (r.state == RewardLedger.State.OPENED || r.state == RewardLedger.State.CLAIMED)) {
                removed += stack.getCount(); player.getInventory().setItem(i, ItemStack.EMPTY);
            }
        }
        player.getInventory().setChanged(); player.inventoryMenu.broadcastChanges();
        return removed;
    }

    // ---------------------------------------------------------------- upgrades

    /** Consumes {@code cost} unopened chests of {@code from} and issues one chest of the next tier. Ledger state, not NBT, decides validity. */
    public static int upgrade(ServerPlayer player, Tier from) {
        if (!RewardConfig.UPGRADES_ENABLED.get()) { player.sendSystemMessage(Component.literal("Chest upgrades are disabled.")); return 0; }
        if (player.containerMenu != player.inventoryMenu) { player.sendSystemMessage(Component.translatable("message.advrewards.busy")); return 0; }
        Tier to = from.shift(1);
        if (to == from || !enabled(to)) { player.sendSystemMessage(Component.literal("There is no enabled tier above " + from.id() + ".")); return 0; }
        RewardLedger ledger = RewardLedger.get(player.server);
        int cost = RewardConfig.UPGRADE_COST.get();
        List<Integer> slots = new ArrayList<>();
        List<RewardLedger.Reward> picked = new ArrayList<>();
        for (int i = 0; i < player.getInventory().getContainerSize() && picked.size() < cost; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.is(AdvancementRewards.CHEST.get()) || !stack.hasTag() || !stack.getTag().hasUUID("RewardId")) continue;
            RewardLedger.Reward r = ledger.find(stack.getTag().getUUID("RewardId"));
            if (r == null || !r.owner.equals(player.getUUID()) || r.state != RewardLedger.State.ISSUED
                || r.tier != from || ledger.active(r.id) || picked.contains(r)) continue;
            slots.add(i); picked.add(r);
        }
        if (picked.size() < cost) {
            player.sendSystemMessage(Component.literal("You need " + cost + " unopened " + from.id() + " chests to upgrade (found " + picked.size() + ")."));
            return 0;
        }
        for (RewardLedger.Reward r : picked) { r.state = RewardLedger.State.CLAIMED; r.loot.clear(); }
        RewardLedger.Reward upgraded = ledger.issue(player.getUUID(), "advrewards:upgrade/" + from.id(), to, "upgrade");
        ledger.checkpoint(player.server); // Consumption and the new chest are recorded before any item moves.
        for (int slot : slots) player.getInventory().setItem(slot, ItemStack.EMPTY);
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        player.sendSystemMessage(Component.literal("Combined " + cost + " " + from.id() + " chests into one ").append(to.title()).append(Component.literal(" chest.")));
        deliverAll(player, ledger, List.of(new Issued(upgraded, Component.translatable("label.advrewards.upgrade"))));
        return 1;
    }

    /** Admin grants always mint distinct ledger-backed tokens, never bare /give items. */
    public static void grant(ServerPlayer player, Tier tier, int count) {
        RewardLedger ledger = RewardLedger.get(player.server);
        List<RewardLedger.Reward> created = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            RewardLedger.Reward r = ledger.award(player.getUUID(),
                new ResourceLocation(AdvancementRewards.MOD_ID, "admin/" + tier.id()), tier, false);
            r.source = "admin";
            created.add(r);
        }
        ledger.checkpoint(player.server);
        for (RewardLedger.Reward reward : created) deliver(player, ledger, reward);
        player.sendSystemMessage(Component.literal("Received " + count + " " + tier.id()
            + " reward chest(s). If your inventory is full, use /advrewards recover."));
    }

    // -------------------------------------------------------------- generation

    private static Generated generate(ServerPlayer player, RewardLedger.Reward reward) {
        Tier tier = reward.tier;
        RewardConfig.TierOptions options = RewardConfig.TIERS.get(tier);
        MinecraftServer server = player.server;
        LootParams params = params(player.serverLevel(), player.position(), player, player.getLuck());
        var random = player.getRandom();
        int min = Math.min(options.min().get(), options.max().get());
        int max = Math.max(options.min().get(), options.max().get());
        int draws = min + random.nextInt(max - min + 1);
        List<ItemStack> items = new ArrayList<>();
        roll(items, server, options.table().get(), params, draws, true);
        roll(items, server, options.guaranteedTable().get(), params, 1, false);
        String category = categoryTable(reward.advancement);
        if (category != null && random.nextDouble() < RewardConfig.CATEGORY_CHANCE.get()) roll(items, server, category, params, 1, false);
        if (RewardConfig.HIDDEN_ENABLED.get() && isHidden(server, reward.advancement)) roll(items, server, RewardConfig.HIDDEN_TABLE.get(), params, 1, false);
        if (random.nextDouble() < options.bonusChance().get())
            roll(items, server, RewardConfig.TIERS.get(tier.shift(1)).table().get(), params, 1, false);
        boolean jackpot = random.nextDouble() < options.jackpotChance().get()
            && roll(items, server, RewardConfig.JACKPOT_TABLE.get(), params, 1, false);
        return new Generated(items, jackpot);
    }
    /** Extra loot dropped by a killed Mimic: one draw from the chest's own tier table. */
    public static List<ItemStack> mimicLoot(ServerLevel level, Entity mimic, Tier tier) {
        List<ItemStack> out = new ArrayList<>();
        try { roll(out, level.getServer(), RewardConfig.TIERS.get(tier).table().get(), params(level, mimic.position(), mimic, 0f), 1, false); }
        catch (RuntimeException ex) { AdvancementRewards.LOGGER.error("Could not roll mimic loot", ex); }
        return out;
    }
    private static LootParams params(ServerLevel level, Vec3 origin, Entity entity, float luck) {
        return new LootParams.Builder(level)
            .withParameter(LootContextParams.ORIGIN, origin)
            .withParameter(LootContextParams.THIS_ENTITY, entity)
            .withLuck(luck).create(LootContextParamSets.CHEST);
    }
    /** Rolls a table {@code draws} times into {@code out}. A required table throws when missing; optional ones are skipped. */
    private static boolean roll(List<ItemStack> out, MinecraftServer server, String tableId, LootParams params, int draws, boolean required) {
        ResourceLocation id = tableId == null || tableId.isBlank() ? null : ResourceLocation.tryParse(tableId);
        if (id == null) {
            if (required) throw new IllegalArgumentException("Invalid configured loot table ID");
            return false;
        }
        LootTable table = server.getLootData().getLootTable(id);
        if (table == LootTable.EMPTY) {
            if (required) throw new IllegalArgumentException("Missing or empty loot table " + id);
            AdvancementRewards.LOGGER.warn("Optional loot table {} is missing; skipped", id);
            return false;
        }
        for (int i = 0; i < draws; i++) {
            for (ItemStack stack : table.getRandomItems(params)) {
                // Normalize oversize custom table stacks without discarding any items.
                int remaining = stack.getCount();
                while (remaining > 0) {
                    ItemStack part = stack.copy(); part.setCount(Math.min(remaining, stack.getMaxStackSize()));
                    out.add(part); remaining -= part.getCount();
                }
            }
        }
        return true;
    }
    private static String categoryTable(String advancement) {
        String best = null; int bestLen = -1;
        for (String entry : RewardConfig.CATEGORY_TABLES.get()) {
            String[] parts = entry.split("=", 2);
            if (parts.length != 2) continue;
            String prefix = parts[0].trim();
            if (advancement.startsWith(prefix) && prefix.length() > bestLen) { best = parts[1].trim(); bestLen = prefix.length(); }
        }
        return best;
    }
    private static boolean isHidden(MinecraftServer server, String advancement) {
        ResourceLocation id = ResourceLocation.tryParse(advancement);
        if (id == null) return false;
        Advancement adv = server.getAdvancements().getAdvancement(id);
        return adv != null && adv.getDisplay() != null && adv.getDisplay().isHidden();
    }

    private static void openMenu(ServerPlayer player, RewardLedger ledger, RewardLedger.Reward reward) {
        if (!ledger.lock(reward.id)) return;
        RewardContainer inventory = new RewardContainer(ledger, reward, player.server);
        try {
            if (player.openMenu(new SimpleMenuProvider((id, playerInventory, viewer) ->
                new RewardMenu(id, playerInventory, inventory),
                Component.translatable("menu.advrewards.reward", reward.tier.title()))).isEmpty()) {
                ledger.unlock(reward.id);
            }
        } catch (RuntimeException ex) {
            ledger.unlock(reward.id);
            AdvancementRewards.LOGGER.error("Unable to open reward {}; use /advrewards recover", reward.id, ex);
        }
    }
}

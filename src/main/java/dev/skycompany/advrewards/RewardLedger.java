package dev.skycompany.advrewards;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

/** Overworld-scoped authority. Receipts/tombstones intentionally survive death, item loss and revocation. */
public final class RewardLedger extends SavedData {
    private static final String NAME = "advrewards_ledger";
    public enum State { WAITING, ISSUED, OPENED, CLAIMED }
    public static final class Reward {
        public final UUID id, owner;
        public final String advancement;
        public final Tier tier;
        /** "" for a normal advancement chest; otherwise admin, first, team, milestone, upgrade or collection. */
        public String source = "";
        public long time = System.currentTimeMillis();
        public State state = State.WAITING;
        public List<ItemStack> loot = new ArrayList<>();
        Reward(UUID id, UUID owner, String advancement, Tier tier) {
            this.id = id; this.owner = owner; this.advancement = advancement; this.tier = tier;
        }
    }
    public record Score(UUID owner, int epic, int legendary) {}

    private final Map<UUID, Set<String>> receipts = new HashMap<>();
    private final Map<UUID, Reward> rewards = new LinkedHashMap<>();
    private final Map<UUID, String> names = new HashMap<>();
    private final Map<String, UUID> firstClaims = new HashMap<>();
    private final Map<UUID, Integer> difficult = new HashMap<>();
    private final Map<UUID, Set<String>> collected = new HashMap<>();
    private final Set<UUID> collectionDone = new HashSet<>();
    // Session locks are deliberately not persisted. After restart pending inventories become recoverable.
    private final Set<UUID> active = new HashSet<>();
    public static RewardLedger get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(RewardLedger::load, RewardLedger::new, NAME);
    }
    public Reward find(UUID id) { return rewards.get(id); }
    public List<Reward> owned(UUID owner) { return rewards.values().stream().filter(r -> r.owner.equals(owner)).toList(); }
    public boolean lock(UUID id) { return active.add(id); }
    public void unlock(UUID id) { active.remove(id); }
    public boolean active(UUID id) { return active.contains(id); }
    public Reward award(UUID owner, ResourceLocation advancement, Tier tier, boolean dedup) {
        Set<String> earned = receipts.computeIfAbsent(owner, k -> new HashSet<>());
        if (dedup && earned.contains(advancement.toString())) return null;
        earned.add(advancement.toString());
        Reward reward = new Reward(UUID.randomUUID(), owner, advancement.toString(), tier);
        rewards.put(reward.id, reward);
        setDirty();
        return reward;
    }
    /** Extra chest (first-completion, milestone, upgrade, collection) that does not touch advancement receipts. */
    public Reward issue(UUID owner, String advancement, Tier tier, String source) {
        Reward reward = new Reward(UUID.randomUUID(), owner, advancement, tier);
        reward.source = source;
        rewards.put(reward.id, reward);
        setDirty();
        return reward;
    }
    public void rememberName(UUID id, String name) { if (!name.equals(names.put(id, name))) setDirty(); }
    /** Number of distinct players the ledger has ever seen. */
    public int knownPlayers() { return names.size(); }
    public String name(UUID id) { return names.getOrDefault(id, id.toString().substring(0, 8)); }
    /** True only for the first player ever to claim this advancement. */
    public boolean claimFirst(String advancement, UUID owner) {
        if (firstClaims.containsKey(advancement)) return false;
        firstClaims.put(advancement, owner); setDirty(); return true;
    }
    public int bumpDifficult(UUID owner) { int n = difficult.merge(owner, 1, Integer::sum); setDirty(); return n; }
    public Set<String> collect(UUID owner, Tier tier) {
        Set<String> set = collected.computeIfAbsent(owner, k -> new HashSet<>());
        if (set.add(tier.id())) setDirty();
        return set;
    }
    public Set<String> collected(UUID owner) { return collected.getOrDefault(owner, Set.of()); }
    public boolean collectionDone(UUID owner) { return collectionDone.contains(owner); }
    public boolean markCollectionDone(UUID owner) { boolean added = collectionDone.add(owner); if (added) setDirty(); return added; }
    /** Epic/Legendary counts. Admin grants and upgrades are excluded so the board cannot be farmed. */
    public List<Score> leaderboard(int limit) {
        Map<UUID, int[]> counts = new HashMap<>();
        for (Reward r : rewards.values()) {
            if (r.source.equals("admin") || r.source.equals("upgrade")) continue;
            if (r.tier == Tier.EPIC) counts.computeIfAbsent(r.owner, k -> new int[2])[0]++;
            else if (r.tier == Tier.LEGENDARY) counts.computeIfAbsent(r.owner, k -> new int[2])[1]++;
        }
        return counts.entrySet().stream().map(e -> new Score(e.getKey(), e.getValue()[0], e.getValue()[1]))
            .sorted((a, b) -> a.legendary() != b.legendary() ? Integer.compare(b.legendary(), a.legendary()) : Integer.compare(b.epic(), a.epic()))
            .limit(limit).toList();
    }
    public void checkpoint(MinecraftServer server) {
        setDirty();
        server.overworld().getDataStorage().save();
    }
    public static RewardLedger load(CompoundTag root) {
        RewardLedger ledger = new RewardLedger();
        ListTag receiptTags = root.getList("Receipts", Tag.TAG_COMPOUND);
        for (int i = 0; i < receiptTags.size(); i++) {
            CompoundTag tag = receiptTags.getCompound(i);
            if (!tag.hasUUID("Owner")) continue;
            Set<String> ids = new HashSet<>();
            ListTag idsTag = tag.getList("Advancements", Tag.TAG_STRING);
            for (int j = 0; j < idsTag.size(); j++) ids.add(idsTag.getString(j));
            ledger.receipts.put(tag.getUUID("Owner"), ids);
        }
        ListTag rewardTags = root.getList("Rewards", Tag.TAG_COMPOUND);
        for (int i = 0; i < rewardTags.size(); i++) {
            CompoundTag tag = rewardTags.getCompound(i);
            if (!tag.hasUUID("Id") || !tag.hasUUID("Owner")) continue;
            try {
                Reward r = new Reward(tag.getUUID("Id"), tag.getUUID("Owner"), tag.getString("Advancement"), Tier.valueOf(tag.getString("Tier")));
                r.state = State.valueOf(tag.getString("State"));
                r.source = tag.getString("Source");
                if (r.source.isEmpty() && r.advancement.startsWith("advrewards:admin/")) r.source = "admin"; // pre-1.3 data
                r.time = tag.contains("Time") ? tag.getLong("Time") : 0L;
                ListTag items = tag.getList("Loot", Tag.TAG_COMPOUND);
                for (int j = 0; j < items.size(); j++) r.loot.add(ItemStack.of(items.getCompound(j)));
                ledger.rewards.put(r.id, r);
            } catch (IllegalArgumentException ex) {
                AdvancementRewards.LOGGER.error("Ignoring invalid reward ledger entry {}", tag, ex);
            }
        }
        ListTag nameTags = root.getList("Names", Tag.TAG_COMPOUND);
        for (int i = 0; i < nameTags.size(); i++) {
            CompoundTag tag = nameTags.getCompound(i);
            if (tag.hasUUID("Owner")) ledger.names.put(tag.getUUID("Owner"), tag.getString("Name"));
        }
        ListTag firstTags = root.getList("First", Tag.TAG_COMPOUND);
        for (int i = 0; i < firstTags.size(); i++) {
            CompoundTag tag = firstTags.getCompound(i);
            if (tag.hasUUID("Owner")) ledger.firstClaims.put(tag.getString("Advancement"), tag.getUUID("Owner"));
        }
        ListTag difficultTags = root.getList("Difficult", Tag.TAG_COMPOUND);
        for (int i = 0; i < difficultTags.size(); i++) {
            CompoundTag tag = difficultTags.getCompound(i);
            if (tag.hasUUID("Owner")) ledger.difficult.put(tag.getUUID("Owner"), tag.getInt("Count"));
        }
        ListTag collectedTags = root.getList("Collected", Tag.TAG_COMPOUND);
        for (int i = 0; i < collectedTags.size(); i++) {
            CompoundTag tag = collectedTags.getCompound(i);
            if (!tag.hasUUID("Owner")) continue;
            Set<String> tiers = new HashSet<>();
            ListTag list = tag.getList("Tiers", Tag.TAG_STRING);
            for (int j = 0; j < list.size(); j++) tiers.add(list.getString(j));
            ledger.collected.put(tag.getUUID("Owner"), tiers);
        }
        ListTag doneTags = root.getList("CollectionDone", Tag.TAG_COMPOUND);
        for (int i = 0; i < doneTags.size(); i++) {
            CompoundTag tag = doneTags.getCompound(i);
            if (tag.hasUUID("Owner")) ledger.collectionDone.add(tag.getUUID("Owner"));
        }
        return ledger;
    }
    @Override public CompoundTag save(CompoundTag root) {
        root.putInt("Schema", 2);
        ListTag receiptTags = new ListTag();
        receipts.forEach((owner, ids) -> {
            CompoundTag tag = new CompoundTag(); tag.putUUID("Owner", owner);
            ListTag values = new ListTag(); ids.stream().sorted().forEach(id -> values.add(StringTag.valueOf(id)));
            tag.put("Advancements", values); receiptTags.add(tag);
        });
        root.put("Receipts", receiptTags);
        ListTag rewardTags = new ListTag();
        for (Reward r : rewards.values()) {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("Id", r.id); tag.putUUID("Owner", r.owner);
            tag.putString("Advancement", r.advancement); tag.putString("Tier", r.tier.name());
            tag.putString("State", r.state.name()); tag.putString("Source", r.source); tag.putLong("Time", r.time);
            ListTag items = new ListTag();
            for (ItemStack stack : r.loot) items.add(stack.save(new CompoundTag()));
            tag.put("Loot", items); rewardTags.add(tag);
        }
        root.put("Rewards", rewardTags);
        ListTag nameTags = new ListTag();
        names.forEach((owner, name) -> { CompoundTag t = new CompoundTag(); t.putUUID("Owner", owner); t.putString("Name", name); nameTags.add(t); });
        root.put("Names", nameTags);
        ListTag firstTags = new ListTag();
        firstClaims.forEach((adv, owner) -> { CompoundTag t = new CompoundTag(); t.putString("Advancement", adv); t.putUUID("Owner", owner); firstTags.add(t); });
        root.put("First", firstTags);
        ListTag difficultTags = new ListTag();
        difficult.forEach((owner, n) -> { CompoundTag t = new CompoundTag(); t.putUUID("Owner", owner); t.putInt("Count", n); difficultTags.add(t); });
        root.put("Difficult", difficultTags);
        ListTag collectedTags = new ListTag();
        collected.forEach((owner, tiers) -> {
            CompoundTag t = new CompoundTag(); t.putUUID("Owner", owner);
            ListTag list = new ListTag(); tiers.stream().sorted().forEach(x -> list.add(StringTag.valueOf(x)));
            t.put("Tiers", list); collectedTags.add(t);
        });
        root.put("Collected", collectedTags);
        ListTag doneTags = new ListTag();
        collectionDone.forEach(owner -> { CompoundTag t = new CompoundTag(); t.putUUID("Owner", owner); doneTags.add(t); });
        root.put("CollectionDone", doneTags);
        return root;
    }
}

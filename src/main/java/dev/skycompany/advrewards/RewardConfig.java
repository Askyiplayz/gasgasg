package dev.skycompany.advrewards;

import java.util.EnumMap;
import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;

public final class RewardConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue ENABLED, DUPLICATE_PROTECTION, EXCLUDE_RECIPES,
        EFFECTS, SOUNDS, HIDDEN_ENABLED, JACKPOT_ANNOUNCE, MIMIC_ENABLED, UPGRADES_ENABLED,
        ANNOUNCE_LEGENDARY, SERVER_FIRST, TEAM_ENABLED, COLLECTION_ENABLED;
    public static final ForgeConfigSpec.DoubleValue CATEGORY_CHANCE, MIMIC_CHANCE;
    public static final ForgeConfigSpec.IntValue UPGRADE_COST, MILESTONE_EVERY, SERVER_FIRST_BOOST, TEAM_TIER_DROP, TEAM_RADIUS;
    public static final ForgeConfigSpec.ConfigValue<String> HIDDEN_TABLE, JACKPOT_TABLE, MILESTONE_TIER, MIMIC_ENTITY,
        COLLECTION_TIER, SERVER_FIRST_MIN_TIER;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> EXCLUSIONS, OVERRIDES, CATEGORY_TABLES, TEAM_ADVANCEMENTS;
    public static final EnumMap<Tier, TierOptions> TIERS = new EnumMap<>(Tier.class);
    public record TierOptions(ForgeConfigSpec.BooleanValue enabled, ForgeConfigSpec.IntValue min,
                              ForgeConfigSpec.IntValue max, ForgeConfigSpec.ConfigValue<String> table,
                              ForgeConfigSpec.ConfigValue<String> guaranteedTable,
                              ForgeConfigSpec.DoubleValue jackpotChance, ForgeConfigSpec.DoubleValue bonusChance,
                              ForgeConfigSpec.ConfigValue<String> openSound) {}
    private static final double[] JACKPOT = {0.002, 0.005, 0.01, 0.02, 0.05};
    private static final double[] BONUS = {0.05, 0.08, 0.10, 0.12, 0.15};
    private static final String[] SOUND = {"minecraft:block.chest.open", "minecraft:entity.player.levelup",
        "minecraft:block.amethyst_block.chime", "minecraft:block.end_portal.spawn", "minecraft:ui.toast.challenge_complete"};
    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        ENABLED = b.comment("Controls new awards only; existing chests and recovery remain usable.").define("enabled", true);
        DUPLICATE_PROTECTION = b.comment("Suppress repeat completion events for a player's advancement. False permits revoke/regrant farming; chest UUID anti-duplication is ALWAYS enabled.").define("duplicateProtection", true);
        EXCLUDE_RECIPES = b.comment("Ignore advancements whose path starts recipes/.").define("excludeRecipes", true);
        EXCLUSIONS = b.comment("Exact advancement IDs or namespace:path_prefix* patterns.").defineListAllowEmpty("excludedAdvancements", List.of(), v -> v instanceof String);
        OVERRIDES = b.comment("Exact advancement ID=tier. Example: minecraft:end/kill_dragon=legendary. Last matching entry wins.").defineListAllowEmpty("difficultyOverrides", List.of("minecraft:end/kill_dragon=legendary", "minecraft:nether/all_effects=legendary", "minecraft:adventure/kill_all_mobs=epic"), v -> v instanceof String);

        b.push("effects");
        EFFECTS = b.comment("Particles when chests are delivered, held and opened.").define("particles", true);
        SOUNDS = b.comment("Sounds when chests are delivered and opened. Per-tier open sounds are set under tiers.<tier>.openSound.").define("sounds", true);
        b.pop();

        b.push("loot");
        CATEGORY_CHANCE = b.comment("Chance (0-1) that a chest adds one roll from its advancement-category table.").defineInRange("categoryRollChance", 0.75, 0.0, 1.0);
        CATEGORY_TABLES = b.comment("advancement_id_prefix=loot_table. The longest matching prefix wins. Exploration: maps/compasses, Combat: weapons/armor, Mining: ores, Farming: food/seeds, Nether, End.")
            .defineListAllowEmpty("categoryTables", List.of(
                "minecraft:story/=advrewards:rewards/category/mining",
                "minecraft:husbandry/=advrewards:rewards/category/farming",
                "minecraft:nether/=advrewards:rewards/category/nether",
                "minecraft:end/=advrewards:rewards/category/end",
                "minecraft:adventure/=advrewards:rewards/category/exploration",
                "minecraft:adventure/kill_=advrewards:rewards/category/combat",
                "minecraft:adventure/shoot_arrow=advrewards:rewards/category/combat",
                "minecraft:adventure/sniper_duel=advrewards:rewards/category/combat",
                "minecraft:adventure/ol_betsy=advrewards:rewards/category/combat",
                "minecraft:adventure/trade=advrewards:rewards/category/exploration"), v -> v instanceof String);
        HIDDEN_ENABLED = b.comment("Hidden (secret) advancements add an exclusive roll.").define("hiddenAdvancementRewards", true);
        HIDDEN_TABLE = b.define("hiddenTable", "advrewards:rewards/hidden");
        JACKPOT_TABLE = b.comment("Table used when a chest hits the jackpot. Per-tier chance is tiers.<tier>.jackpotChance.").define("jackpotTable", "advrewards:rewards/jackpot");
        JACKPOT_ANNOUNCE = b.comment("Broadcast jackpots to the whole server.").define("jackpotAnnounce", true);
        b.pop();

        b.push("bonus");
        MILESTONE_EVERY = b.comment("Every N Epic/Legendary advancements a player completes grants a bonus chest. 0 disables.").defineInRange("milestoneEvery", 5, 0, 1000);
        MILESTONE_TIER = b.define("milestoneTier", "epic");
        b.pop();

        b.push("upgrades");
        UPGRADES_ENABLED = b.comment("/advrewards upgrade <tier> combines unopened chests into one chest of the next tier.").define("enabled", true);
        UPGRADE_COST = b.defineInRange("cost", 3, 2, 64);
        b.pop();

        b.push("mimic");
        MIMIC_ENABLED = b.define("enabled", true);
        MIMIC_CHANCE = b.comment("Chance (0-1) per opened chest. The rewards are still granted; killing the Mimic drops extra loot.").defineInRange("chance", 0.05, 0.0, 1.0);
        MIMIC_ENTITY = b.comment("Mob type used for the Mimic. Must be a Mob.").define("entity", "minecraft:zombie");
        b.pop();

        b.push("multiplayer");
        ANNOUNCE_LEGENDARY = b.comment("Broadcast to chat when a player obtains a Legendary chest.").define("announceLegendary", true);
        b.push("serverFirst");
        SERVER_FIRST = b.comment("Extra chest for the first player on the server to complete an advancement. Only active once at least two different players have joined.").define("enabled", true);
        SERVER_FIRST_BOOST = b.comment("Tiers above the advancement's own tier for the extra chest.").defineInRange("tierBoost", 1, 0, 4);
        SERVER_FIRST_MIN_TIER = b.comment("Advancements below this tier do not give a Server First chest.").define("minTier", "rare");
        b.pop();
        b.push("team");
        TEAM_ENABLED = b.comment("Teammates (vanilla scoreboard team) get a chest for cooperative advancements.").define("enabled", true);
        TEAM_ADVANCEMENTS = b.comment("Exact IDs or namespace:path_prefix* patterns eligible for team rewards.")
            .defineListAllowEmpty("advancements", List.of("minecraft:nether/summon_wither", "minecraft:nether/create_beacon*", "minecraft:nether/create_full_beacon",
                "minecraft:end/kill_dragon", "minecraft:end/respawn_dragon", "minecraft:adventure/kill_all_mobs", "minecraft:adventure/voluntary_exile"), v -> v instanceof String);
        TEAM_TIER_DROP = b.comment("Teammate chest is this many tiers lower than the earner's.").defineInRange("tierDrop", 1, 0, 4);
        TEAM_RADIUS = b.comment("Teammates must be within this many blocks (same dimension). 0 = any distance.").defineInRange("radius", 128, 0, 30000000);
        b.pop();
        b.push("collection");
        COLLECTION_ENABLED = b.comment("Open at least one chest of every enabled tier to earn a completion chest (once per player).").define("enabled", true);
        COLLECTION_TIER = b.define("rewardTier", "legendary");
        b.pop();
        b.pop();

        b.push("tiers");
        for (Tier t : Tier.values()) {
            b.push(t.id());
            var enabled = b.define("enabled", true);
            var min = b.comment("Independent loot-table draws per chest. Each built-in table draws one stack; a data pack table can draw more.").defineInRange("minRolls", 2, 1, 9);
            var max = b.defineInRange("maxRolls", t.ordinal() >= 3 ? 4 : 3, 1, 9);
            var table = b.define("lootTable", "advrewards:rewards/" + t.id());
            var guaranteed = b.comment("Always rolled once. Empty string disables.").define("guaranteedTable", "advrewards:rewards/guaranteed/" + t.id());
            var jackpot = b.comment("Chance (0-1) of an extra jackpot roll.").defineInRange("jackpotChance", JACKPOT[t.ordinal()], 0.0, 1.0);
            var bonus = b.comment("Chance (0-1) of one extra roll from the next tier's table.").defineInRange("bonusChance", BONUS[t.ordinal()], 0.0, 1.0);
            var sound = b.comment("Sound event ID played when this chest opens.").define("openSound", SOUND[t.ordinal()]);
            TIERS.put(t, new TierOptions(enabled, min, max, table, guaranteed, jackpot, bonus, sound));
            b.pop();
        }
        b.pop();
        SPEC = b.build();
    }
    private RewardConfig() {}
}

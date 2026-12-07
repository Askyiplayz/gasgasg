package dev.skycompany.advrewards;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.FrameType;
import net.minecraft.resources.ResourceLocation;

/** Structural heuristic, not an assertion that arbitrary mod predicates can be understood. */
public final class DifficultyClassifier {
    private static final Map<ResourceLocation, Tier> CACHE = new ConcurrentHashMap<>();
    private DifficultyClassifier() {}
    public static void clear() { CACHE.clear(); }
    public static boolean excluded(ResourceLocation id) {
        if (RewardConfig.EXCLUDE_RECIPES.get() && id.getPath().startsWith("recipes/")) return true;
        return matches(RewardConfig.EXCLUSIONS.get(), id);
    }
    /** Exact ID or namespace:path_prefix* pattern match. */
    public static boolean matches(java.util.List<? extends String> patterns, ResourceLocation id) {
        String name = id.toString();
        return patterns.stream().anyMatch(p -> p.endsWith("*")
            ? name.startsWith(p.substring(0, p.length() - 1)) : name.equals(p));
    }
    public static Tier classify(Advancement advancement) {
        Tier override = null;
        for (String entry : RewardConfig.OVERRIDES.get()) {
            String[] parts = entry.split("=", 2);
            if (parts.length == 2 && parts[0].trim().equals(advancement.getId().toString())) {
                try { override = Tier.valueOf(parts[1].trim().toUpperCase(java.util.Locale.ROOT)); }
                catch (IllegalArgumentException ignored) { }
            }
        }
        if (override != null) return override;
        return CACHE.computeIfAbsent(advancement.getId(), id -> calculate(advancement));
    }
    private static Tier calculate(Advancement a) {
        int depth = 0;
        for (Advancement parent = a.getParent(); parent != null && depth < 8; parent = parent.getParent()) depth++;
        int frame = a.getDisplay() == null ? 0 : a.getDisplay().getFrame() == FrameType.CHALLENGE ? 7
            : a.getDisplay().getFrame() == FrameType.GOAL ? 3 : 0;
        int largest = 0, significantCriteria = 0;
        for (Criterion c : a.getCriteria().values()) {
            int effort = inspect(c.serializeToJson(), "");
            largest = Math.max(largest, effort);
            if (effort >= 4) significantCriteria++;
        }
        int score = DifficultyScore.score(a.getRequirements().length, depth, frame,
            largest + Math.min(4, Math.max(0, significantCriteria - 1)));
        return Tier.values()[DifficultyScore.tierIndex(score)];
    }
    private static int inspect(JsonElement value, String key) {
        int effort = 0;
        if (value.isJsonObject()) {
            JsonObject obj = value.getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : obj.entrySet()) effort = Math.max(effort, inspect(e.getValue(), e.getKey()));
            // Explicit predicate cardinality has meaning independently of its advancement's name.
            if (key.equals("effects") || key.equals("items")) effort += Math.min(6, obj.size());
        } else if (value.isJsonArray()) {
            for (JsonElement e : value.getAsJsonArray()) effort = Math.max(effort, inspect(e, key));
            if (key.equals("items") || key.equals("effects")) effort += Math.min(6, value.getAsJsonArray().size());
        } else if (value.isJsonPrimitive()) {
            if (value.getAsJsonPrimitive().isNumber() && (key.equals("min") || key.equals("count"))) {
                effort = Math.min(6, Math.max(0, value.getAsInt() / 8));
            } else if (value.getAsJsonPrimitive().isString()) {
                String s = value.getAsString();
                // These are serialized trigger/entity/item/dimension predicates, NOT advancement IDs.
                if (s.equals("minecraft:ender_dragon") || s.equals("minecraft:wither") || s.equals("minecraft:warden")) effort = 22;
                else if (s.contains("netherite") || s.equals("minecraft:elytra") || s.equals("minecraft:nether_star")) effort = 14;
                else if (s.equals("minecraft:the_end") || s.equals("minecraft:ancient_city") || s.equals("minecraft:elder_guardian")) effort = 9;
                else if (s.equals("minecraft:the_nether") || s.contains("diamond") || s.equals("minecraft:enchanted_item")) effort = 5;
                else if (s.equals("minecraft:player_killed_entity") || s.equals("minecraft:enter_block") || s.equals("minecraft:bred_animals")) effort = 2;
            }
        }
        return effort;
    }
}

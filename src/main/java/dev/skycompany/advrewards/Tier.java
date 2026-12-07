package dev.skycompany.advrewards;

import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

public enum Tier {
    COMMON(ChatFormatting.WHITE), UNCOMMON(ChatFormatting.GREEN), RARE(ChatFormatting.AQUA),
    EPIC(ChatFormatting.LIGHT_PURPLE), LEGENDARY(ChatFormatting.GOLD);

    public final ChatFormatting color;
    Tier(ChatFormatting color) { this.color = color; }
    public String id() { return name().toLowerCase(Locale.ROOT); }
    public Component title() { return Component.translatable("tier.advrewards." + id()).withStyle(color); }
    public Component description() { return Component.translatable("tier.advrewards." + id() + ".desc").withStyle(ChatFormatting.GRAY); }
    /** Moves up or down the ladder, clamped to COMMON..LEGENDARY. */
    public Tier shift(int delta) {
        Tier[] all = values();
        return all[Math.max(0, Math.min(all.length - 1, ordinal() + delta))];
    }
    public static Tier parse(String value) {
        try { return valueOf(value.trim().toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ex) { return COMMON; }
    }
}

package dev.skycompany.advrewards;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector3f;

/** Server-side particles and sounds. Vanilla particle/sound types only, so no client code or packets are needed. */
public final class RewardEffects {
    private RewardEffects() {}

    /** Ribbon colours, matching the item textures. */
    private static Vector3f ribbon(Tier t) {
        return switch (t) {
            case COMMON -> new Vector3f(0.80f, 0.08f, 0.08f);
            case UNCOMMON -> new Vector3f(0.10f, 0.75f, 0.15f);
            case RARE -> new Vector3f(0.10f, 0.55f, 0.95f);
            case EPIC -> new Vector3f(0.60f, 0.15f, 0.90f);
            case LEGENDARY -> new Vector3f(1.00f, 0.80f, 0.15f);
        };
    }
    private static ParticleOptions accent(Tier t) {
        return switch (t) {
            case COMMON -> ParticleTypes.HAPPY_VILLAGER;
            case UNCOMMON -> ParticleTypes.HAPPY_VILLAGER;
            case RARE -> ParticleTypes.ENCHANT;
            case EPIC -> ParticleTypes.WITCH;
            case LEGENDARY -> ParticleTypes.TOTEM_OF_UNDYING;
        };
    }
    private static SoundEvent openSound(Tier t) {
        ResourceLocation id = ResourceLocation.tryParse(RewardConfig.TIERS.get(t).openSound().get());
        if (id != null && ForgeRegistries.SOUND_EVENTS.containsKey(id)) return ForgeRegistries.SOUND_EVENTS.getValue(id);
        return defaultSound(t);
    }
    private static SoundEvent defaultSound(Tier t) {
        return switch (t) {
            case COMMON -> SoundEvents.CHEST_OPEN;
            case UNCOMMON -> SoundEvents.PLAYER_LEVELUP;
            case RARE -> SoundEvents.AMETHYST_BLOCK_CHIME;
            case EPIC -> SoundEvents.END_PORTAL_SPAWN;
            case LEGENDARY -> SoundEvents.UI_TOAST_CHALLENGE_COMPLETE;
        };
    }

    /** Burst plus a rising ribbon-coloured spiral around the player when a chest opens. */
    public static void opened(ServerPlayer player, Tier tier) {
        if (!(player.level() instanceof ServerLevel level)) return;
        if (RewardConfig.SOUNDS.get()) {
            level.playSound(null, player.blockPosition(), openSound(tier), SoundSource.PLAYERS, 0.9f, 1.0f);
            if (tier.ordinal() >= 2) level.playSound(null, player.blockPosition(), SoundEvents.CHEST_OPEN, SoundSource.PLAYERS, 0.6f, 1.2f);
        }
        if (!RewardConfig.EFFECTS.get()) return;
        Vec3 c = player.position().add(0, 1.0, 0);
        DustParticleOptions dust = new DustParticleOptions(ribbon(tier), 1.2f);
        int strands = 2 + tier.ordinal();
        int steps = 14 + tier.ordinal() * 4;
        for (int s = 0; s < strands; s++) {
            for (int i = 0; i < steps; i++) {
                double a = (Math.PI * 2 / strands) * s + i * 0.45;
                double r = 0.9 - i * 0.02;
                level.sendParticles(dust, c.x + Math.cos(a) * r, c.y - 0.6 + i * (1.8 / steps), c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
            }
        }
        level.sendParticles(accent(tier), c.x, c.y + 0.3, c.z, 12 + tier.ordinal() * 14, 0.6, 0.6, 0.6, 0.05);
        if (tier.ordinal() >= 3) level.sendParticles(ParticleTypes.FIREWORK, c.x, c.y + 0.5, c.z, 20 + tier.ordinal() * 10, 0.4, 0.5, 0.4, 0.12);
        if (tier == Tier.LEGENDARY) level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 0.5, c.z, 40, 0.3, 0.9, 0.3, 0.15);
    }

    /** Small sparkle and a pickup chime when a chest is delivered. */
    public static void delivered(ServerPlayer player, Tier tier) {
        if (!(player.level() instanceof ServerLevel level)) return;
        if (RewardConfig.SOUNDS.get())
            level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.6f, 0.8f + tier.ordinal() * 0.15f);
        if (!RewardConfig.EFFECTS.get()) return;
        level.sendParticles(new DustParticleOptions(ribbon(tier), 1.0f), player.getX(), player.getY() + 1.0, player.getZ(), 10, 0.4, 0.5, 0.4, 0.0);
        level.sendParticles(ParticleTypes.GLOW, player.getX(), player.getY() + 1.2, player.getZ(), 4 + tier.ordinal() * 2, 0.4, 0.5, 0.4, 0.02);
    }

    /** Golden fireworks and a totem pop when a chest hits the jackpot. */
    public static void jackpot(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return;
        if (RewardConfig.SOUNDS.get()) level.playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.8f, 1.1f);
        if (!RewardConfig.EFFECTS.get()) return;
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY() + 1.0, player.getZ(), 80, 0.6, 0.9, 0.6, 0.35);
        level.sendParticles(ParticleTypes.FIREWORK, player.getX(), player.getY() + 1.5, player.getZ(), 60, 0.5, 0.8, 0.5, 0.2);
        level.sendParticles(new DustParticleOptions(new Vector3f(1.0f, 0.85f, 0.2f), 1.6f), player.getX(), player.getY() + 1.0, player.getZ(), 40, 0.8, 1.0, 0.8, 0.0);
    }

    /** Faint aura while a chest is held, so rarer chests visibly shimmer. Called about twice a second per player. */
    public static void aura(ServerPlayer player, Tier tier) {
        if (!RewardConfig.EFFECTS.get() || !(player.level() instanceof ServerLevel level)) return;
        double a = player.tickCount * 0.35;
        double x = player.getX() + Math.cos(a) * 0.5, z = player.getZ() + Math.sin(a) * 0.5;
        level.sendParticles(new DustParticleOptions(ribbon(tier), 0.8f), x, player.getY() + 1.0, z, 1, 0.05, 0.1, 0.05, 0);
        if (tier.ordinal() >= 3) level.sendParticles(ParticleTypes.END_ROD, x, player.getY() + 1.4, z, 1, 0.05, 0.05, 0.05, 0.01);
    }
}

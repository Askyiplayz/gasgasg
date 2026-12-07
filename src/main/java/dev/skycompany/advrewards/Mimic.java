package dev.skycompany.advrewards;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/** Optional encounter: a chest may turn out to be a Mimic. The rewards are never withheld; killing it drops extra loot. */
public final class Mimic {
    private static final String TAG = "advrewards_mimic";
    private Mimic() {}

    public static void maybeSpawn(ServerPlayer player, Tier tier) {
        if (!RewardConfig.MIMIC_ENABLED.get() || player.getRandom().nextDouble() >= RewardConfig.MIMIC_CHANCE.get()) return;
        if (!(player.level() instanceof ServerLevel level) || level.getDifficulty() == Difficulty.PEACEFUL) return;
        ResourceLocation id = ResourceLocation.tryParse(RewardConfig.MIMIC_ENTITY.get());
        EntityType<?> type = id != null && ForgeRegistries.ENTITY_TYPES.containsKey(id)
            ? ForgeRegistries.ENTITY_TYPES.getValue(id) : EntityType.ZOMBIE;
        Entity entity = type.create(level);
        if (!(entity instanceof Mob mob)) { if (entity != null) entity.discard(); return; }
        Vec3 look = player.getLookAngle();
        float yaw = player.getYRot() + 180f;
        mob.moveTo(player.getX() + look.x * 2, player.getY(), player.getZ() + look.z * 2, yaw, 0f);
        if (!level.noCollision(mob)) mob.moveTo(player.getX(), player.getY(), player.getZ(), yaw, 0f);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.EVENT, null, null);
        int n = tier.ordinal() + 1;
        AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) health.setBaseValue(health.getBaseValue() + 8.0 * n);
        AttributeInstance attack = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attack != null) attack.setBaseValue(attack.getBaseValue() + n);
        mob.setHealth(mob.getMaxHealth());
        mob.setCustomName(Component.translatable("entity.advrewards.mimic", tier.title()).withStyle(tier.color));
        mob.setCustomNameVisible(true);
        mob.setPersistenceRequired();
        mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET)); // also stops sunlight burning
        mob.setDropChance(EquipmentSlot.HEAD, 0f);
        mob.getPersistentData().putString(TAG, tier.id());
        mob.setTarget(player);
        level.addFreshEntity(mob);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, mob.getX(), mob.getY() + 1.0, mob.getZ(), 20, 0.4, 0.6, 0.4, 0.02);
        if (RewardConfig.SOUNDS.get()) level.playSound(null, mob.blockPosition(), SoundEvents.CHEST_CLOSE, SoundSource.HOSTILE, 1.0f, 0.5f);
        player.sendSystemMessage(Component.translatable("message.advrewards.mimic"));
    }

    public static void died(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel level)) return;
        CompoundTag data = entity.getPersistentData();
        if (!data.contains(TAG, Tag.TAG_STRING)) return;
        Tier tier = Tier.parse(data.getString(TAG));
        data.remove(TAG); // cannot pay out twice
        for (ItemStack stack : RewardService.mimicLoot(level, entity, tier))
            level.addFreshEntity(new ItemEntity(level, entity.getX(), entity.getY() + 0.5, entity.getZ(), stack));
        ExperienceOrb.award(level, entity.position(), 15 * (tier.ordinal() + 1));
    }
}

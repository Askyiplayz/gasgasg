package dev.skycompany.advrewards;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** An Item, never a BlockItem. Client NBT is decorative; only RewardId is used to look up authority. */
public final class RewardChestItem extends Item {
    public RewardChestItem() { super(new Item.Properties().stacksTo(1).fireResistant()); }
    public static ItemStack create(RewardLedger.Reward reward) {
        ItemStack stack = new ItemStack(AdvancementRewards.CHEST.get());
        CompoundTag tag = stack.getOrCreateTag();
        tag.putUUID("RewardId", reward.id);
        tag.putUUID("Owner", reward.owner);
        tag.putString("Tier", reward.tier.id());
        tag.putString("Advancement", reward.advancement);
        return stack;
    }
    /** Display-only tier read from client-visible NBT (also drives the per-tier model). */
    public static Tier tierOf(ItemStack stack) {
        return Tier.parse(stack.hasTag() ? stack.getTag().getString("Tier") : "common");
    }
    private static Tier displayedTier(ItemStack stack) { return tierOf(stack); }
    @Override public boolean isFoil(ItemStack stack) { return tierOf(stack).ordinal() >= Tier.EPIC.ordinal(); }
    @Override public void inventoryTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity entity, int slot, boolean selected) {
        if (!level.isClientSide && selected && entity instanceof ServerPlayer player && player.tickCount % 10 == 0)
            RewardEffects.aura(player, tierOf(stack));
    }
    @Override public Component getName(ItemStack stack) {
        Tier tier = displayedTier(stack);
        return Component.translatable("item.advrewards.reward_chest.tier", tier.title()).withStyle(tier.color);
    }
    @Override public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        Tier tier = tierOf(stack);
        tooltip.add(Component.translatable("tooltip.advrewards.rarity", tier.title()));
        tooltip.add(tier.description());
        if (stack.hasTag()) tooltip.add(Component.translatable("tooltip.advrewards.source", stack.getTag().getString("Advancement")));
        tooltip.add(Component.translatable("tooltip.advrewards.open"));
        tooltip.add(Component.translatable("tooltip.advrewards.bound"));
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) return InteractionResultHolder.success(stack);
        if (player instanceof ServerPlayer serverPlayer && RewardService.openItem(serverPlayer, stack)) {
            // Return EMPTY, not the shrunk original: creative useItem restores the count of
            // nonempty returned stacks. This also clears the held slot on the server.
            return InteractionResultHolder.consume(ItemStack.EMPTY);
        }
        return InteractionResultHolder.fail(stack);
    }
}

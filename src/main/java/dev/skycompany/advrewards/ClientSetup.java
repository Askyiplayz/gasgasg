package dev.skycompany.advrewards;

import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Client-only: picks the per-tier ribbon texture from the stack's Tier NBT. Display only; the server stays authoritative. */
@Mod.EventBusSubscriber(modid = AdvancementRewards.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}
    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(AdvancementRewards.CHEST.get(),
            new ResourceLocation(AdvancementRewards.MOD_ID, "tier"),
            (stack, level, entity, seed) -> RewardChestItem.tierOf(stack).ordinal()));
    }
}

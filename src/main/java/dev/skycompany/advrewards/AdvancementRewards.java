package dev.skycompany.advrewards;

import com.mojang.logging.LogUtils;
import net.minecraft.commands.Commands;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;

@Mod(AdvancementRewards.MOD_ID)
public final class AdvancementRewards {
    public static final String MOD_ID = "advrewards";
    public static final Logger LOGGER = LogUtils.getLogger();
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);
    public static final RegistryObject<Item> CHEST = ITEMS.register("reward_chest", RewardChestItem::new);
    public AdvancementRewards() {
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus);
        bus.addListener(this::configReload);
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, RewardConfig.SPEC);
        MinecraftForge.EVENT_BUS.register(this);
    }
    private void configReload(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == RewardConfig.SPEC) DifficultyClassifier.clear();
    }
    @SubscribeEvent public void advancement(AdvancementEvent.AdvancementEarnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) RewardService.award(player, event.getAdvancement());
    }
    @SubscribeEvent public void mimicDeath(LivingDeathEvent event) { Mimic.died(event.getEntity()); }
    @SubscribeEvent public void commands(RegisterCommandsEvent event) {
        RewardCommands.register(event.getDispatcher());
    }
    @SubscribeEvent public void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            RewardLedger ledger = RewardLedger.get(player.server);
            if (ledger.owned(player.getUUID()).stream().anyMatch(r -> r.state == RewardLedger.State.WAITING || r.state == RewardLedger.State.OPENED))
                player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("message.advrewards.pending"));
        }
    }
    @SubscribeEvent public void dataReload(OnDatapackSyncEvent event) { DifficultyClassifier.clear(); }
    @SubscribeEvent public void stopped(ServerStoppedEvent event) { DifficultyClassifier.clear(); }
}

package dev.skycompany.advrewards;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** A locked 54-slot page backed by the server ledger, with unlimited persisted overflow pages. */
public final class RewardContainer extends SimpleContainer {
    private final RewardLedger ledger;
    private final RewardLedger.Reward reward;
    private final MinecraftServer server;
    private final List<ItemStack> overflow = new ArrayList<>();
    private boolean ready;
    public RewardContainer(RewardLedger ledger, RewardLedger.Reward reward, MinecraftServer server) {
        super(54);
        this.ledger = ledger; this.reward = reward; this.server = server;
        int slot = 0;
        for (ItemStack stack : reward.loot) {
            if (stack.isEmpty()) continue;
            if (slot < getContainerSize()) setItem(slot++, stack.copy());
            else overflow.add(stack.copy());
        }
        ready = true;
        setChanged();
    }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return false; }
    public void returnCarried(ItemStack stack) {
        // Usually there is an empty source slot; overflow also handles externally modified cursor stacks.
        for (int i = 0; i < getContainerSize(); i++) {
            if (getItem(i).isEmpty()) { setItem(i, stack.copy()); return; }
        }
        overflow.add(stack.copy());
        setChanged();
    }
    @Override public boolean stillValid(Player player) { return reward.owner.equals(player.getUUID()); }
    @Override public void setChanged() {
        super.setChanged();
        if (!ready) return;
        List<ItemStack> snapshot = new ArrayList<>();
        for (int i = 0; i < getContainerSize(); i++) snapshot.add(getItem(i).copy());
        overflow.forEach(stack -> snapshot.add(stack.copy()));
        reward.loot = snapshot;
        ledger.setDirty();
    }
    @Override public void stopOpen(Player player) {
        setChanged();
        if (reward.loot.stream().allMatch(ItemStack::isEmpty)) {
            reward.state = RewardLedger.State.CLAIMED;
            reward.loot.clear();
        }
        ledger.unlock(reward.id);
        ledger.checkpoint(server);
        super.stopOpen(player);
    }
}

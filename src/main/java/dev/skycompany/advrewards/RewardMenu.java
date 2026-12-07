package dev.skycompany.advrewards;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

/** Vanilla-compatible menu protocol, with safer cursor handling when closing a full inventory. */
public final class RewardMenu extends ChestMenu {
    private final RewardContainer rewards;
    public RewardMenu(int id, Inventory inventory, RewardContainer rewards) {
        super(MenuType.GENERIC_9x6, id, inventory, rewards, 6);
        this.rewards = rewards;
    }
    @Override public void removed(Player player) {
        // Vanilla would drop the cursor stack if inventory insertion fails. Put it back in escrow instead.
        ItemStack carried = getCarried();
        if (!carried.isEmpty()) {
            setCarried(ItemStack.EMPTY);
            rewards.returnCarried(carried);
        }
        super.removed(player);
    }
}

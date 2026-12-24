/*
 * Copyright (c) 2026 Thaumic Energistics UD contributors
 * Licensed under the MIT License; see LICENSE.
 */

package thaumicenergistics.container;

import javax.annotation.Nullable;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.items.IItemHandler;

import appeng.api.networking.energy.IEnergySource;
import appeng.api.networking.security.IActionSource;
import appeng.api.storage.MEStorage;
import appeng.container.ContainerNull;
import appeng.container.guisync.GuiSync;
import appeng.container.implementations.ContainerMEMonitorable;
import appeng.container.slot.SlotCraftingMatrix;
import appeng.container.slot.SlotRestrictedInput;
import appeng.core.sync.GuiBridge;
import appeng.helpers.ICraftingGridContainer;
import appeng.helpers.IContainerCraftingPacket;
import appeng.tile.inventory.AppEngInternalInventory;
import appeng.util.Platform;
import appeng.util.inv.IAEAppEngInventory;
import appeng.util.inv.InvOperation;
import appeng.util.inv.WrapperInvItemHandler;

import thaumicenergistics.ThEGuis;
import thaumicenergistics.ThEItems;
import thaumicenergistics.crafting.ArcaneCosts;
import thaumicenergistics.crafting.ArcaneCrafting;
import thaumicenergistics.part.PartArcaneTerminal;

/** The arcane terminal on a cable; the vis comes from the aura where it stands. */
public class ContainerArcaneTerminal extends ContainerMEMonitorable implements IAEAppEngInventory,
        IContainerCraftingPacket, ICraftingGridContainer, IArcaneTerminal, ArcaneCrafting.Host {

    /** Right of where AE2 moves a terminal's own slots, so they stay where the screen puts them. */
    private static final int OFF_WINDOW = 200;

    private final PartArcaneTerminal part;
    private final ArcaneCrafting crafting = new ArcaneCrafting(this);
    private final AppEngInternalInventory output = new AppEngInternalInventory(this, 1);
    private final SlotCraftingMatrix[] gridSlots = new SlotCraftingMatrix[9];
    private final SlotArcaneResult outputSlot;
    private final SlotRestrictedInput cardSlot;

    @GuiSync(20)
    public String costs = "";
    private ArcaneCosts decoded = ArcaneCosts.NONE;
    private String decodedFrom = "";

    public ContainerArcaneTerminal(final InventoryPlayer ip, final PartArcaneTerminal part) {
        super(ip, part, false);
        this.part = part;

        final IItemHandler crafting = part.getInventoryByName("crafting");
        for (int slot = 0; slot < this.gridSlots.length; slot++) {
            this.addSlotToContainer(this.gridSlots[slot] = new SlotCraftingMatrix(this, crafting, slot, 0, 0));
        }
        this.addSlotToContainer(this.outputSlot = new SlotArcaneResult(ip.player, this.getActionSource(),
                this.getPowerSource(), part, crafting, this.output, this, this.crafting));
        this.addSlotToContainer(this.cardSlot = new SlotRestrictedInput(
                SlotRestrictedInput.PlacableItemType.UPGRADES, part.getInventoryByName("upgrades"), 0, OFF_WINDOW, 0,
                ip));

        this.bindPlayerInventory(ip, 0, 0);

        this.onCraftMatrixChanged(new WrapperInvItemHandler(crafting));
    }

    @Override
    public GuiBridge getOriginGui() {
        return ThEGuis.arcaneTerminal();
    }

    @Override
    public SlotCraftingMatrix[] getGridSlots() {
        return this.gridSlots;
    }

    @Override
    public SlotArcaneResult getOutputSlot() {
        return this.outputSlot;
    }

    @Override
    public SlotRestrictedInput getCardSlot() {
        return this.cardSlot;
    }

    @Override
    public ArcaneCosts getCosts() {
        if (!this.decodedFrom.equals(this.costs)) {
            this.decodedFrom = this.costs;
            this.decoded = ArcaneCosts.decode(this.costs);
        }
        return this.decoded;
    }

    @Override
    public void detectAndSendChanges() {
        if (Platform.isServer() && this.crafting.recheck()) {
            this.onCraftMatrixChanged(null);
        }
        super.detectAndSendChanges();
    }

    @Override
    public void onCraftMatrixChanged(final IInventory inventory) {
        final InventoryCrafting grid = new InventoryCrafting(new ContainerNull(), 3, 3);
        for (int slot = 0; slot < this.gridSlots.length; slot++) {
            grid.setInventorySlotContents(slot, this.gridSlots[slot].getStack());
        }
        final IRecipe recipe = this.findRecipe(grid, this.getPlayerInv().player.world);
        this.outputSlot.putStack(recipe == null ? ItemStack.EMPTY : recipe.getCraftingResult(grid));
    }

    @Override
    public int getGridWidth() {
        return 3;
    }

    @Override
    public int getGridHeight() {
        return 3;
    }

    @Nullable
    @Override
    public IRecipe findRecipe(final InventoryCrafting grid, final World world) {
        final IRecipe recipe = this.crafting.findRecipe(grid, world, this.getCosts());
        if (Platform.isServer()) {
            this.costs = this.crafting.getCosts().encode();
        }
        return recipe;
    }

    @Override
    public EntityPlayer getPlayer() {
        return this.getPlayerInv().player;
    }

    @Override
    public World getWorld() {
        return this.part.getTile().getWorld();
    }

    @Override
    public BlockPos getPos() {
        return this.part.getTile().getPos();
    }

    @Override
    public boolean isCharging() {
        return this.part.isInstalled(ThEItems.ARCANE_CHARGING);
    }

    @Nullable
    @Override
    public MEStorage getNetwork() {
        return this.getCellInventory();
    }

    @Override
    public IActionSource getSource() {
        return this.getActionSource();
    }

    @Override
    public IEnergySource getEnergy() {
        return this.getPowerSource();
    }

    @Override
    public void saveChanges() {
    }

    @Override
    public void onChangeInventory(final IItemHandler inv, final int slot, final InvOperation mc,
            final ItemStack removedStack, final ItemStack newStack) {
    }

    @Override
    public IItemHandler getInventoryByName(final String name) {
        if (name.equals("player")) {
            return this.getPlayerIngredientInventory();
        }
        return this.part.getInventoryByName(name);
    }

    @Override
    public boolean useRealItems() {
        return true;
    }
}

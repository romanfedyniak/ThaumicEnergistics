/*
 * Copyright (c) 2026 Thaumic Energistics UD contributors
 * Licensed under the MIT License; see LICENSE.
 */

package thaumicenergistics.container;

import javax.annotation.Nullable;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.NonNullList;
import net.minecraft.world.World;
import net.minecraftforge.items.IItemHandler;

import appeng.api.networking.energy.IEnergySource;
import appeng.api.networking.security.IActionSource;
import appeng.api.storage.ITerminalHost;
import appeng.container.slot.SlotCraftingTerm;
import appeng.helpers.IContainerCraftingPacket;

import thaumicenergistics.crafting.ArcaneCrafting;
import thaumicenergistics.crafting.ArcaneTerminalRecipe;

/**
 * The crafting terminal's result slot, which also pays for an arcane craft. AE2 looks the recipe up once for each
 * item crafted, before it draws the ingredients, and that is when the vis and the crystals go. From then on the
 * craft is of that recipe: paying may leave too little for another one, so it is not looked up again.
 */
public class SlotArcaneResult extends SlotCraftingTerm {

    private final ArcaneCrafting crafting;
    /** The recipe of the craft going on, paid for if it is arcane; null between crafts. */
    @Nullable
    private IRecipe current;

    public SlotArcaneResult(final EntityPlayer player, final IActionSource source, final IEnergySource energy,
            final ITerminalHost host, final IItemHandler grid, final IItemHandler output,
            final IContainerCraftingPacket container, final ArcaneCrafting crafting) {
        super(player, source, energy, host, grid, grid, output, 0, 0, container);
        this.crafting = crafting;
    }

    @Nullable
    @Override
    protected IRecipe findRecipe(final InventoryCrafting grid, final World world, final EntityPlayer player) {
        IRecipe recipe = super.findRecipe(grid, world, player);
        if (recipe instanceof ArcaneTerminalRecipe arcane && !this.crafting.pay(arcane.getArcane())) {
            recipe = null;
        }
        if (recipe == null) {
            // With no recipe AE2 still hands the result out when the grid holds nothing but that same tool, its old
            // way of repairing. This grid is a copy made for the lookup, and a block in it rules that out.
            grid.setInventorySlotContents(0, new ItemStack(Blocks.BARRIER));
        }
        this.current = recipe;
        return recipe;
    }

    @Override
    protected NonNullList<ItemStack> getRemainingItems(final InventoryCrafting grid, final World world) {
        final IRecipe recipe = this.current;
        this.current = null;
        return recipe == null ? NonNullList.withSize(grid.getSizeInventory(), ItemStack.EMPTY)
                : recipe.getRemainingItems(grid);
    }
}

/*
 * Copyright (c) 2026 Thaumic Energistics UD contributors
 * Licensed under the MIT License; see LICENSE.
 */

package thaumicenergistics.crafting;

import javax.annotation.Nullable;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import thaumcraft.api.ThaumcraftApiHelper;
import thaumcraft.api.aspects.Aspect;
import thaumcraft.api.aspects.AspectList;
import thaumcraft.api.crafting.IArcaneRecipe;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.networking.energy.IEnergySource;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.MEStorage;
import appeng.util.Platform;

/**
 * An arcane terminal's crafting, wherever the terminal is: a part on a cable or a mode of the wireless terminal.
 * It crafts what the arcane workbench crafts, plain recipes included; an arcane one also needs its vis in the aura
 * and its crystals in the network, and gives no result until both are there. The aura is read where the terminal
 * is at the moment it is asked, the craft itself included.
 */
public final class ArcaneCrafting {

    /** What the terminal the crafting happens at has to say for itself. */
    public interface Host {

        EntityPlayer getPlayer();

        World getWorld();

        BlockPos getPos();

        /** With an Arcane Charging Card, the eight chunks around too. */
        boolean isCharging();

        @Nullable
        MEStorage getNetwork();

        IActionSource getSource();

        IEnergySource getEnergy();
    }

    /** The aura changes on its own, so what the result slot shows is checked again this often. */
    private static final int RECHECK_TICKS = 10;

    private final Host host;
    @Nullable
    private IArcaneRecipe arcane;
    @Nullable
    private IRecipe plain;
    private ArcaneCosts costs = ArcaneCosts.NONE;
    private int ticks;
    /** The grid {@link #arcane} was looked up for, until the next recheck; null to look again. */
    @Nullable
    private ItemStack[] searched;

    public ArcaneCrafting(final Host host) {
        this.host = host;
    }

    /** What the server last worked out, for it to send on. */
    public ArcaneCosts getCosts() {
        return this.costs;
    }

    /** True once every so many ticks, when the result slot is to be looked at again. */
    public boolean recheck() {
        if (++this.ticks < RECHECK_TICKS) {
            return false;
        }
        this.ticks = 0;
        this.searched = null;
        return true;
    }

    /**
     * An arcane recipe first, as the workbench looks, and only if it can be paid for now; a plain one otherwise. The
     * client cannot see the aura or the network and goes by {@code known}, what it was last sent.
     */
    @Nullable
    public IRecipe findRecipe(final InventoryCrafting grid, final World world, final ArcaneCosts known) {
        if (!this.sameGrid(grid)) {
            this.arcane = ArcaneTerminalRecipe.find(grid, this.host.getPlayer(), this.arcane);
            this.searched = new ItemStack[grid.getSizeInventory()];
            for (int slot = 0; slot < this.searched.length; slot++) {
                this.searched[slot] = grid.getStackInSlot(slot).copy();
            }
        }
        if (this.arcane != null) {
            final boolean payable = Platform.isServer() ? this.work(this.arcane).canPay() : known.canPay();
            return payable ? new ArcaneTerminalRecipe(this.arcane) : null;
        }
        if (Platform.isServer()) {
            this.costs = new ArcaneCosts(-1, this.visAvailable(), new int[6], new boolean[6], this.stored());
        }
        if (this.plain == null || !this.plain.matches(grid, world)) {
            this.plain = CraftingManager.findMatchingRecipe(grid, world);
        }
        return this.plain;
    }

    /**
     * Whether {@code grid} holds what the last lookup saw. A shift-click craft asks after every item it makes, and a
     * grid with no arcane recipe on it goes through every arcane recipe there is each time.
     */
    private boolean sameGrid(final InventoryCrafting grid) {
        if (this.searched == null || this.searched.length != grid.getSizeInventory()) {
            return false;
        }
        for (int slot = 0; slot < this.searched.length; slot++) {
            final ItemStack was = this.searched[slot];
            final ItemStack now = grid.getStackInSlot(slot);
            if (was.isEmpty() != now.isEmpty() || !ItemStack.areItemsEqual(was, now)
                    || !ItemStack.areItemStackTagsEqual(was, now)) {
                return false;
            }
        }
        return true;
    }

    private ArcaneCosts work(final IArcaneRecipe recipe) {
        final int[] needed = new int[ArcaneGrid.PRIMALS.length];
        final boolean[] missing = new boolean[ArcaneGrid.PRIMALS.length];
        final long[] stored = this.stored();
        final AspectList crystals = recipe.getCrystals();
        if (crystals != null) {
            int total = 0;
            for (int index = 0; index < ArcaneGrid.PRIMALS.length; index++) {
                needed[index] = crystals.getAmount(ArcaneGrid.PRIMALS[index]);
                total += needed[index];
            }
            // Crystals the network has no power to hand over are as good as not there.
            double power = this.powerFor(total);
            for (int index = 0; index < ArcaneGrid.PRIMALS.length; index++) {
                missing[index] = needed[index] > stored[index] || needed[index] > 0 && needed[index] > power;
                power -= needed[index];
            }
        }
        this.costs = new ArcaneCosts(ArcaneVis.cost(recipe, this.host.getPlayer()), this.visAvailable(), needed,
                missing, stored);
        return this.costs;
    }

    private int visAvailable() {
        return ArcaneVis.available(this.host.getWorld(), this.host.getPos(), this.host.isCharging());
    }

    /** How many of each primal crystal the network would give up. */
    private long[] stored() {
        final long[] stored = new long[ArcaneGrid.PRIMALS.length];
        final MEStorage network = this.host.getNetwork();
        if (network != null) {
            for (int index = 0; index < ArcaneGrid.PRIMALS.length; index++) {
                stored[index] = network.extract(crystal(ArcaneGrid.PRIMALS[index]), Long.MAX_VALUE,
                        Actionable.SIMULATE, this.host.getSource());
            }
        }
        return stored;
    }

    /** What the network's power is good for of {@code crystals} taken out of it, at 1 AE each. */
    private double powerFor(final int crystals) {
        final IEnergySource energy = this.host.getEnergy();
        return crystals <= 0 || energy == null ? 0
                : energy.extractAEPower(crystals, Actionable.SIMULATE, PowerMultiplier.CONFIG) + 0.0001;
    }

    private static AEItemKey crystal(final Aspect aspect) {
        return AEItemKey.of(ThaumcraftApiHelper.makeCrystal(aspect));
    }

    /**
     * Takes what one craft of {@code recipe} costs, all of it or nothing. Called before the craft draws its
     * ingredients: the network may hold only as many crystals as the recipe costs, and one of them may be an
     * ingredient too.
     *
     * @return whether it was paid.
     */
    public boolean pay(final IArcaneRecipe recipe) {
        final ArcaneCosts due = this.work(recipe);
        if (!due.canPay()) {
            return false;
        }
        final MEStorage network = this.host.getNetwork();
        final int[] taken = new int[ArcaneGrid.PRIMALS.length];
        for (int index = 0; index < taken.length; index++) {
            final int needed = due.getCrystalsNeeded(index);
            if (needed <= 0) {
                continue;
            }
            taken[index] = (int) Platform.poweredExtraction(this.host.getEnergy(), network,
                    crystal(ArcaneGrid.PRIMALS[index]), needed, this.host.getSource());
            if (taken[index] < needed) {
                this.giveBack(network, taken);
                return false;
            }
        }
        ArcaneVis.drain(this.host.getWorld(), this.host.getPos(), due.getVisCost(), this.host.isCharging());
        return true;
    }

    private void giveBack(final MEStorage network, final int[] taken) {
        final EntityPlayer player = this.host.getPlayer();
        for (int index = 0; index < taken.length; index++) {
            if (taken[index] <= 0) {
                continue;
            }
            final AEItemKey crystal = crystal(ArcaneGrid.PRIMALS[index]);
            final long left = taken[index]
                    - network.insert(crystal, taken[index], Actionable.MODULATE, this.host.getSource());
            if (left > 0) {
                final ItemStack rest = crystal.toStack((int) left);
                if (!player.inventory.addItemStackToInventory(rest)) {
                    player.dropItem(rest, false);
                }
            }
        }
    }
}

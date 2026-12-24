/*
 * Copyright (c) 2026 Thaumic Energistics UD contributors
 * Licensed under the MIT License; see LICENSE.
 */

package thaumicenergistics.me.strategy;

import java.lang.reflect.Field;

import javax.annotation.Nullable;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import thaumcraft.api.aspects.Aspect;
import thaumcraft.api.aspects.AspectList;
import thaumcraft.api.aspects.IAspectContainer;
import thaumcraft.api.crafting.CrucibleRecipe;
import thaumcraft.common.tiles.crafting.TileCrucible;
import thaumcraft.common.tiles.crafting.TileInfusionMatrix;
import thaumcraft.common.tiles.crafting.TileThaumatorium;
import thaumcraft.common.tiles.crafting.TileThaumatoriumTop;
import thaumcraft.common.tiles.devices.TileMirrorEssentia;
import thaumcraft.common.tiles.devices.TilePotionSprayer;
import thaumcraft.common.tiles.devices.TileRechargePedestal;
import thaumcraft.common.tiles.essentia.TileAlembic;
import thaumcraft.common.tiles.essentia.TileCentrifuge;
import thaumcraft.common.tiles.essentia.TileJarFillable;
import thaumcraft.common.tiles.essentia.TileJarFillableVoid;
import thaumcraft.common.tiles.essentia.TileTubeBuffer;

import thaumicenergistics.tile.TileInfusionProvider;

/**
 * Moving essentia in and out of Thaumcraft's {@link IAspectContainer}, which has no way to ask what an insert
 * would do without doing it and differs from block to block in what it takes per call.
 */
final class AspectContainers {

    private static final int JAR_CAPACITY = 250;
    private static final int TUBE_BUFFER_CAPACITY = 10;
    private static final Field CURRENT_RECIPE = ReflectionHelper.findField(TileThaumatorium.class, "currentRecipe");

    private AspectContainers() {
    }

    @Nullable
    static IAspectContainer get(final World world, final BlockPos pos) {
        if (world.getChunkProvider().getLoadedChunk(pos.getX() >> 4, pos.getZ() >> 4) == null) {
            return null;
        }
        final TileEntity target = world.getTileEntity(pos);
        // The provider is this network's essentia, not a container: a storage bus on it would count it twice.
        if (target instanceof TileInfusionProvider) {
            return null;
        }
        return target instanceof IAspectContainer container ? container : null;
    }

    /**
     * The tile that answers for {@code given} now: a transvector interface may be bound to another one at any time.
     * Null for one bound to no container or to an infusion provider, which is no container behind it either.
     */
    @Nullable
    private static IAspectContainer resolve(final IAspectContainer given) {
        if (!(given instanceof TileEntity tile)) {
            return given;
        }
        final TileEntity target = Transvectors.behind(tile);
        return target instanceof IAspectContainer container && !(target instanceof TileInfusionProvider) ? container
                : null;
    }

    /**
     * The crucible, the runic matrix and the recharge pedestal answer every insert as taken and keep none of it; the
     * centrifuge takes one aspect as the one it is splitting out. None of them is storage.
     */
    private static boolean acceptsInserts(final IAspectContainer container) {
        return !(container instanceof TileCrucible) && !(container instanceof TileInfusionMatrix)
                && !(container instanceof TileRechargePedestal) && !(container instanceof TileCentrifuge);
    }

    /** An unlinked mirror says it accepts anything, or fails when its other dimension is not there. */
    private static boolean accepts(final IAspectContainer container, final Aspect aspect) {
        return acceptsInserts(container) && (!(container instanceof TileMirrorEssentia mirror) || mirror.isLinkValid())
                && container.doesContainerAccept(aspect);
    }

    static AspectList contents(final IAspectContainer given) {
        final IAspectContainer container = resolve(given);
        final AspectList aspects = container == null ? null : container.getAspects();
        return aspects == null ? new AspectList() : aspects;
    }

    /**
     * How much an insert would take, worked out from what the container is instead of trying it. A container
     * this does not know is taken at its word that it accepts the aspect, so the caller has to be ready for some of
     * it to come back.
     */
    static int simulateInsert(final IAspectContainer given, final Aspect aspect, final int amount) {
        final IAspectContainer container = resolve(given);
        if (amount <= 0 || container == null || !accepts(container, aspect)) {
            return 0;
        }
        if (container instanceof TileJarFillable jar) {
            if (jar.amount > 0 && jar.aspect != aspect) {
                return 0;
            }
            return jar instanceof TileJarFillableVoid ? amount : Math.min(amount, JAR_CAPACITY - jar.amount);
        }
        if (container instanceof TileAlembic alembic) {
            return alembic.aspectFilter != null && alembic.aspectFilter != aspect
                    || alembic.amount > 0 && alembic.aspect != aspect ? 0
                            : Math.max(0, Math.min(amount, alembic.maxAmount - alembic.amount));
        }
        if (container instanceof TilePotionSprayer sprayer) {
            return Math.max(0, Math.min(amount,
                    sprayer.recipe.getAmount(aspect) - sprayer.recipeProgress.getAmount(aspect)));
        }
        if (container instanceof TileTubeBuffer) {
            return Math.max(0, Math.min(amount, TUBE_BUFFER_CAPACITY - contents(container).visSize()));
        }
        if (isThaumatorium(container)) {
            return Math.min(amount, thaumatoriumRoom(container, aspect));
        }
        return amount;
    }

    /**
     * {@link #simulateInsert} for a network, which counts on every essentia it is promised. A mirror only says that
     * something around its other end takes the aspect, not how much.
     */
    static int promiseInsert(final IAspectContainer given, final Aspect aspect, final int amount) {
        final int room = simulateInsert(given, aspect, amount);
        return resolve(given) instanceof TileMirrorEssentia ? Math.min(room, 1) : room;
    }

    /**
     * Some containers take one essentia per call and refuse more, so a refused batch is retried one at a time.
     */
    static int insert(final IAspectContainer given, final Aspect aspect, final int amount) {
        final IAspectContainer container = resolve(given);
        if (amount <= 0 || container == null || !accepts(container, aspect)) {
            return 0;
        }
        if (isThaumatorium(container) && thaumatoriumRoom(container, aspect) <= 0) {
            return 0;
        }
        int added = amount - container.addToContainer(aspect, amount);
        if (added == 0 && amount > 1) {
            while (added < amount && container.addToContainer(aspect, 1) == 0) {
                added++;
            }
        }
        return added;
    }

    private static boolean isThaumatorium(final IAspectContainer container) {
        return container instanceof TileThaumatorium || container instanceof TileThaumatoriumTop;
    }

    /**
     * A thaumatorium, through either of its halves, takes what the recipe it is on still needs. Before it has
     * picked one, Thaumcraft's own insert throws, so it is not asked then.
     */
    private static int thaumatoriumRoom(final IAspectContainer container, final Aspect aspect) {
        final TileThaumatorium thaumatorium = container instanceof TileThaumatoriumTop
                ? ((TileThaumatoriumTop) container).thaumatorium
                : (TileThaumatorium) container;
        if (thaumatorium == null) {
            return 0;
        }
        final CrucibleRecipe recipe = currentRecipe(thaumatorium);
        if (recipe == null || recipe.getAspects() == null) {
            return 0;
        }
        return Math.max(0, recipe.getAspects().getAmount(aspect) - thaumatorium.essentia.getAmount(aspect));
    }

    @Nullable
    private static CrucibleRecipe currentRecipe(final TileThaumatorium thaumatorium) {
        try {
            return (CrucibleRecipe) CURRENT_RECIPE.get(thaumatorium);
        } catch (final IllegalAccessException e) {
            return null;
        }
    }

    static int simulateExtract(final IAspectContainer given, final Aspect aspect, final int amount) {
        final IAspectContainer container = resolve(given);
        // The sprayer counts what its potion has had so far and never gives any of it back.
        return container == null || container instanceof TilePotionSprayer ? 0
                : Math.max(0, Math.min(amount, container.containerContains(aspect)));
    }

    /**
     * A take is all or nothing, so only what the container holds is asked for.
     */
    static int extract(final IAspectContainer given, final Aspect aspect, final int amount) {
        final IAspectContainer container = resolve(given);
        final int available = container == null ? 0 : simulateExtract(container, aspect, amount);
        if (available <= 0) {
            return 0;
        }
        if (container.takeFromContainer(aspect, available)) {
            return available;
        }
        int taken = 0;
        while (taken < available && container.takeFromContainer(aspect, 1)) {
            taken++;
        }
        return taken;
    }
}

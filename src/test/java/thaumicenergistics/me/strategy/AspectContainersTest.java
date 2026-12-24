/*
 * Copyright (c) 2026 Thaumic Energistics UD contributors
 * Licensed under the MIT License; see LICENSE.
 */

package thaumicenergistics.me.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import thaumcraft.api.aspects.Aspect;
import thaumcraft.api.aspects.AspectList;
import thaumcraft.common.tiles.crafting.TileInfusionMatrix;
import thaumcraft.common.tiles.devices.TileMirrorEssentia;
import thaumcraft.common.tiles.devices.TilePotionSprayer;
import thaumcraft.common.tiles.devices.TileRechargePedestal;
import thaumcraft.common.tiles.essentia.TileAlembic;

/** What the network is promised by containers that say they accept more than they take. */
class AspectContainersTest {

    private static TileAlembic alembic(final Aspect aspect, final int amount) {
        final TileAlembic alembic = new TileAlembic();
        alembic.aspect = aspect;
        alembic.amount = amount;
        return alembic;
    }

    @Test
    void anAlembicHasRoomForItsOwnAspectOnly() {
        assertEquals(8, AspectContainers.simulateInsert(alembic(Aspect.AIR, 120), Aspect.AIR, 64));
        assertEquals(0, AspectContainers.simulateInsert(alembic(Aspect.AIR, 128), Aspect.AIR, 1));
        assertEquals(0, AspectContainers.simulateInsert(alembic(Aspect.AIR, 1), Aspect.FIRE, 1));
        assertEquals(64, AspectContainers.simulateInsert(alembic(null, 0), Aspect.FIRE, 64));
    }

    @Test
    void anAlembicsLabelIsHonoured() {
        final TileAlembic labelled = alembic(null, 0);
        labelled.aspectFilter = Aspect.AIR;
        assertEquals(0, AspectContainers.simulateInsert(labelled, Aspect.FIRE, 1));
        assertEquals(1, AspectContainers.simulateInsert(labelled, Aspect.AIR, 1));
    }

    @Test
    void whatDestroysEssentiaIsOfferedNone() {
        assertEquals(0, AspectContainers.insert(new TileInfusionMatrix(), Aspect.AIR, 5));
        assertEquals(0, AspectContainers.insert(new TileRechargePedestal(), Aspect.AIR, 5));
    }

    @Test
    void anUnlinkedMirrorTakesNothing() {
        assertEquals(0, AspectContainers.simulateInsert(new TileMirrorEssentia(), Aspect.AIR, 5));
        assertEquals(0, AspectContainers.insert(new TileMirrorEssentia(), Aspect.AIR, 5));
    }

    @Test
    void aSprayerTakesWhatItsPotionNeedsAndGivesNothingBack() {
        final TilePotionSprayer sprayer = new TilePotionSprayer();
        sprayer.recipe = new AspectList().add(Aspect.AIR, 10);
        sprayer.recipeProgress = new AspectList().add(Aspect.AIR, 7);
        assertEquals(3, AspectContainers.simulateInsert(sprayer, Aspect.AIR, 64));
        assertEquals(0, AspectContainers.simulateInsert(sprayer, Aspect.FIRE, 64));
        assertEquals(0, AspectContainers.simulateExtract(sprayer, Aspect.AIR, 7));
    }
}

/*
 * Copyright (c) 2026 Thaumic Energistics UD contributors
 * Licensed under the MIT License; see LICENSE.
 */

package thaumicenergistics.me.strategy;

import java.lang.reflect.Method;

import javax.annotation.Nullable;

import net.minecraft.tileentity.TileEntity;

/**
 * Thaumic Tinkerer's transvector interface answers for the tile it is bound to, so what that tile is has to be asked
 * of the tile itself. The mod is not needed to run this one, hence the reflection.
 */
final class Transvectors {

    private static final String INTERFACE =
            "com.nekokittygames.thaumictinkerer.common.tileentity.transvector.TileEntityTransvectorInterface";
    /** One interface may be bound to another. */
    private static final int MAX_HOPS = 4;

    @Nullable
    private static final Class<?> TYPE;
    @Nullable
    private static final Method GET_TILE;

    static {
        Class<?> type = null;
        Method getTile = null;
        try {
            type = Class.forName(INTERFACE);
            getTile = type.getMethod("getTile");
        } catch (final ReflectiveOperationException | LinkageError e) {
            type = null;
        }
        TYPE = type;
        GET_TILE = getTile;
    }

    private Transvectors() {
    }

    /**
     * @return {@code tile}, or what it is bound to if it is a transvector interface; null for one bound to nothing.
     */
    @Nullable
    static TileEntity behind(@Nullable final TileEntity tile) {
        TileEntity target = tile;
        for (int hop = 0; TYPE != null && TYPE.isInstance(target); hop++) {
            if (hop == MAX_HOPS) {
                return null;
            }
            try {
                target = (TileEntity) GET_TILE.invoke(target);
            } catch (final ReflectiveOperationException e) {
                return null;
            }
        }
        return target;
    }
}

/*
 * Copyright (c) 2026 Thaumic Energistics UD contributors
 * Licensed under the MIT License; see LICENSE.
 */

package thaumicenergistics.me;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;

import net.minecraft.util.EnumFacing;

import org.junit.jupiter.api.Test;

import thaumcraft.api.aspects.Aspect;
import thaumcraft.api.aspects.IEssentiaTransport;

import appeng.api.behaviors.GenericInternalInventory;
import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageService;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;

/** An interface drawing on a tube while its network promises more room than it has. */
class InterfaceEssentiaTest {

    /** Promises to take anything, and takes it only while {@link #open}. */
    private static final class Network implements MEStorage {

        private boolean open;
        private long stored;

        @Override
        public long insert(final AEKey what, final long amount, final Actionable mode, final IActionSource source) {
            if (mode == Actionable.SIMULATE) {
                return amount;
            }
            if (!this.open) {
                return 0;
            }
            this.stored += amount;
            return amount;
        }
    }

    private int inTube = 5;

    /** @param takesBack whether essentia can be put into it from the interface's side. */
    private IEssentiaTransport tube(final boolean takesBack) {
        return (IEssentiaTransport) Proxy.newProxyInstance(this.getClass().getClassLoader(),
                new Class<?>[] { IEssentiaTransport.class }, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "canOutputTo":
                            return true;
                        case "getSuctionAmount":
                        case "getMinimumSuction":
                            return 0;
                        case "getEssentiaAmount":
                            return this.inTube;
                        case "getEssentiaType":
                            return Aspect.AIR;
                        case "takeEssentia":
                            this.inTube--;
                            return 1;
                        case "addEssentia":
                            if (takesBack) {
                                this.inTube++;
                            }
                            return takesBack ? 1 : 0;
                        default:
                            throw new UnsupportedOperationException(method.getName());
                    }
                });
    }

    private static InterfaceEssentia over(final MEStorage network) {
        final GenericInternalInventory empty = (GenericInternalInventory) Proxy.newProxyInstance(
                InterfaceEssentiaTest.class.getClassLoader(), new Class<?>[] { GenericInternalInventory.class },
                (proxy, method, args) -> 0);
        final IStorageService service = (IStorageService) Proxy.newProxyInstance(
                InterfaceEssentiaTest.class.getClassLoader(), new Class<?>[] { IStorageService.class },
                (proxy, method, args) -> network);
        return new InterfaceEssentia(empty, () -> service, null);
    }

    @Test
    void whatTheNetworkRefusesGoesBackIntoTheTube() {
        final Network network = new Network();
        final InterfaceEssentia on = over(network);
        for (int pull = 0; pull < 3; pull++) {
            on.pullFrom(this.tube(true), EnumFacing.UP);
        }
        assertEquals(5, this.inTube);
        assertEquals(0, network.stored);
    }

    @Test
    void whatTheTubeWillNotTakeBackIsHeldForTheNetwork() {
        final Network network = new Network();
        final InterfaceEssentia on = over(network);
        for (int pull = 0; pull < 3; pull++) {
            on.pullFrom(this.tube(false), EnumFacing.UP);
        }
        assertEquals(4, this.inTube);

        network.open = true;
        on.pullFrom(this.tube(false), EnumFacing.UP);
        assertEquals(3, this.inTube);
        assertEquals(2, network.stored);
    }
}

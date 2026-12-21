package com.carddemo.util;

import java.time.Duration;

/**
 * Java equivalent of {@code app/asm/MVSWAIT.asm} and {@code app/cbl/COBSWAIT.cbl}.
 *
 * <p>Accepts a delay in centiseconds (1/100th of a second, i.e., 10ms per unit)
 * and sleeps for that interval. Uses an injectable {@link Sleeper} for deterministic testing.
 */
public final class CentisecondWaiter {

    @FunctionalInterface
    public interface Sleeper {
        void sleepMillis(long millis) throws InterruptedException;
    }

    private final Sleeper sleeper;

    public CentisecondWaiter() {
        this(Thread::sleep);
    }

    public CentisecondWaiter(Sleeper sleeper) {
        this.sleeper = sleeper;
    }

    /**
     * Parses the 8-character {@code SYSIN} parameter used by {@code COBSWAIT.cbl}
     * and waits for the specified number of centiseconds.
     */
    public Duration waitFromParm(String parmValue) throws InterruptedException {
        if (parmValue == null) {
            throw new IllegalArgumentException("COBSWAIT parameter must not be blank");
        }
        String field = parmValue.length() > 8 ? parmValue.substring(0, 8) : parmValue;
        if (field.trim().isEmpty()) {
            throw new IllegalArgumentException("COBSWAIT parameter must not be blank");
        }
        long centiseconds = Long.parseLong(field.trim());
        return waitCentiseconds(centiseconds);
    }

    public Duration waitCentiseconds(long centiseconds) throws InterruptedException {
        if (centiseconds < 0) {
            throw new IllegalArgumentException("Wait centiseconds must be non-negative: " + centiseconds);
        }
        long millis = Math.multiplyExact(centiseconds, 10L);
        if (millis > 0) {
            sleeper.sleepMillis(millis);
        }
        return Duration.ofMillis(millis);
    }
}

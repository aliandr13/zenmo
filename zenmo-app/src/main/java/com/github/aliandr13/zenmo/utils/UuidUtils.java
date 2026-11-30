package com.github.aliandr13.zenmo.utils;

import java.security.SecureRandom;
import java.util.Random;
import java.util.UUID;
import lombok.experimental.UtilityClass;

/**
 * UUID helpers. Java 25 has no built-in UUIDv7 generator, so it is implemented here (RFC 9562, section 5.7).
 */
@UtilityClass
public class UuidUtils {

    private static final Random RANDOM = new SecureRandom();

    private static final long TIMESTAMP_MASK = 0xFFFF_FFFF_FFFFL;
    private static final long VERSION_7 = 0x7000L;
    private static final long RAND_A_MASK = 0x0FFFL;
    private static final long VARIANT_RFC = 0x8000_0000_0000_0000L;
    private static final long RAND_B_MASK = 0x3FFF_FFFF_FFFF_FFFFL;

    /**
     * Generates a time-ordered UUIDv7: a 48-bit Unix timestamp in milliseconds followed by 74 random bits.
     *
     * <p>IDs created in different milliseconds sort by creation time; within the same millisecond the order is
     * random (no monotonic counter), which is enough for index locality.
     *
     * @return a new random UUIDv7.
     */
    public static UUID uuidV7() {
        return uuidV7(System.currentTimeMillis(), RANDOM);
    }

    static UUID uuidV7(long epochMillis, Random random) {
        long msb = (epochMillis & TIMESTAMP_MASK) << 16 | VERSION_7 | random.nextLong() & RAND_A_MASK;
        long lsb = VARIANT_RFC | random.nextLong() & RAND_B_MASK;
        return new UUID(msb, lsb);
    }

}

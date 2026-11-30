package com.github.aliandr13.zenmo.utils;

import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class UuidUtilsTest {

    @Test
    void generatesVersion7WithRfcVariant() {
        UUID uuid = UuidUtils.uuidV7();

        assertThat(uuid.version()).isEqualTo(7);
        assertThat(uuid.variant()).isEqualTo(2);
    }

    @Test
    void embedsCurrentTimestamp() {
        long before = System.currentTimeMillis();
        UUID uuid = UuidUtils.uuidV7();
        long after = System.currentTimeMillis();

        assertThat(uuid.getMostSignificantBits() >>> 16).isBetween(before, after);
    }

    @Test
    void layoutMatchesRfc9562() {
        // All random bits set: only the version and variant bits may be cleared.
        Random allOnes = new Random() {
            @Override
            public long nextLong() {
                return -1L;
            }
        };

        UUID uuid = UuidUtils.uuidV7(0x0123_4567_89ABL, allOnes);

        assertThat(uuid).hasToString("01234567-89ab-7fff-bfff-ffffffffffff");
    }

    @Test
    void zeroRandomBitsKeepVersionAndVariant() {
        Random allZeros = new Random() {
            @Override
            public long nextLong() {
                return 0L;
            }
        };

        UUID uuid = UuidUtils.uuidV7(0L, allZeros);

        assertThat(uuid).hasToString("00000000-0000-7000-8000-000000000000");
    }

    @Test
    void sortsByCreationTime() {
        Random random = new Random(42);
        UUID earlier = UuidUtils.uuidV7(1_000L, random);
        UUID later = UuidUtils.uuidV7(1_001L, random);

        assertThat(earlier.toString()).isLessThan(later.toString());
    }

    @Test
    void consecutiveIdsDiffer() {
        assertThat(UuidUtils.uuidV7()).isNotEqualTo(UuidUtils.uuidV7());
    }

}

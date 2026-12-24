package com.searchhub.catalog.product.search;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class PrefixRangeTest {

    @Test
    void incrementsLastCharacter() {
        assertThat(PrefixRange.exclusiveUpperBound("alpha")).contains("alphb");
        assertThat(PrefixRange.exclusiveUpperBound("a+b")).contains("a+c");
        assertThat(PrefixRange.exclusiveUpperBound(".*")).contains(".+");
    }

    @Test
    void emptyPrefixHasNoUpperBound() {
        assertThat(PrefixRange.exclusiveUpperBound("")).isEmpty();
    }

    @Test
    void skipsSurrogateRange() {
        assertThat(PrefixRange.exclusiveUpperBound("a\uD7FF")).contains("a\uE000");
    }

    @Test
    void handlesSupplementaryCodePoints() {
        String grin = new String(Character.toChars(0x1F600));
        String next = new String(Character.toChars(0x1F601));
        assertThat(PrefixRange.exclusiveUpperBound("a" + grin)).contains("a" + next);
    }

    @Test
    void carriesOverMaximumCodePoint() {
        String max = new String(Character.toChars(Character.MAX_CODE_POINT));
        assertThat(PrefixRange.exclusiveUpperBound("a" + max)).contains("b");
        assertThat(PrefixRange.exclusiveUpperBound(max)).isEmpty();
    }

    @Test
    void boundIsGreaterThanEveryExtensionInUtf8ByteOrder() {
        // MongoDB compares strings by UTF-8 bytes; check the property against tricky extensions.
        String prefix = "alpha";
        String upper = PrefixRange.exclusiveUpperBound(prefix).orElseThrow();
        String[] extensions = {"", " drill", "\uFFFF", new String(Character.toChars(0x10FFFF)), "zzzz"};
        for (String ext : extensions) {
            String candidate = prefix + ext;
            assertThat(compareUtf8(candidate, prefix)).as(candidate).isGreaterThanOrEqualTo(0);
            assertThat(compareUtf8(candidate, upper)).as(candidate).isLessThan(0);
        }
        assertThat(compareUtf8("alphb", upper)).isZero();
    }

    private static int compareUtf8(String a, String b) {
        return Arrays.compareUnsigned(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}

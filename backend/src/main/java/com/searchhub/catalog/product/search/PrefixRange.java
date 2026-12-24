package com.searchhub.catalog.product.search;

import java.util.Optional;

/**
 * Turns a literal prefix into a half-open string range {@code [prefix, upperBound)}.
 *
 * <p>MongoDB compares strings (without a collation) by their UTF-8 bytes, which is the same as
 * comparing Unicode code points. So every string that starts with {@code prefix} is at least
 * {@code prefix} and less than the string we get by incrementing the prefix's last code point.
 * A range query like this can use the {@code nameKey} index directly, and it treats user input
 * purely as data: no regular expression is ever built, so {@code ".*"} or {@code "A+B"} are
 * matched literally.
 */
public final class PrefixRange {

    private static final int SURROGATE_START = 0xD800;
    private static final int SURROGATE_END = 0xDFFF;

    private PrefixRange() {
    }

    /**
     * @return the smallest string greater than every string that starts with {@code prefix}, or empty
     *         when no such string exists (empty prefix, or a prefix made only of U+10FFFF), in which
     *         case the range has no upper bound
     */
    public static Optional<String> exclusiveUpperBound(String prefix) {
        int[] codePoints = prefix.codePoints().toArray();
        for (int i = codePoints.length - 1; i >= 0; i--) {
            int next = codePoints[i] + 1;
            if (next >= SURROGATE_START && next <= SURROGATE_END) {
                next = SURROGATE_END + 1; // surrogates are not valid code points in UTF-8
            }
            if (next <= Character.MAX_CODE_POINT) {
                return Optional.of(new String(codePoints, 0, i) + Character.toString(next));
            }
            // last code point is already U+10FFFF: drop it and increment the one before
        }
        return Optional.empty();
    }
}

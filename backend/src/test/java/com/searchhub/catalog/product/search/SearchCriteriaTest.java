package com.searchhub.catalog.product.search;

import com.searchhub.catalog.product.domain.Category;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SearchCriteriaTest {

    @Test
    void appliesDefaultsWhenParametersAreAbsent() {
        SearchCriteria criteria = SearchCriteria.from(null, null, null, null);

        assertThat(criteria).isEqualTo(new SearchCriteria("", null, 0, 20));
        assertThat(criteria.hasPrefix()).isFalse();
    }

    @Nested
    class Query {

        @Test
        void isTrimmedAndLowerCased() {
            assertThat(SearchCriteria.from("  ALPHA ", null, null, null).prefix()).isEqualTo("alpha");
        }

        @Test
        void lowerCasesWithRootLocaleRegardlessOfJvmDefault() {
            // Under tr-TR, "I".toLowerCase() gives a dotless "ı", which would never match "item".
            Locale original = Locale.getDefault();
            try {
                Locale.setDefault(Locale.forLanguageTag("tr-TR"));
                assertThat(SearchCriteria.from("ITEM", null, null, null).prefix()).isEqualTo("item");
            } finally {
                Locale.setDefault(original);
            }
        }

        @Test
        void keepsRegexMetacharactersAsLiteralText() {
            assertThat(SearchCriteria.from("A+B", null, null, null).prefix()).isEqualTo("a+b");
            assertThat(SearchCriteria.from(".*", null, null, null).prefix()).isEqualTo(".*");
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {"   ", "\t"})
        void blankMeansMatchAll(String q) {
            assertThat(SearchCriteria.from(q, null, null, null).hasPrefix()).isFalse();
        }

        @Test
        void allowsEightyCharactersAfterTrimming() {
            String eighty = "a".repeat(80);
            assertThat(SearchCriteria.from("   " + eighty + "   ", null, null, null).prefix()).isEqualTo(eighty);
        }

        @Test
        void rejectsMoreThanEightyCharactersAfterTrimming() {
            assertInvalid(() -> SearchCriteria.from("a".repeat(81), null, null, null), "q");
        }
    }

    @Nested
    class CategoryFilter {

        @Test
        void acceptsExactEnumNameAfterTrimming() {
            assertThat(SearchCriteria.from(null, " OFFICE ", null, null).category()).isEqualTo(Category.OFFICE);
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {"  "})
        void blankMeansAllCategories(String category) {
            assertThat(SearchCriteria.from(null, category, null, null).category()).isNull();
        }

        @ParameterizedTest
        @ValueSource(strings = {"TO", "tools", "Tools", "FOOD"})
        void rejectsUnknownOrDifferentlyCasedValues(String category) {
            assertInvalid(() -> SearchCriteria.from(null, category, null, null), "category");
        }
    }

    @Nested
    class Paging {

        @ParameterizedTest
        @ValueSource(ints = {0, 1, 1000})
        void acceptsPagesInRange(int page) {
            assertThat(SearchCriteria.from(null, null, page, null).page()).isEqualTo(page);
        }

        @ParameterizedTest
        @ValueSource(ints = {-1, 1001, Integer.MIN_VALUE, Integer.MAX_VALUE})
        void rejectsPagesOutOfRange(int page) {
            assertInvalid(() -> SearchCriteria.from(null, null, page, null), "page");
        }

        @ParameterizedTest
        @ValueSource(ints = {1, 20, 100})
        void acceptsSizesInRange(int size) {
            assertThat(SearchCriteria.from(null, null, null, size).size()).isEqualTo(size);
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -5, 101})
        void rejectsSizesOutOfRange(int size) {
            assertInvalid(() -> SearchCriteria.from(null, null, null, size), "size");
        }

        @Test
        void offsetOfDeepestAllowedPageFitsInAnInt() {
            assertThat(SearchCriteria.from(null, null, 1000, 100).offset()).isEqualTo(100_000);
        }
    }

    @Test
    void reportsEveryInvalidFieldAtOnce() {
        assertThatThrownBy(() -> SearchCriteria.from("x".repeat(81), "TO", -1, 0))
                .isInstanceOfSatisfying(InvalidSearchRequestException.class, ex ->
                        assertThat(ex.getErrors())
                                .extracting(InvalidSearchRequestException.FieldError::field)
                                .containsExactly("q", "category", "page", "size"));
    }

    private static void assertInvalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String field) {
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(InvalidSearchRequestException.class, ex ->
                        assertThat(ex.getErrors())
                                .extracting(InvalidSearchRequestException.FieldError::field)
                                .containsExactly(field));
    }
}

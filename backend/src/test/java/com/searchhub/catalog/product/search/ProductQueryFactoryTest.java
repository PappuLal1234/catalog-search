package com.searchhub.catalog.product.search;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.query.Query;

import static org.assertj.core.api.Assertions.assertThat;

class ProductQueryFactoryTest {

    @Test
    void broadSearchFiltersOnlyActiveProducts() {
        Document filter = ProductQueryFactory.countQuery(SearchCriteria.from(null, null, null, null)).getQueryObject();

        assertThat(filter).isEqualTo(new Document("active", true));
    }

    @Test
    void combinesActiveCategoryAndLiteralPrefixRange() {
        Document filter = ProductQueryFactory
                .countQuery(SearchCriteria.from(" ALPHA ", "TOOLS", null, null))
                .getQueryObject();

        assertThat(filter).isEqualTo(new Document("active", true)
                .append("category", "TOOLS")
                .append("nameKey", new Document("$gte", "alpha").append("$lt", "alphb")));
    }

    @Test
    void neverBuildsARegexFromUserInput() {
        Document filter = ProductQueryFactory.countQuery(SearchCriteria.from(".*", null, null, null)).getQueryObject();

        assertThat(filter.toJson()).doesNotContain("$regex");
        assertThat(filter.get("nameKey")).isEqualTo(new Document("$gte", ".*").append("$lt", ".+"));
    }

    @Test
    void pageQuerySortsDeterministicallyPagesAndProjectsPublicFields() {
        Query query = ProductQueryFactory.pageQuery(SearchCriteria.from("alpha", null, 3, 25));

        assertThat(query.getSortObject()).isEqualTo(new Document("nameKey", 1).append("_id", 1));
        assertThat(query.getSortObject().keySet()).containsExactly("nameKey", "_id");
        assertThat(query.getSkip()).isEqualTo(75);
        assertThat(query.getLimit()).isEqualTo(25);
        assertThat(query.getFieldsObject())
                .isEqualTo(new Document("name", 1).append("category", 1).append("priceCents", 1));
    }

    @Test
    void countQueryHasNoSkipOrLimit() {
        Query query = ProductQueryFactory.countQuery(SearchCriteria.from("alpha", null, 3, 25));

        assertThat(query.getSkip()).isZero();
        assertThat(query.getLimit()).isZero();
    }
}

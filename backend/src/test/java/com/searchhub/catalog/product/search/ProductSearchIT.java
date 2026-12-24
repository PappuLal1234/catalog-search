package com.searchhub.catalog.product.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.searchhub.catalog.product.domain.Product;
import com.searchhub.catalog.product.seed.ProductIndexInitializer;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end search against a real MongoDB with the full 50,007-document seed, covering the
 * acceptance cases A3-A8 from the specification. Needs Docker (Testcontainers).
 */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ProductSearchIT {

    @Container
    @ServiceConnection
    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7.0");

    @LocalServerPort
    int port;

    @Autowired
    TestRestTemplate rest;

    @Autowired
    MongoTemplate mongoTemplate;

    @Test
    void seedLoadsFiftyThousandAndSevenDocuments() {
        assertThat(mongoTemplate.count(new Query(), Product.class)).isEqualTo(50_007);
    }

    // A3
    @Test
    void trimmedUppercasePrefixWithCategoryReturnsActiveToolsInOrder() {
        JsonNode body = searchOk("q=%20ALPHA%20&category=TOOLS");

        assertThat(ids(body)).containsExactly("FIX-001", "FIX-002", "FIX-003");
        assertThat(body.get("total").asLong()).isEqualTo(3);
    }

    // A4
    @Test
    void regexMetacharactersAreLiteral() {
        assertThat(ids(searchOk("q=A%2BB"))).containsExactly("FIX-005");

        JsonNode dotStar = searchOk("q=.*");
        assertThat(ids(dotStar)).isEmpty();
        assertThat(dotStar.get("total").asLong()).isZero();
        assertThat(dotStar.get("totalPages").asInt()).isZero();
    }

    // A5
    @Test
    void categoryFilterAndInvalidCategory() {
        assertThat(ids(searchOk("q=alpha&category=OFFICE"))).containsExactly("FIX-007");
        assertThat(search("category=TO").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    // A6
    @Test
    void paginationIsDeterministicAndOutOfRangePageKeepsTotal() {
        JsonNode first = searchOk("q=alpha&category=TOOLS&size=2&page=0");
        assertThat(ids(first)).containsExactly("FIX-001", "FIX-002");
        assertThat(first.get("total").asLong()).isEqualTo(3);
        assertThat(first.get("totalPages").asInt()).isEqualTo(2);

        assertThat(ids(searchOk("q=alpha&category=TOOLS&size=2&page=1"))).containsExactly("FIX-003");

        JsonNode beyond = searchOk("q=alpha&category=TOOLS&size=2&page=2");
        assertThat(ids(beyond)).isEmpty();
        assertThat(beyond.get("total").asLong()).isEqualTo(3);
        assertThat(beyond.get("totalPages").asInt()).isEqualTo(2);
    }

    // A7
    @Test
    void invalidParametersAre400AndNoMatchesIsZero() {
        for (String query : List.of("page=-1", "page=1001", "size=0", "size=101", "size=abc",
                "q=" + "a".repeat(81))) {
            assertThat(search(query).getStatusCode()).as(query).isEqualTo(HttpStatus.BAD_REQUEST);
        }
        JsonNode none = searchOk("q=nothing-starts-like-this");
        assertThat(none.get("total").asLong()).isZero();
        assertThat(none.get("totalPages").asInt()).isZero();
    }

    @Test
    void broadSearchExcludesInactiveProductsAndCountsExactly() {
        // 45,000 active generated rows (every 10th is inactive) + 6 active fixtures
        JsonNode body = searchOk("size=100");
        assertThat(body.get("total").asLong()).isEqualTo(45_006);
        assertThat(body.get("totalPages").asInt()).isEqualTo(451);
        assertThat(body.get("items")).hasSize(100);
        assertThat(ids(body)).doesNotContain("FIX-004");
    }

    @Test
    void hiddenFixtureNeverAppears() {
        assertThat(ids(searchOk("q=alpha%20hidden"))).isEmpty();
    }

    // A8: the broad query is answered by an ordered index scan, not a collection scan + sort.
    @Test
    void broadSearchUsesIndexOrderAndReadsOnlyOnePage() {
        PlanSummary plan = explain(SearchCriteria.from(null, null, 0, 20));

        assertThat(plan.stages()).contains("IXSCAN").doesNotContain("COLLSCAN", "SORT");
        assertThat(plan.indexNames()).containsOnly(ProductIndexInitializer.ACTIVE_NAME_KEY_ID);
        assertThat(plan.nReturned()).isEqualTo(20);
        assertThat(plan.totalDocsExamined()).isEqualTo(20);
        assertThat(plan.totalKeysExamined()).isLessThanOrEqualTo(21);
    }

    @Test
    void categoryAndPrefixSearchUsesTheCategoryIndex() {
        PlanSummary plan = explain(SearchCriteria.from("item 1", "OFFICE", 0, 20));

        assertThat(plan.stages()).contains("IXSCAN").doesNotContain("COLLSCAN", "SORT");
        assertThat(plan.indexNames()).containsOnly(ProductIndexInitializer.ACTIVE_CATEGORY_NAME_KEY_ID);
        assertThat(plan.totalDocsExamined()).isEqualTo(plan.nReturned());
    }

    @Test
    void deepPageStillAvoidsSortingButWalksSkippedKeys() {
        PlanSummary plan = explain(SearchCriteria.from(null, null, 1000, 20));

        assertThat(plan.stages()).doesNotContain("COLLSCAN", "SORT");
        // skip is applied while walking the index: cost grows with the offset (see README).
        assertThat(plan.totalKeysExamined()).isGreaterThanOrEqualTo(20_000);
    }

    /** Takes an already-encoded query string; a URI (not a template) avoids double encoding. */
    private ResponseEntity<JsonNode> search(String queryString) {
        URI uri = URI.create("http://localhost:" + port + "/api/products/search?" + queryString);
        return rest.getForEntity(uri, JsonNode.class);
    }

    private JsonNode searchOk(String queryString) {
        ResponseEntity<JsonNode> response = search(queryString);
        assertThat(response.getStatusCode()).as(queryString).isEqualTo(HttpStatus.OK);
        return response.getBody();
    }

    private static List<String> ids(JsonNode body) {
        return StreamSupport.stream(body.get("items").spliterator(), false)
                .map(item -> item.get("id").asText())
                .toList();
    }

    record PlanSummary(List<String> stages, List<String> indexNames, long nReturned,
                       long totalKeysExamined, long totalDocsExamined) {
    }

    private PlanSummary explain(SearchCriteria criteria) {
        Query query = ProductQueryFactory.pageQuery(criteria);
        Document find = new Document("find", Product.COLLECTION)
                .append("filter", query.getQueryObject())
                .append("sort", query.getSortObject())
                .append("projection", query.getFieldsObject())
                .append("skip", (int) query.getSkip())
                .append("limit", query.getLimit());
        Document result = mongoTemplate.getDb().runCommand(
                new Document("explain", find).append("verbosity", "executionStats"));

        Document winningPlan = result.get("queryPlanner", Document.class).get("winningPlan", Document.class);
        Document stats = result.get("executionStats", Document.class);
        List<String> stages = new ArrayList<>();
        List<String> indexNames = new ArrayList<>();
        collect(winningPlan, stages, indexNames);
        PlanSummary summary = new PlanSummary(stages, indexNames,
                stats.get("nReturned", Number.class).longValue(),
                stats.get("totalKeysExamined", Number.class).longValue(),
                stats.get("totalDocsExamined", Number.class).longValue());
        System.out.printf("explain %s -> %s (%d ms)%n", criteria, summary,
                stats.get("executionTimeMillis", Number.class).longValue());
        return summary;
    }

    /** Walks classic and slot-based (SBE) explain shapes alike. */
    private static void collect(Object node, List<String> stages, List<String> indexNames) {
        if (node instanceof Document doc) {
            if (doc.get("stage") instanceof String stage) {
                stages.add(stage);
            }
            if (doc.get("indexName") instanceof String indexName) {
                indexNames.add(indexName);
            }
            doc.values().forEach(value -> collect(value, stages, indexNames));
        } else if (node instanceof List<?> list) {
            list.forEach(value -> collect(value, stages, indexNames));
        }
    }
}

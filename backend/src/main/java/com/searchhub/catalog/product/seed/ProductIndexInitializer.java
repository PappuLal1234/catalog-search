package com.searchhub.catalog.product.seed;

import com.searchhub.catalog.product.domain.Product;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.stereotype.Component;

/**
 * Creates the search indexes at startup (idempotent: MongoDB ignores an identical existing index).
 *
 * <p>Both follow the equality, sort, range rule for
 * {@code find({active: true, [category], [nameKey range]}).sort({nameKey: 1, _id: 1})}:
 * <ul>
 *   <li>{@code active_nameKey_id}: no category filter. {@code active} is an equality, so within
 *       {@code active=true} the keys are already in {@code (nameKey, _id)} order, and the nameKey
 *       prefix range is a contiguous slice of that.</li>
 *   <li>{@code active_category_nameKey_id}: with a category filter. Putting the second equality
 *       before the sort keys keeps the same property.</li>
 * </ul>
 * In both cases MongoDB reads exactly skip+limit index keys for a page, with no in-memory sort
 * and no 32 MB sort-memory limit.
 */
@Component
@Order(1)
public class ProductIndexInitializer implements ApplicationRunner {

    public static final String ACTIVE_NAME_KEY_ID = "active_nameKey_id";
    public static final String ACTIVE_CATEGORY_NAME_KEY_ID = "active_category_nameKey_id";

    private static final Logger log = LoggerFactory.getLogger(ProductIndexInitializer.class);

    private final MongoTemplate mongoTemplate;

    public ProductIndexInitializer(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        IndexOperations indexOps = mongoTemplate.indexOps(Product.class);
        indexOps.ensureIndex(new Index()
                .on("active", Sort.Direction.ASC)
                .on("nameKey", Sort.Direction.ASC)
                .on("_id", Sort.Direction.ASC)
                .named(ACTIVE_NAME_KEY_ID));
        indexOps.ensureIndex(new Index()
                .on("active", Sort.Direction.ASC)
                .on("category", Sort.Direction.ASC)
                .on("nameKey", Sort.Direction.ASC)
                .on("_id", Sort.Direction.ASC)
                .named(ACTIVE_CATEGORY_NAME_KEY_ID));
        log.info("Ensured product search indexes {} and {}", ACTIVE_NAME_KEY_ID, ACTIVE_CATEGORY_NAME_KEY_ID);
    }
}

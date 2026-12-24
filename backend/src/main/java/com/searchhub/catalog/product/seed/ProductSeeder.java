package com.searchhub.catalog.product.seed;

import com.searchhub.catalog.product.domain.Product;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

/** Loads the deterministic lab dataset (50,007 products) into an empty collection at startup. */
@Component
@Order(2)
@ConditionalOnProperty(name = "catalog.seed.enabled", havingValue = "true", matchIfMissing = true)
public class ProductSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ProductSeeder.class);
    private static final int BATCH_SIZE = 5_000;

    private final MongoTemplate mongoTemplate;

    public ProductSeeder(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        long existing = mongoTemplate.estimatedCount(Product.class);
        if (existing > 0) {
            log.info("Products collection already has {} documents; skipping seed", existing);
            return;
        }
        long start = System.nanoTime();
        mongoTemplate.insert(ProductSeedData.FIXTURES, Product.class);
        for (int from = 1; from <= ProductSeedData.GENERATED_COUNT; from += BATCH_SIZE) {
            int to = Math.min(from + BATCH_SIZE - 1, ProductSeedData.GENERATED_COUNT);
            mongoTemplate.insert(ProductSeedData.generatedBatch(from, to), Product.class);
        }
        log.info("Seeded {} products in {} ms",
                ProductSeedData.GENERATED_COUNT + ProductSeedData.FIXTURES.size(),
                (System.nanoTime() - start) / 1_000_000);
    }
}

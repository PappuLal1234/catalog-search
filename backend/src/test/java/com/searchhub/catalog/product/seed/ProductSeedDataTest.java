package com.searchhub.catalog.product.seed;

import com.searchhub.catalog.product.domain.Product;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class ProductSeedDataTest {

    @Test
    void producesFiftyThousandAndSevenUniqueProductsWithNormalizedKeys() {
        Set<String> ids = new HashSet<>();
        Stream.concat(ProductSeedData.FIXTURES.stream(),
                        ProductSeedData.generatedBatch(1, ProductSeedData.GENERATED_COUNT).stream())
                .forEach(p -> {
                    assertThat(ids.add(p.getId())).as("duplicate id %s", p.getId()).isTrue();
                    assertThat(p.getNameKey()).isEqualTo(p.getName().toLowerCase(Locale.ROOT));
                    assertThat(p.getPriceCents()).isPositive();
                });
        assertThat(ids).hasSize(50_007);
    }

    @Test
    void generatedRowsAreDeterministic() {
        Product a = ProductSeedData.generated(12_345);
        Product b = ProductSeedData.generated(12_345);
        assertThat(a).usingRecursiveComparison().isEqualTo(b);
        assertThat(a.getName()).isEqualTo("Item 12345");
    }
}

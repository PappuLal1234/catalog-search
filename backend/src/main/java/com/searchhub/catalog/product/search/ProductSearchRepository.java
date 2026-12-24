package com.searchhub.catalog.product.search;

import com.searchhub.catalog.product.domain.Product;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Explicit data access for search: filtering, sorting and paging all happen inside MongoDB. */
@Repository
public class ProductSearchRepository {

    private final MongoTemplate mongoTemplate;

    public ProductSearchRepository(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    /** Exact number of matching active products (countDocuments, index-backed). */
    public long count(SearchCriteria criteria) {
        return mongoTemplate.count(ProductQueryFactory.countQuery(criteria), Product.class);
    }

    /** One page of matching products, ordered by nameKey then _id. */
    public List<Product> findPage(SearchCriteria criteria) {
        return mongoTemplate.find(ProductQueryFactory.pageQuery(criteria), Product.class);
    }
}

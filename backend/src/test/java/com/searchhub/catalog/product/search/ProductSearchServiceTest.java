package com.searchhub.catalog.product.search;

import com.searchhub.catalog.product.api.ProductSearchResponse;
import com.searchhub.catalog.product.api.ProductSummary;
import com.searchhub.catalog.product.domain.Category;
import com.searchhub.catalog.product.seed.ProductSeedData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductSearchServiceTest {

    @Mock
    ProductSearchRepository repository;

    @InjectMocks
    ProductSearchService service;

    @ParameterizedTest(name = "total={0}, size={1} -> {2} pages")
    @CsvSource({"0,20,0", "1,20,1", "20,20,1", "21,20,2", "3,2,2", "50007,100,501"})
    void computesTotalPagesWithCeilingDivision(long total, int size, int expectedPages) {
        assertThat(ProductSearchService.totalPages(total, size)).isEqualTo(expectedPages);
    }

    @Test
    void mapsPageToPublicSummaries() {
        SearchCriteria criteria = SearchCriteria.from("alpha", "TOOLS", 0, 2);
        when(repository.count(criteria)).thenReturn(3L);
        when(repository.findPage(criteria)).thenReturn(List.of(
                ProductSeedData.FIXTURES.get(0), ProductSeedData.FIXTURES.get(1)));

        ProductSearchResponse response = service.search(criteria);

        assertThat(response.items()).containsExactly(
                new ProductSummary("FIX-001", "Alpha Drill", Category.TOOLS, 10_000),
                new ProductSummary("FIX-002", "Alpha Drill", Category.TOOLS, 12_000));
        assertThat(response.page()).isZero();
        assertThat(response.size()).isEqualTo(2);
        assertThat(response.total()).isEqualTo(3);
        assertThat(response.totalPages()).isEqualTo(2);
    }

    @Test
    void pageBeyondTheEndReturnsNoItemsKeepsTotalAndSkipsTheFind() {
        SearchCriteria criteria = SearchCriteria.from("alpha", "TOOLS", 2, 2);
        when(repository.count(criteria)).thenReturn(3L);

        ProductSearchResponse response = service.search(criteria);

        assertThat(response.items()).isEmpty();
        assertThat(response.total()).isEqualTo(3);
        assertThat(response.totalPages()).isEqualTo(2);
        verify(repository, never()).findPage(any());
    }

    @Test
    void noMatchesGivesZeroTotalAndZeroPages() {
        SearchCriteria criteria = SearchCriteria.from("zzz", null, null, null);
        when(repository.count(criteria)).thenReturn(0L);

        ProductSearchResponse response = service.search(criteria);

        assertThat(response.items()).isEmpty();
        assertThat(response.total()).isZero();
        assertThat(response.totalPages()).isZero();
        verify(repository, never()).findPage(any());
    }
}

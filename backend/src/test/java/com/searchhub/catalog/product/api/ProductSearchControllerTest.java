package com.searchhub.catalog.product.api;

import com.searchhub.catalog.product.domain.Category;
import com.searchhub.catalog.product.search.ProductSearchService;
import com.searchhub.catalog.product.search.SearchCriteria;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** HTTP contract of the search endpoint: parameter binding, response shape and error mapping. */
@WebMvcTest(ProductSearchController.class)
class ProductSearchControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    ProductSearchService searchService;

    @Test
    void returnsTheDocumentedResponseShape() throws Exception {
        when(searchService.search(any())).thenReturn(new ProductSearchResponse(
                List.of(new ProductSummary("FIX-001", "Alpha Drill", Category.TOOLS, 10_000)), 0, 2, 3, 2));

        mockMvc.perform(get("/api/products/search")
                        .param("q", " ALPHA ").param("category", "TOOLS").param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.items[0].id").value("FIX-001"))
                .andExpect(jsonPath("$.items[0].name").value("Alpha Drill"))
                .andExpect(jsonPath("$.items[0].category").value("TOOLS"))
                .andExpect(jsonPath("$.items[0].priceCents").value(10_000))
                .andExpect(jsonPath("$.items[0].nameKey").doesNotExist())
                .andExpect(jsonPath("$.items[0].active").doesNotExist())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));

        verify(searchService).search(new SearchCriteria("alpha", Category.TOOLS, 0, 2));
    }

    @Test
    void usesDefaultsWhenNoParametersAreGiven() throws Exception {
        when(searchService.search(any())).thenReturn(new ProductSearchResponse(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/api/products/search")).andExpect(status().isOk());

        verify(searchService).search(new SearchCriteria("", null, 0, 20));
    }

    @ParameterizedTest(name = "{0}={1} -> 400")
    @CsvSource({
            "page, -1",
            "page, 1001",
            "page, abc",
            "page, 99999999999",
            "size, 0",
            "size, 101",
            "size, ten",
            "size, 1.5",
            "category, TO",
            "category, tools"
    })
    void rejectsInvalidParametersWithProblemDetail(String name, String value) throws Exception {
        mockMvc.perform(get("/api/products/search").param(name, value))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Invalid search request"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors[0].field").value(name));

        verifyNoInteractions(searchService);
    }

    @Test
    void rejectsQueryLongerThanEightyCharacters() throws Exception {
        mockMvc.perform(get("/api/products/search").param("q", "a".repeat(81)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("q"));
    }

    @Test
    void unexpectedFailuresBecomeGeneric500WithoutLeakingDetails() throws Exception {
        when(searchService.search(any())).thenThrow(new IllegalStateException("mongo password=hunter2"));

        mockMvc.perform(get("/api/products/search"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.title").value("Internal server error"))
                .andExpect(content().string(not(containsString("hunter2"))));
    }

    @Test
    void unknownRoutesStay404() throws Exception {
        mockMvc.perform(get("/api/products/nope")).andExpect(status().isNotFound());
    }
}

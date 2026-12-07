package com.example.catalogFeed;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.SequenceWriter;

import static com.example.catalogFeed.CatalogConstant.*;

@RestController
@RequestMapping("/api/catalog")
public class CatalogFeedController {

    private final ObjectMapper objectMapper;

    public CatalogFeedController(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @GetMapping(value = "/feed", produces = "application/x-ndjson")
    public ResponseEntity<StreamingResponseBody> getNDJsonFeedStream(@RequestParam(defaultValue = "1500000") int count) {
        StreamingResponseBody responseBody = outputStream -> {
            ObjectWriter objectWriter = objectMapper.writer().withRootValueSeparator("\n");
            try (SequenceWriter sequenceWriter = objectWriter.writeValues(outputStream)) {
                for (int i = 1; i <= count; i++) {
                    int categoryIndex = i % CATAGORIES.length;
                    String brand = BRANDS[i % BRANDS.length];
                    String productType = PRODUCT_TYPES[i % PRODUCT_TYPES.length];
                    String sku = String.format("%s-%s-%07d", CATEGORY_CODES[categoryIndex], brand.substring(0, 3).toUpperCase(), i);

                    sequenceWriter.write(new Catalog(sku, brand + " " + productType + " Series " + (i % 100), brand, CATAGORIES[categoryIndex],
                            "Retail Catalog listing for " + brand + " " + productType + " (Model #" + i + ")",
                            1499L + ((i * 37L) % 25000L), i % 350));

                    if (i % 25_000 == 0) {
                        sequenceWriter.flush();
                    }

                }
                sequenceWriter.flush();
            }
        };
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/x-ndjson")).body(responseBody);
    }

    public record Catalog(String sku, String name, String category, String brand, String description, long priceCents,
                          int stock) {
    }


}

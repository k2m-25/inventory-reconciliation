package com.example.inventorySync;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.MappingIterator;
import tools.jackson.databind.ObjectMapper;

import java.io.BufferedInputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InventorySyncService {

    public static final int DEFAULT_CHUNK_SIZE = 2500;

    private static final String UPSERT_SQL = """
            INSERT INTO inventory_items (sku, name, brand, category, description, price_cents, stock, active, updated_at)
                                                VALUES (?, ?, ?, ?, ?, ?, ?, true, NOW())
                                                ON CONFLICT (sku) DO NOTHING;
            """;

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final InventoryRepository inventoryRepository;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @Value("${feed.service.url}")
    private String feedServiceUrl;

    // =========================================================================
    // BEFORE (NAIVE): RestClient Full-Body Buffering + JPA saveAll() -> OOM
    // =========================================================================
    @Transactional
    public long syncNaive(int count) {
        URI uri = URI.create(feedServiceUrl + "?count=" + count);

        byte[] rawPayload = restClient.get()
                .uri(uri)
                .accept(MediaType.parseMediaType("application/x-ndjson"))
                .retrieve()
                .body(byte[].class);

        if (rawPayload == null || rawPayload.length == 0) {
            return 0;
        }

        List<InventoryItem> incomingItems = new ArrayList<>();
        try (MappingIterator<InventoryItem> it = objectMapper.readerFor(InventoryItem.class).readValues(rawPayload)) {
            while (it.hasNext()) {
                incomingItems.add(it.next());
            }
        }

        Map<String, InventoryItem> existingBySku = inventoryRepository.findAll().stream()
                .collect(Collectors.toMap(InventoryItem::getSku, Function.identity()));

        for (InventoryItem incoming : incomingItems) {
            InventoryItem existing = existingBySku.get(incoming.getSku());
            if (existing != null) {
                existing.setName(incoming.getName());
                existing.setBrand(incoming.getBrand());
                existing.setCategory(incoming.getCategory());
                existing.setDescription(incoming.getDescription());
                existing.setPriceCents(incoming.getPriceCents());
                existing.setStock(incoming.getStock());
                existing.setActive(true);
            } else {
                existingBySku.put(incoming.getSku(), incoming);
            }
        }

        inventoryRepository.saveAll(existingBySku.values());
        return existingBySku.size();
    }

    // =========================================================================
    // AFTER (REFACTORED): HttpClient InputStream + MappingIterator +
    // Bounded Chunking (2500) + TransactionTemplate + JdbcTemplate.batchUpdate()
    // =========================================================================
    public long syncStreamed(int count, int chunkSize) {
        int effectiveChunkSize = chunkSize > 0 ? chunkSize : DEFAULT_CHUNK_SIZE;
        URI uri = URI.create(feedServiceUrl + "?count=" + count);

        HttpRequest request = HttpRequest.newBuilder(uri)
                .header("Accept", "application/x-ndjson")
                .GET()
                .build();

        try {
            HttpResponse<InputStream> response = httpClient.send(
                    request,
                    HttpResponse.BodyHandlers.ofInputStream()
            );

            if (response.statusCode() >= 400) {
                throw new IllegalStateException("Upstream feed returned HTTP " + response.statusCode());
            }

            long totalProcessed = 0;
            try (InputStream bufferedStream = new BufferedInputStream(response.body(), 131_072);
                 MappingIterator<StockUpdate> iterator = objectMapper.readerFor(StockUpdate.class)
                         .readValues(bufferedStream)) {

                List<StockUpdate> chunk = new ArrayList<>(effectiveChunkSize);
                while (iterator.hasNext()) {
                    chunk.add(iterator.next());

                    if (chunk.size() == effectiveChunkSize) {
                        flushChunkInTransaction(chunk);
                        totalProcessed += chunk.size();
                        chunk = new ArrayList<>(effectiveChunkSize);// Bounded memory: releases 2,500 records for Young-Gen GC
                    }
                }

                if (!chunk.isEmpty()) {
                    flushChunkInTransaction(chunk);
                    totalProcessed += chunk.size();
                    chunk.clear();
                }
            }

            return totalProcessed;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Streaming catalog sync interrupted", e);
        } catch (Exception e) {
            throw new RuntimeException("Streaming catalog sync failed", e);
        }
    }

    private void flushChunkInTransaction(List<StockUpdate> chunk) {
        transactionTemplate.executeWithoutResult(status ->
                jdbcTemplate.batchUpdate(UPSERT_SQL, chunk, chunk.size(), (ps, item) -> {
                    ps.setString(1, item.sku());
                    ps.setString(2, item.name());
                    ps.setString(3, item.brand());
                    ps.setString(4, item.category());
                    ps.setString(5, item.description());
                    long price = item.priceCents();
                    int stock = item.stock();
                    ps.setLong(6, price);
                    ps.setInt(7, stock);
                })
        );
    }

    public long getInventoryCount() {
        return inventoryRepository.count();
    }
}




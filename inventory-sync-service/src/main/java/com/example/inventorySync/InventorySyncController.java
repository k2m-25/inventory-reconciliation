package com.example.inventorySync;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.lang.management.MemoryUsage;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/inventory")
public class InventorySyncController {

    private final InventorySyncService inventorySyncService;

    public InventorySyncController(InventorySyncService inventorySyncService) {
        this.inventorySyncService = inventorySyncService;
    }

    @PostMapping("/sync/naive")
    public ResponseEntity<Map<String, Object>> syncNaive(
            @RequestParam(defaultValue = "1500000") int count) {

        resetPeakHeapStats();
        long startNanos = System.nanoTime();
        long processed = inventorySyncService.syncNaive(count);
        double elapsedSeconds = (System.nanoTime() - startNanos) / 1_000_000_000.0;

        return ResponseEntity.ok(buildTelemetryResponse(
                "NAIVE_RESTCLIENT_JPA_SAVEALL",
                processed,
                count,
                elapsedSeconds
        ));
    }

    @PostMapping("/sync/streamed")
    public ResponseEntity<Map<String, Object>> syncStreamed(
            @RequestParam(defaultValue = "1500000") int count,
            @RequestParam(defaultValue = "2500") int chunkSize) {

        resetPeakHeapStats();
        long startNanos = System.nanoTime();
        long processed = inventorySyncService.syncStreamed(count, chunkSize);
        double elapsedSeconds = (System.nanoTime() - startNanos) / 1_000_000_000.0;

        return ResponseEntity.ok(buildTelemetryResponse(
                "STREAMING_HTTPCLIENT_JDBC_BATCH",
                processed,
                chunkSize,
                elapsedSeconds
        ));
    }

    @GetMapping("/count")
    public ResponseEntity<Map<String, Object>> count() {
        return ResponseEntity.ok(Map.of(
                "totalRows", inventorySyncService.getInventoryCount(),
                "heapTelemetry", captureHeapTelemetry()
        ));
    }

    private Map<String, Object> buildTelemetryResponse(String mode,
                                                       long processedRows,
                                                       int chunkSize,
                                                       double elapsedSeconds) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("mode", mode);
        response.put("processedRows", processedRows);
        response.put("chunkSize", chunkSize);
        response.put("durationSeconds", Math.round(elapsedSeconds * 1000.0) / 1000.0);
        response.put("slaLatencyCompliant", elapsedSeconds < 4.0);
        response.put("heapTelemetry", captureHeapTelemetry());
        return response;
    }

    private Map<String, Object> captureHeapTelemetry() {
        MemoryMXBean memoryBean = ManagementFactory.getMemoryMXBean();
        MemoryUsage heapUsage = memoryBean.getHeapMemoryUsage();

        double usedMb = heapUsage.getUsed() / (1024.0 * 1024.0);
        double committedMb = heapUsage.getCommitted() / (1024.0 * 1024.0);
        double maxMb = heapUsage.getMax() / (1024.0 * 1024.0);

        long peakBytes = ManagementFactory.getMemoryPoolMXBeans().stream()
                .filter(pool -> pool.getType() == MemoryType.HEAP)
                .mapToLong(pool -> pool.getPeakUsage().getUsed())
                .sum();
        double peakMb = peakBytes / (1024.0 * 1024.0);

        Map<String, Object> telemetry = new LinkedHashMap<>();
        telemetry.put("usedHeapMb", Math.round(usedMb * 10.0) / 10.0);
        telemetry.put("peakHeapMb", Math.round(peakMb * 10.0) / 10.0);
        telemetry.put("committedHeapMb", Math.round(committedMb * 10.0) / 10.0);
        telemetry.put("maxHeapMb", Math.round(maxMb * 10.0) / 10.0);
        telemetry.put("slaHeapCompliant", peakMb < 140.0);
        return telemetry;
    }

    private void resetPeakHeapStats() {
        ManagementFactory.getMemoryPoolMXBeans().stream()
                .filter(pool -> pool.getType() == MemoryType.HEAP)
                .forEach(MemoryPoolMXBean::resetPeakUsage);
    }
}


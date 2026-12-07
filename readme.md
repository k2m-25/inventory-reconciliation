Diagnose redesign and verify a memory-constrained Spring boot micro-service that ingests and reconciles a 1.5M row
around 280 MB product catalog feed against an embedded PostgreSQL database under a strict -Xmx192m heat limit and a<4.0
p90 batch ingestion SLA. Using IntelliJ IDEA’s Java Flight Recorder (JFR Profiler), Memory Snapshot tools, and custom
Run Configurations, identify why the navive Spring Data JPA saveAll() + RestClient batch implementation triggers
OutOfMemoryError and GC thrashing, refactor to a bounded streaming/chunked JDBC batch architecture with back pressure,
and prove both memory stability(< 140 MB peak heap) and throughput compliance.

Which actions, techniques in your software, or decisions need multiple years of experience within your domain? Your
recording must show everything you name here, on camera.
Why do they take years of experience, not just that they do?
How would someone without that experience fail, and why wouldn't you?
Anticipated judgment calls*
What are the main phases of your task, and how does each later phase build on what an earlier one produced or found?
Your recording must follow the phases you describe.
Workflow 2 of 4: Rising complexity*
How does the work get more complex as you move through the phases?
Workflow 3 of 4: Constraints and decisions*
Which real constraints (for example a standard, tolerance, regulation, deadline, budget or stakeholder rule) shape your
decisions, and which key decisions do you expect them to affect?

Workflow 4 of 4: Changes to your files*
How will your work materially change your input files?

1. Which actions, techniques in your software, or decisions need multiple years of experience within your domain?

Diagnosing heap retention in IntelliJ’s Java Flight Recorder (JFR) Flame Graph under a strict -Xmx192m cap, replacing
Hibernate’s first-level persistence context with streaming MappingIterator + bounded JdbcTemplate.batchUpdate(), and
turning chunk sizes to balance pressure against a <4.0s throughput SLA.

2. Why do they take years of experience, not just that they do?

Junior developers treat ORMs and HTTP clients as black boxes assuming saveAll() and RestClient handle scale
automatically. Knowing how Hibernate tracks dirty-choking snapshots in StatefulPersistenceContext and how TCP chunked
InputStream backpressure interacts with G1GC requires years of debugging production memory leaks.

3. How would someone without that experience fail, and why wouldn't you?

Without that experience, someone either buffers the 260 MB payload and crashes with OutOfMemoryError, or drops the batch
size to 1 and misses the 4.0s latency SLA due to transaction commit overhead. I use JFR allocation profiling and
conditional debugger breakpoints to isolate retention hotspots and empirically tune the chunk boundary.

5. Workflow 1 of 4: Main phases (and how later phases build on earlier ones)

Configure -Xmx192m VM limits in IntelliJ and reproduce the baseline OutOfMemoryError with the JFR Profiler attached. Use
the JFR Flame Graph and allocation tree to pinpoint Hibernate and HTTP buffering hotspots, then refactor to
InputStream + MappingIterator + JdbcTemplate. Use conditional debugger breakpoints and JFR telemetry to tune chunk sizes
and verify < 140 MB peak heap and <4.0s runtime.

6. Workflow 2 of 4: Rising complexity

It starts with reproducing a deterministic crash on a single-threaded naive endpoint, escalates into reading raw JVM
allocation profiles and decoupling ORM state management, and finishes with multi-variable performance tuning where
fixing memory creates a latency bottleneck that mush be resolved via batch sizing.

7. Workflow 3 of 4: Constraints and decisions

The hard -Xmx192m JVM heap cap and < 4.0s SLA for 1.5M records rule out full-payload deserialization and standard JPA
saveAll(). These constraints force me to stream the HTTP InputStream directly into Jackson’s cursor parser, use
immutable Java records, and commit explicit JDBC batches every 2500 rows.

8. Workflow 4 of 4: Changes to your files

I will create StockUpdate.java and modify InventorySyncService.java, SyncController.java, and PostgressConfig.java to
replace buffered RestClient + JPA saveAll() calls with HttpClient InputStream streaming, Jackson MappingIterator, and
JdbcTemplate.batchUpdate(). Execution will also generate .hpof heap dumps and profiler snapshots proving memory
stability( < 140 MB) and < 4.0s p90 SA compliance.

Judgment Call 1: Selecting the JDBC Chunk Size (chunkSize = 2,500)

Choosing the exact batch boundary between memory safety and commit latency-setting chunkSize too small (size 50) causes
30000 transaction commits that blow past the 4.0s SLA, while setting it too large retains too many StockUpdate objects
in Eden space under -Xmx192m. I will use JFR Flame Graphs and run timings to find the inflection point.

Judgment Call 2: Bypassing JPA/Hibernate for Stateless JdbcTemplate + Java records

Deciding where to drop ORM convenience for raw JDBC throughput, Because this ingestion path is append-only and never
mutates loaded entities, keep Hibernate;s StatefulPersistenceContext only wastes heap on dirty-checking snapshots, so I
will switch to immutable Java record DTOs and JdbcTemplate.batchUpdate().

Judgment Call 3: Transaction Granularity (Per-Chunk vs. Single Global Transaction)

Deciding whether to wrap the entire 1.5M-row stream in one transaction or commit via TransactionTemplate. A single
transaction risks database undo-log bloat and lock contention on failure, whereas per-chunk commits keep database memory
flat while maintaining sub-4-second execution.Deciding where to wrap the entire 1.5M-row stream in one transaction or
commit per 2500 row chunk via TransactionTemplate. A single transaction risks database undo-log bloat and lock
contention on failure, whereas per-chunk commits keep database memory flat while maintaining sub-4-second execution.

Input Files (Existing Repo Baseline Before Refactoring)

* catalog-feed-service/ (Upstream Producer — Port 8081)
    * pom.xml, application.properties, CatalogFeedApplication.java, FeedController.java (Unchanged during task; serves
      the 1.5M-row / ~280 MB NDJSON stream).
* inventory-sync-service/ (Target Microservice — Port 8082)
    * pom.xml — Existing Maven configuration with Spring Web, Spring Data JPA, PostgreSQL driver, and Embedded
      PostgreSQL (io.zonky.test:embedded-postgres).
    * src/main/resources/application.properties — Baseline datasource, Hibernate (ddl-auto=create), and feed.service.url
      properties.
    * src/main/java/com/example/sync/config/PostgresConfig.java — Embedded PostgreSQL startup configuration.
    * src/main/java/com/example/sync/model/InventoryItem.java — Baseline JPA @Entity class.
    * src/main/java/com/example/sync/repository/InventoryRepository.java — Baseline JpaRepository using saveAll().
    * src/main/java/com/example/sync/service/InventorySyncService.java — Primary input file to refactor (initially
      contains the naive RestClient full-body buffering + repository.saveAll() implementation).
    * src/main/java/com/example/sync/controller/SyncController.java — Input controller exposing the baseline sync and
      /count endpoints.
* .idea/runConfigurations/
    * InventorySyncApplication.run.xml — Run configuration enforcing the hard -Xms192m -Xmx192m -XX:+UseG1GC -XX:
      +HeapDumpOnOutOfMemoryError constraint.

Input files (Existing Repo Baseline Before Refactoring)
Catalog-feed-service (Upstream Producer)
Pom.xml,
application.properties
CatalogFeedServiceApplication.java
CalatogFeedController.java

Inventory-sync-service (Target Microservice)
pom.xml - Existing Maven configuration with Spring Web. Spring Data JPA, PostgreSQL driver, and Embedded PostgreSQL.
application.properties - Baseline Datasource, Hibernate and feed.service.url and spring properties.
PostgressConfig.java - Embedded PostgreSQL startup configuration.
InventoryItem.java - Baseline JPA @Entity class.
InventoryRepository.java - Baseline JPARepository using saveAll().
InventorySyncService.java - Primary Input file to refactor (Initially contains the navie RestClient full-body
buffering + repository.savaeAll() implementation ).
InventorySyncController.java- Input controller exposing the baseline sync and count endpoints.

Output Files: (Modified Code, Profiler Snapshots & Verification Artifacts)

Inventory-sync-service (Target Microservice)
StockUpdate.java - Java record replacing mutable JPA entities during stream deserialization.
InventorySyncService.java - Refactored from RestClient + saveAll() to HttpClient InputStream streaming, Jackson
MappingIterator, bounded, bounded chunking (size =2500), and TransactionTemplate + JdbcTemplate.batchUpdate().
InventorySyncController.java- Updated to expose parameterized streaming injection and return runtime/heap, telemetry.
PostgressConfig.java - Updated JDBC url with ? reWrite batch insert = true to meet the <4.0s p90 batch ingestion SLA.
Headlamp generated to see the telemetry.

https://github.com/k2m-25/inventory-reconciliation



Command: 

curl -X POST 'http://localhost:8082/api/inventory/sync/naive?count=1000'

curl --fail-with-body --show-error \
-X POST 'http://localhost:8082/api/inventory/sync/naive?count=150000000&chunkSize=2500'
curl --fail-with-body --show-error \
'http://localhost:8082/api/inventory/count'


curl -X POST 'http://localhost:8082/api/inventory/sync/streamed?count=1000&chunkSize=2500'

curl 'http://localhost:8082/api/inventory/count'


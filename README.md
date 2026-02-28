# ORM Performance & JVM Memory Analysis

A Spring Boot project demonstrating **N+1 query problems**, **JVM heap memory issues**, **GC pressure**, and **production-ready solutions** using batched processing.

## Interview Context

This project was created to understand and demonstrate performance issues we faced in production (EKS/K8s environment):

- **Problem**: Order processing service was experiencing memory spikes, frequent GC pauses, and occasional OOM errors
- **Root Cause**: N+1 queries loading unbounded data into JVM heap, causing GC thrashing
- **Solution**: Batched processing with pagination, flush/clear pattern, and IN-clause optimization

---

## Quick Start

### Prerequisites
- Java 17+
- PostgreSQL database
- Docker (optional, for PostgreSQL)

### Database Setup

```bash
# Using Docker
docker run -d \
  --name orm-postgres \
  -e POSTGRES_DB=orm_lab \
  -e POSTGRES_USER=orm_user \
  -e POSTGRES_PASSWORD=password \
  -p 5432:5432 \
  postgres:15
```

### Running the Application

```bash
# With JVM flags for JConsole monitoring
./gradlew bootRun

# Or run JAR with custom flags
./gradlew build
java -Xms256m -Xmx512m -XX:+UseG1GC \
  -Dcom.sun.management.jmxremote \
  -Dcom.sun.management.jmxremote.port=9010 \
  -Dcom.sun.management.jmxremote.authenticate=false \
  -Dcom.sun.management.jmxremote.ssl=false \
  -jar build/libs/orm-performance-0.0.1-SNAPSHOT.jar
```

---

## JConsole Setup (Critical for Demo)

### Step 1: Launch JConsole
```bash
jconsole localhost:9010
```

### Step 2: What to Monitor

| Tab | What to Look For |
|-----|------------------|
| **Memory** | Heap usage graph - watch for spikes vs flat lines |
| **Memory Pools** | Eden Space, Survivor, Old Gen - where objects live |
| **VM Summary** | GC count and time - higher = more pressure |

### Step 3: Demo Flow

1. Open JConsole, connect to application
2. Call `GET /benchmark/status` - baseline
3. Call `GET /benchmark/naive` - **WATCH THE MEMORY SPIKE**
4. Call `POST /benchmark/reset` - reset data
5. Call `GET /benchmark/batched` - **NOTICE THE FLAT MEMORY**
6. Compare the GC counts between runs

---

## API Endpoints

| Endpoint | Method | Description |
|----------|--------|-------------|
| `/benchmark/status` | GET | Current JVM status and order counts |
| `/benchmark/reset` | POST | Reset all orders to NEW status |
| `/benchmark/naive` | GET | Run N+1 query strategy (BAD) |
| `/benchmark/batched` | GET | Run batched strategy (GOOD) |
| `/benchmark/join-fetch` | GET | Run JOIN FETCH strategy |
| `/benchmark/optimized` | GET | Run optimized batch+IN strategy (BEST) |
| `/benchmark/compare` | GET | Compare strategies side-by-side |
| `/benchmark/force-gc` | POST | Force garbage collection |

---

## The Problem: N+1 Query

### What Happens

```java
// This looks innocent...
List<Order> orders = repository.findAll();  // 1 query

for (Order order : orders) {
    order.getItems().size();  // +1 query PER ORDER!
}
// Total: 1 + 10,000 = 10,001 queries!
```

### JVM Impact

```
┌─────────────────────────────────────────────────────────────┐
│  N+1 Query Memory Pattern (NAIVE)                           │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│  Heap     ▲                                                 │
│  Usage    │                    ╱╲                           │
│           │               ╱╲  ╱  ╲   OOM!                   │
│           │          ╱╲  ╱  ╲╱    ╲ ↗                       │
│           │     ╱╲  ╱  ╲╱                                   │
│           │╱╲  ╱  ╲╱                                        │
│           └──────────────────────────────────────▶ Time     │
│                                                             │
│  • Objects accumulate (no clear())                          │
│  • Eden fills → Minor GC → Survivor → Old Gen               │
│  • Long transaction = premature promotion                   │
│  • Eventually Full GC / OOM                                 │
└─────────────────────────────────────────────────────────────┘
```

---

## The Solution: Batched Processing

### Implementation

```java
do {
    // Fetch in batches
    Page<Order> result = repository.findAll(PageRequest.of(page, 500));
    
    for (Order order : result.getContent()) {
        order.getItems().size();
        order.setStatus("PROCESSED");
    }
    
    entityManager.flush();   // Write to DB
    entityManager.clear();   // Release from memory ← KEY!
    
    page++;
} while (result.hasNext());
```

### JVM Impact

```
┌─────────────────────────────────────────────────────────────┐
│  Batched Processing Memory Pattern (OPTIMIZED)              │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│  Heap     ▲                                                 │
│  Usage    │                                                 │
│           │  ╱╲  ╱╲  ╱╲  ╱╲  ╱╲  ╱╲  ╱╲  ╱╲  Stable!       │
│           │ ╱  ╲╱  ╲╱  ╲╱  ╲╱  ╲╱  ╲╱  ╲╱  ╲               │
│           │╱                                                │
│           └──────────────────────────────────────▶ Time     │
│                                                             │
│  • Sawtooth pattern = healthy GC                            │
│  • Objects collected in Minor GC (short-lived)              │
│  • Old Gen stays flat (no premature promotion)              │
│  • Predictable, bounded memory usage                        │
└─────────────────────────────────────────────────────────────┘
```

---

## Interview Talking Points

### 1. What was the problem?

> "In our EKS production environment, the order processing job was experiencing intermittent OOM errors and high GC pause times (500ms+). The service would slow down over time and eventually crash."

### 2. How did you identify it?

> "I used JConsole and GC logs to analyze the memory pattern. I saw:
> - Heap usage climbing continuously (not returning to baseline)
> - Old Gen filling up (premature promotion)
> - Frequent Full GC events
> - Query logs showed 40K+ queries for what should be 1 operation"

### 3. What was the root cause?

> "Two issues:
> 1. **N+1 Query**: Loading lazy collections in a loop caused 1+N database queries
> 2. **Unbounded Loading**: All entities stayed in Persistence Context for the entire transaction, never eligible for GC"

### 4. How did you fix it?

> "Implemented batched processing:
> 1. **Pagination**: Process 500 records at a time
> 2. **flush() + clear()**: Release entities from persistence context after each batch
> 3. **IN clause optimization**: Batch load related entities with single query
> 
> Results:
> - Queries: 40,001 → 160 (250x reduction)
> - Memory: 2GB spike → stable 300MB
> - GC pauses: 500ms → <10ms
> - Processing time: 5 min → 30 sec"

### 5. How did AI help?

> "I used AI to:
> - Generate the benchmarking framework to measure GC metrics
> - Understand JVM memory pool concepts (Eden, Survivor, Old Gen)
> - Implement the optimized IN-clause batch loading pattern
> - Create comprehensive documentation for the team"

---

## Key Concepts

### JVM Memory Generations

| Generation | Purpose | GC Type |
|------------|---------|---------|
| **Eden** | New objects allocated here | Minor GC (fast) |
| **Survivor** | Objects that survived 1+ Minor GC | Minor GC |
| **Old Gen** | Long-lived objects | Full GC (slow, STW) |

### Premature Promotion

When short-lived objects (like Order entities during processing) survive multiple Minor GCs because they're still referenced by a long-running transaction, they get promoted to Old Gen. This fills Old Gen unnecessarily and triggers expensive Full GCs.

### GC Thrashing

When the JVM spends more time collecting garbage than running application code. Symptoms:
- High CPU usage
- Application becomes unresponsive
- `GC overhead limit exceeded` error

---

## Metrics Explained

| Metric | Good Value | Bad Sign |
|--------|------------|----------|
| **GC Count Delta** | Low (0-5) | High (50+) indicates allocation pressure |
| **GC Time Delta** | <100ms | >500ms indicates STW pauses |
| **Memory Delta** | Stable or returns to baseline | Continuously increasing |
| **GC Overhead %** | <5% | >20% indicates GC thrashing |

---

## Configuration

```yaml
# application.yaml
app:
  data:
    order-count: 10000      # Number of orders to generate
    items-per-order: 25      # Items per order

spring:
  jpa:
    properties:
      hibernate:
        jdbc:
          batch_size: 50     # Hibernate batch insert size
        generate_statistics: true  # Enable query statistics
```

---

## Project Structure

```
src/main/java/com/prince/orm_performance/
├── benchmark/
│   ├── BenchmarkService.java      # Runs strategies, captures metrics
│   └── ExecutionMetrics.java      # Comprehensive metrics DTO
├── controller/
│   └── BenchmarkController.java   # REST API endpoints
├── entity/
│   ├── Order.java                 # Parent entity
│   └── OrderItem.java             # Child entity (1:N)
├── reprocessing/
│   ├── ReprocessingStrategy.java  # Strategy interface
│   ├── NaiveStrategy.java         # BAD: N+1 + full graph
│   ├── BatchedStrategy.java       # GOOD: Pagination + clear
│   ├── JoinFetchStrategy.java     # OK: Single query, high memory
│   └── OptimizedBatchStrategy.java # BEST: Batch + IN clause
├── repository/
│   └── OrderRepository.java       # JPA repository with queries
└── util/
    └── JvmMemoryUtil.java         # JVM metrics collection
```

---

## Further Reading

- [Hibernate N+1 Problem](https://vladmihalcea.com/n-plus-1-query-problem/)
- [JVM Garbage Collection Tuning](https://docs.oracle.com/en/java/javase/17/gctuning/)
- [Spring Data JPA Pagination](https://docs.spring.io/spring-data/jpa/docs/current/reference/html/#repositories.special-parameters)
- [EntityManager flush vs clear](https://thorben-janssen.com/5-ways-to-initialize-lazy-relations-and-when-to-use-them/)

---

## License

MIT License - Created for learning and interview demonstration purposes.

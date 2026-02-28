# Interview Quick Reference Card

## Demo Flow (5-10 minutes)

### 1. Start Application + JConsole
```bash
# Terminal 1: Start app
./gradlew bootRun

# Terminal 2: Connect JConsole
jconsole localhost:9010
```

### 2. Check Status
```bash
curl http://localhost:8081/benchmark/status
```
Expected: Shows ~10,000 orders with "NEW" status

### 3. Run NAIVE Strategy (Show the Problem)
**Before running:** Point to JConsole Memory tab

```bash
curl http://localhost:8081/benchmark/naive
```

**Point out in JConsole:**
- Memory spiking up continuously
- GC count increasing rapidly
- Eden space filling fast

### 4. Reset & Run BATCHED Strategy (Show the Fix)
```bash
curl -X POST http://localhost:8081/benchmark/reset
curl http://localhost:8081/benchmark/batched
```

**Point out in JConsole:**
- Memory stays flat (sawtooth pattern)
- GC count lower
- Controlled, predictable behavior

### 5. Show the Code
Open these files to explain:
- `NaiveStrategy.java` - The problem
- `BatchedStrategy.java` - The solution (flush + clear)
- `OptimizedBatchStrategy.java` - Production version

---

## Key Numbers to Remember

| Metric | NAIVE | BATCHED | OPTIMIZED |
|--------|-------|---------|-----------|
| Queries | 10,001 (N+1) | ~10,000 | ~160 |
| Memory Spike | High (500MB+) | Controlled | Controlled |
| GC Events | Many | Few | Minimal |

---

## When Asked "How did AI help?"

> "I used AI to help me:
> 1. **Understand JVM internals** - Eden, Survivor, Old Gen concepts
> 2. **Build benchmarking framework** - Capture GC metrics programmatically
> 3. **Implement optimized patterns** - IN-clause batch loading
> 4. **Document for the team** - Created comprehensive README"

---

## Key Vocabulary

| Term | Explanation |
|------|-------------|
| **N+1 Problem** | 1 query for parent + N queries for children |
| **Persistence Context** | Hibernate's first-level cache, holds managed entities |
| **flush()** | Writes pending changes to DB |
| **clear()** | Removes all entities from persistence context |
| **Eden Space** | Where new objects are allocated |
| **Minor GC** | Young generation collection (fast) |
| **Full GC** | Entire heap collection (slow, STW) |
| **Premature Promotion** | Short-lived objects moved to Old Gen too early |
| **GC Thrashing** | JVM spending more time in GC than running app |

---

## Common Interview Questions

### Q: What was the business impact?
> "Order processing was failing during peak hours. Customers couldn't see their order status updates for 5+ minutes."

### Q: Why not just add more memory?
> "Adding memory is a band-aid. The real problem was unbounded queries loading entire tables. Even with 16GB heap, we'd eventually OOM with enough data."

### Q: How did you measure improvement?
> "Created this benchmark framework to capture:
> - Query count (from Hibernate statistics)
> - Memory usage (via JVM MXBeans)
> - GC counts and time
> - Processing throughput"

### Q: What would you do differently?
> "Would have added monitoring earlier. We only discovered this during a production incident. Now we have metrics dashboards showing query counts and GC patterns."

---

## Endpoints Quick Reference

```bash
# Status
curl http://localhost:8081/benchmark/status

# Reset data
curl -X POST http://localhost:8081/benchmark/reset

# Run strategies
curl http://localhost:8081/benchmark/naive
curl http://localhost:8081/benchmark/batched
curl http://localhost:8081/benchmark/join-fetch
curl http://localhost:8081/benchmark/optimized

# Compare all
curl http://localhost:8081/benchmark/compare

# Force GC
curl -X POST http://localhost:8081/benchmark/force-gc

# Actuator metrics
curl http://localhost:8081/actuator/health
curl http://localhost:8081/actuator/metrics/jvm.memory.used
```

---

## If You Get Stuck

1. **App won't start?** Check PostgreSQL is running on port 5432
2. **JConsole won't connect?** Use `localhost:9010`, not the app port
3. **No data?** App generates 10K orders on first startup
4. **OOM during naive?** Expected with small heap - that's the point!

Good luck with your interview! 🎯

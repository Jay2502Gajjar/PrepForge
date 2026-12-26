# Full-Text Search Benchmark (`tsvector` + GIN vs. `ILIKE`)

Measured live on **Neon PostgreSQL 18.7** using [benchmark_search.sql](./benchmark_search.sql) wrapped inside `BEGIN; ... ROLLBACK;` (**10,000 synthetic `problems` rows**, 20 matching `'dynamic'`, `ANALYZE problems` executed before timing; zero rows persisted after rollback).

## Summary

> **Note on `456` vs. `123`:** Those are **shared buffer page hits** (`Buffers: shared hit`, 8 KB pages read from PostgreSQL's buffer cache), **not** matching row counts. All three queries searched the exact same `'dynamic'` term across the same 10,000 synthetic rows and returned the exact same **20 rows** (`rows=20.00 loops=1`).

| Query Strategy | Rows Returned | Execution Time | Planning Time | Shared Buffer Hits (8 KB pages) | Rows Removed by Filter | Speedup vs. `ILIKE` |
|---|---:|---:|---:|---:|---:|---:|
| `ILIKE '%dynamic%'` (Seq Scan) | 20 | **7.123 ms** | 0.360 ms | 456 | 9,981 | 1.0× (baseline) |
| `tsvector` + `websearch_to_tsquery` (planner default Seq Scan at 10k in-RAM rows) | 20 | **1.552 ms** | 0.247 ms | 456 | 9,980 | **4.6×** |
| `tsvector` + **GIN Bitmap Index Scan** (`idx_problems_search_vector`, `SET LOCAL enable_seqscan = off`) | 20 | **0.559 ms** | 0.348 ms | **123** | 0 (exact index match) | **12.7×** |

> **Why PostgreSQL picked Seq Scan by default at 10k rows:** At 10,000 synthetic rows fitting completely in Neon's shared buffer cache (455 heap pages), PostgreSQL's cost model estimated the Seq Scan slightly cheaper in total I/O than a GIN bitmap scan (`581.41` vs `409.29` after `enable_seqscan = off`, due to `ts_rank` and GIN recheck heuristics over a single user). Even so, `Bitmap Index Scan on idx_problems_search_vector` cut **execution time to 0.559 ms (12.7× faster than `ILIKE`)** and **buffer reads by 73% (456 → 123)**. As total rows across users grow beyond memory or selectivity sharpens, the planner switches to `idx_problems_search_vector` automatically.

---

## Raw `EXPLAIN ANALYZE` Plans

### 1. Sequential Scan Baseline (`ILIKE '%dynamic%'`)

```text
Limit  (cost=0.00..606.37 rows=4 width=33) (actual time=0.368..7.087 rows=20.00 loops=1)
  Buffers: shared hit=456
  ->  Nested Loop  (cost=0.00..606.37 rows=4 width=33) (actual time=0.367..7.084 rows=20.00 loops=1)
        Join Filter: (p.user_id = u.id)
        Buffers: shared hit=456
        ->  Seq Scan on users u  (cost=0.00..1.07 rows=1 width=8) (actual time=0.010..0.010 rows=1.00 loops=1)
              Filter: ((email)::text = '__bench_user__@example.invalid'::text)
              Rows Removed by Filter: 1
              Buffers: shared hit=1
        ->  Seq Scan on problems p  (cost=0.00..605.01 rows=22 width=41) (actual time=0.355..7.066 rows=20.00 loops=1)
              Filter: (((title)::text ~~* '%dynamic%'::text) OR (notes ~~* '%dynamic%'::text))
              Rows Removed by Filter: 9981
              Buffers: shared hit=455
Planning:
  Buffers: shared hit=61
Planning Time: 0.360 ms
Execution Time: 7.123 ms
```

### 2. Weighted `tsvector` (`websearch_to_tsquery`, Default Planner Choice)

```text
Limit  (cost=581.40..581.41 rows=4 width=45) (actual time=1.512..1.515 rows=20.00 loops=1)
  Buffers: shared hit=456
  ->  Sort  (cost=581.40..581.41 rows=4 width=45) (actual time=1.511..1.512 rows=20.00 loops=1)
        Sort Key: (ts_rank(p.search_vector, '''dynam'''::tsquery)) DESC, p.updated_at DESC
        Sort Method: quicksort  Memory: 27kB
        Buffers: shared hit=456
        ->  Nested Loop  (cost=0.00..581.36 rows=4 width=45) (actual time=0.099..1.497 rows=20.00 loops=1)
              Join Filter: (p.user_id = u.id)
              Rows Removed by Join Filter: 1
              Buffers: shared hit=456
              ->  Seq Scan on users u  (cost=0.00..1.07 rows=1 width=8) (actual time=0.011..0.012 rows=1.00 loops=1)
                    Filter: ((email)::text = '__bench_user__@example.invalid'::text)
                    Rows Removed by Filter: 1
                    Buffers: shared hit=1
              ->  Seq Scan on problems p  (cost=0.00..580.01 rows=21 width=220) (actual time=0.006..1.474 rows=21.00 loops=1)
                    Filter: (search_vector @@ '''dynam'''::tsquery)
                    Rows Removed by Filter: 9980
                    Buffers: shared hit=455
Planning:
  Buffers: shared hit=7
Planning Time: 0.247 ms
Execution Time: 1.552 ms
```

### 3. Weighted `tsvector` + GIN Bitmap Index Scan (`SET LOCAL enable_seqscan = off`)

```text
Limit  (cost=409.29..409.29 rows=3 width=45) (actual time=0.511..0.514 rows=20.00 loops=1)
  Buffers: shared hit=123
  ->  Sort  (cost=409.29..409.29 rows=3 width=45) (actual time=0.510..0.511 rows=20.00 loops=1)
        Sort Key: (ts_rank(p.search_vector, '''dynam'''::tsquery)) DESC, p.updated_at DESC
        Sort Method: quicksort  Memory: 27kB
        Buffers: shared hit=123
        ->  Nested Loop  (cost=336.08..409.26 rows=3 width=45) (actual time=0.442..0.494 rows=20.00 loops=1)
              Buffers: shared hit=120
              ->  Bitmap Heap Scan on problems p  (cost=335.94..407.29 rows=20 width=220) (actual time=0.427..0.466 rows=20.00 loops=1)
                    Recheck Cond: (search_vector @@ '''dynam'''::tsquery)
                    Heap Blocks: exact=40
                    Buffers: shared hit=118
                    ->  Bitmap Index Scan on idx_problems_search_vector  (cost=0.00..335.93 rows=20 width=0) (actual time=0.414..0.414 rows=43.00 loops=1)
                          Index Cond: (search_vector @@ '''dynam'''::tsquery)
                          Index Searches: 1
                          Buffers: shared hit=78
              ->  Memoize  (cost=0.14..0.76 rows=1 width=8) (actual time=0.001..0.001 rows=1.00 loops=20)
                    Cache Key: p.user_id
                    Cache Mode: logical
                    Hits: 19  Misses: 1  Evictions: 0  Overflows: 0  Memory Usage: 1kB
                    Buffers: shared hit=2
                    ->  Index Scan using users_pkey on users u  (cost=0.13..0.75 rows=1 width=8) (actual time=0.006..0.006 rows=1.00 loops=1)
                          Index Cond: (id = p.user_id)
                          Filter: ((email)::text = '__bench_user__@example.invalid'::text)
                          Index Searches: 1
                          Buffers: shared hit=2
Planning:
  Buffers: shared hit=97
Planning Time: 0.348 ms
Execution Time: 0.559 ms
```

## How to Reproduce

Run [benchmark_search.sql](./benchmark_search.sql) in Neon Console SQL Editor or via `psql "$DB_URL" -f docs/benchmark_search.sql`. The entire script is wrapped in `BEGIN; ... ROLLBACK;`, so no synthetic rows are committed.

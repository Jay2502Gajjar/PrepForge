-- Repeatable Full-Text Search Benchmark (safe to run against Neon: wrapped in BEGIN ... ROLLBACK)
BEGIN;

INSERT INTO users (username, email, password_hash, created_at, updated_at)
VALUES ('__bench_user__', '__bench_user__@example.invalid', 'bench-not-a-login-hash', now(), now())
RETURNING id;

WITH bench_user AS (
    SELECT id FROM users WHERE email = '__bench_user__@example.invalid'
)
INSERT INTO problems (user_id, leetcode_number, title, difficulty, status, notes, created_at, updated_at)
SELECT
    u.id,
    g,
    CASE
        WHEN g % 500 = 0 THEN 'Dynamic Programming Optimization #' || g
        WHEN g % 5 = 0 THEN 'Graph Traversal BFS #' || g
        WHEN g % 3 = 0 THEN 'Sliding Window Subarray #' || g
        ELSE 'Array Prefix Sum #' || g
    END,
    CASE WHEN g % 3 = 0 THEN 'EASY' WHEN g % 3 = 1 THEN 'MEDIUM' ELSE 'HARD' END,
    CASE WHEN g % 4 = 0 THEN 'SOLVED' WHEN g % 4 = 1 THEN 'REVISION' ELSE 'UNSOLVED' END,
    CASE
        WHEN g % 500 = 0 THEN 'Bottom-up dynamic programming recurrence with memoization'
        ELSE 'Standard interview practice problem notes for synthetic row ' || g
    END,
    now(),
    now()
FROM generate_series(1, 10000) AS g
CROSS JOIN bench_user u;

ANALYZE problems;

-- 1. Sequential scan baseline (ILIKE substring match cannot use the GIN tsvector index)
EXPLAIN ANALYZE
SELECT p.id, p.title
FROM problems p
JOIN users u ON u.id = p.user_id
WHERE u.email = '__bench_user__@example.invalid'
  AND (p.title ILIKE '%dynamic%' OR p.notes ILIKE '%dynamic%')
LIMIT 20;

-- 2. Weighted tsvector + GIN index bitmap scan
EXPLAIN ANALYZE
SELECT p.id, p.title, ts_rank(p.search_vector, websearch_to_tsquery('english', 'dynamic')) AS rank
FROM problems p
JOIN users u ON u.id = p.user_id
WHERE u.email = '__bench_user__@example.invalid'
  AND p.search_vector @@ websearch_to_tsquery('english', 'dynamic')
ORDER BY rank DESC, p.updated_at DESC
LIMIT 20;

ROLLBACK;

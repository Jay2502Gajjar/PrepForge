ALTER TABLE problems
    ADD COLUMN search_vector TSVECTOR;

CREATE OR REPLACE FUNCTION compute_problem_search_vector(
    p_problem_id BIGINT,
    p_title VARCHAR,
    p_leetcode_number INTEGER,
    p_notes TEXT
)
RETURNS TSVECTOR AS $$
DECLARE
    v_topics TEXT;
    v_solutions TEXT;
BEGIN
    SELECT COALESCE(string_agg(pt.topic, ' '), '')
    INTO v_topics
    FROM problem_topics pt
    WHERE pt.problem_id = p_problem_id;

    SELECT COALESCE(string_agg(
        concat_ws(' ', s.title, s.language, s.explanation), ' '
    ), '')
    INTO v_solutions
    FROM solutions s
    WHERE s.problem_id = p_problem_id;

    RETURN
        setweight(to_tsvector('english', coalesce(p_title, '') || ' ' || coalesce(p_leetcode_number::text, '')), 'A') ||
        setweight(to_tsvector('english', v_topics), 'B') ||
        setweight(to_tsvector('english', coalesce(p_notes, '') || ' ' || v_solutions), 'C');
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION refresh_problem_search_vector(target_problem_id BIGINT)
RETURNS VOID AS $$
BEGIN
    UPDATE problems p
    SET search_vector = compute_problem_search_vector(p.id, p.title, p.leetcode_number, p.notes)
    WHERE p.id = target_problem_id;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION trg_problems_search_vector()
RETURNS TRIGGER AS $$
BEGIN
    NEW.search_vector := compute_problem_search_vector(NEW.id, NEW.title, NEW.leetcode_number, NEW.notes);
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER problems_search_vector_trigger
BEFORE INSERT OR UPDATE OF title, leetcode_number, notes ON problems
FOR EACH ROW
EXECUTE FUNCTION trg_problems_search_vector();

CREATE OR REPLACE FUNCTION trg_related_search_vector()
RETURNS TRIGGER AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        PERFORM refresh_problem_search_vector(OLD.problem_id);
        RETURN OLD;
    ELSIF TG_OP = 'UPDATE' AND NEW.problem_id IS DISTINCT FROM OLD.problem_id THEN
        PERFORM refresh_problem_search_vector(OLD.problem_id);
        PERFORM refresh_problem_search_vector(NEW.problem_id);
        RETURN NEW;
    ELSE
        PERFORM refresh_problem_search_vector(NEW.problem_id);
        RETURN NEW;
    END IF;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER problem_topics_search_vector_trigger
AFTER INSERT OR UPDATE OR DELETE ON problem_topics
FOR EACH ROW
EXECUTE FUNCTION trg_related_search_vector();

CREATE TRIGGER solutions_search_vector_trigger
AFTER INSERT OR UPDATE OF title, language, explanation, problem_id OR DELETE ON solutions
FOR EACH ROW
EXECUTE FUNCTION trg_related_search_vector();

-- Backfill any existing rows
UPDATE problems p
SET search_vector = compute_problem_search_vector(p.id, p.title, p.leetcode_number, p.notes);

CREATE INDEX idx_problems_search_vector ON problems USING GIN (search_vector);

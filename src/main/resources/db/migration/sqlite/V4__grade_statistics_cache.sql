-- V4: single-row cache of the student count and average grade, maintained by triggers,
-- so the GUI can show the average without scanning the table.

CREATE TABLE IF NOT EXISTS grade_stats (
    id           INTEGER PRIMARY KEY CHECK (id = 1),
    studentCount INTEGER NOT NULL DEFAULT 0,
    averageGrade REAL,
    minGrade     REAL,
    maxGrade     REAL,
    updatedAt    TEXT
);

INSERT INTO grade_stats (id, studentCount, averageGrade, minGrade, maxGrade, updatedAt)
SELECT 1, COUNT(*), AVG(grade), MIN(grade), MAX(grade), CURRENT_TIMESTAMP FROM students;

CREATE TRIGGER IF NOT EXISTS trg_stats_after_insert
AFTER INSERT ON students
BEGIN
    UPDATE grade_stats
       SET studentCount = (SELECT COUNT(*) FROM students),
           averageGrade = (SELECT AVG(grade) FROM students),
           minGrade     = (SELECT MIN(grade) FROM students),
           maxGrade     = (SELECT MAX(grade) FROM students),
           updatedAt    = CURRENT_TIMESTAMP
     WHERE id = 1;
END;

CREATE TRIGGER IF NOT EXISTS trg_stats_after_update
AFTER UPDATE OF grade ON students
BEGIN
    UPDATE grade_stats
       SET averageGrade = (SELECT AVG(grade) FROM students),
           minGrade     = (SELECT MIN(grade) FROM students),
           maxGrade     = (SELECT MAX(grade) FROM students),
           updatedAt    = CURRENT_TIMESTAMP
     WHERE id = 1;
END;

CREATE TRIGGER IF NOT EXISTS trg_stats_after_delete
AFTER DELETE ON students
BEGIN
    UPDATE grade_stats
       SET studentCount = (SELECT COUNT(*) FROM students),
           averageGrade = (SELECT AVG(grade) FROM students),
           minGrade     = (SELECT MIN(grade) FROM students),
           maxGrade     = (SELECT MAX(grade) FROM students),
           updatedAt    = CURRENT_TIMESTAMP
     WHERE id = 1;
END;

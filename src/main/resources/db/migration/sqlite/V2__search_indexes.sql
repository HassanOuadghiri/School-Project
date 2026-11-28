-- V2: indexes for frequently searched / sorted columns.
-- studentID is the PRIMARY KEY and therefore already indexed (sqlite_autoindex_students_1).

CREATE INDEX IF NOT EXISTS idx_students_name ON students (name COLLATE NOCASE);
CREATE INDEX IF NOT EXISTS idx_students_grade ON students (grade);
CREATE INDEX IF NOT EXISTS idx_students_enrollment_date ON students (enrollmentDate);
-- Speeds up "which students take course X" (the PK covers lookups by studentID).
CREATE INDEX IF NOT EXISTS idx_enrollments_course ON enrollments (courseCode);

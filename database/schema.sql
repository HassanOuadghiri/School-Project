-- ============================================================================
-- Student Management System - complete SQLite schema (migrations V1-V4 combined)
--
-- The application creates and upgrades the schema automatically at start-up
-- (com.sms.repository.SchemaMigrator). Use this script only to build a database
-- by hand, e.g.:
--     sqlite3 my.db < database/schema.sql
--     sqlite3 my.db < database/sample-data.sql
-- ============================================================================

PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS schema_version (
    version     INTEGER PRIMARY KEY,
    description TEXT NOT NULL,
    appliedAt   TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- ======================================================================
-- V1__initial_schema.sql
-- ======================================================================
-- V1: core tables (students, courses, enrollments junction table)

CREATE TABLE IF NOT EXISTS students (
    studentID      TEXT PRIMARY KEY,
    name           TEXT NOT NULL,
    age            INTEGER CHECK (age >= 18 AND age <= 100),
    grade          REAL CHECK (grade >= 0.0 AND grade <= 100.0),
    enrollmentDate DATE
);

CREATE TABLE IF NOT EXISTS courses (
    courseCode TEXT PRIMARY KEY,
    courseName TEXT,
    credits    INTEGER CHECK (credits >= 1 AND credits <= 30)
);

-- Many-to-many: a student takes many courses, a course has many students.
CREATE TABLE IF NOT EXISTS enrollments (
    studentID       TEXT NOT NULL REFERENCES students (studentID) ON DELETE CASCADE,
    courseCode      TEXT NOT NULL REFERENCES courses (courseCode) ON DELETE CASCADE,
    enrollmentGrade REAL CHECK (enrollmentGrade IS NULL OR (enrollmentGrade >= 0.0 AND enrollmentGrade <= 100.0)),
    PRIMARY KEY (studentID, courseCode)
);

-- ======================================================================
-- V2__search_indexes.sql
-- ======================================================================
-- V2: indexes for frequently searched / sorted columns.
-- studentID is the PRIMARY KEY and therefore already indexed (sqlite_autoindex_students_1).

CREATE INDEX IF NOT EXISTS idx_students_name ON students (name COLLATE NOCASE);
CREATE INDEX IF NOT EXISTS idx_students_grade ON students (grade);
CREATE INDEX IF NOT EXISTS idx_students_enrollment_date ON students (enrollmentDate);
-- Speeds up "which students take course X" (the PK covers lookups by studentID).
CREATE INDEX IF NOT EXISTS idx_enrollments_course ON enrollments (courseCode);

-- ======================================================================
-- V3__versioning_and_history.sql
-- ======================================================================
-- V3: optimistic locking + audit trail. Existing rows are kept (columns are added, not recreated).

ALTER TABLE students ADD COLUMN version INTEGER NOT NULL DEFAULT 1;
ALTER TABLE students ADD COLUMN updatedAt TEXT;

-- Every previous state of a student. No foreign key on purpose: history survives deletion.
CREATE TABLE IF NOT EXISTS student_history (
    historyID      INTEGER PRIMARY KEY AUTOINCREMENT,
    studentID      TEXT NOT NULL,
    name           TEXT,
    age            INTEGER,
    grade          REAL,
    enrollmentDate DATE,
    version        INTEGER,
    changeType     TEXT NOT NULL CHECK (changeType IN ('UPDATE', 'DELETE')),
    changedAt      TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_history_student ON student_history (studentID);

-- Trigger: archive the old row whenever a student is updated.
CREATE TRIGGER IF NOT EXISTS trg_students_archive_update
AFTER UPDATE ON students
FOR EACH ROW
BEGIN
    INSERT INTO student_history (studentID, name, age, grade, enrollmentDate, version, changeType)
    VALUES (OLD.studentID, OLD.name, OLD.age, OLD.grade, OLD.enrollmentDate, OLD.version, 'UPDATE');
END;

-- Trigger: archive the last state when a student is deleted.
CREATE TRIGGER IF NOT EXISTS trg_students_archive_delete
AFTER DELETE ON students
FOR EACH ROW
BEGIN
    INSERT INTO student_history (studentID, name, age, grade, enrollmentDate, version, changeType)
    VALUES (OLD.studentID, OLD.name, OLD.age, OLD.grade, OLD.enrollmentDate, OLD.version, 'DELETE');
END;

-- ======================================================================
-- V4__grade_statistics_cache.sql
-- ======================================================================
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

-- Record that V1-V4 are applied so the application does not run them again.
INSERT INTO schema_version (version, description) VALUES
    (1, 'initial schema'), (2, 'search indexes'), (3, 'versioning and history'), (4, 'grade statistics cache');

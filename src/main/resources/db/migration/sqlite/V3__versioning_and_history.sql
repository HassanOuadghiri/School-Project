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

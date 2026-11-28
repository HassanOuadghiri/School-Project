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

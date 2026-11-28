-- Handy queries for exploring the database with the sqlite3 shell or DB Browser for SQLite.

-- Average grade per course, with number of students and course credits
SELECT c.courseCode, c.courseName, c.credits, COUNT(e.studentID) AS students, ROUND(AVG(s.grade), 2) AS avgGrade
FROM courses c
LEFT JOIN enrollments e ON e.courseCode = c.courseCode
LEFT JOIN students s ON s.studentID = e.studentID
GROUP BY c.courseCode
ORDER BY avgGrade DESC;

-- Students with all their courses on one line
SELECT s.studentID, s.name, s.grade, GROUP_CONCAT(e.courseCode, ', ') AS courses
FROM students s LEFT JOIN enrollments e ON e.studentID = s.studentID
GROUP BY s.studentID
ORDER BY s.name;

-- Trigger-maintained statistics cache (V4)
SELECT * FROM grade_stats;

-- Audit trail written by the V3 triggers (every update / delete)
SELECT * FROM student_history ORDER BY historyID DESC LIMIT 20;

-- Applied schema migrations
SELECT * FROM schema_version;

-- Check that the name index is used for searches
EXPLAIN QUERY PLAN SELECT * FROM students WHERE name = 'Emma Martin' COLLATE NOCASE;

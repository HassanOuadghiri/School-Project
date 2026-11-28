package com.sms.service;

import com.sms.domain.Course;
import com.sms.domain.Student;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Fills an empty database with a realistic, reproducible demo data set (fixed random seed):
 * {@value #COURSE_COUNT} courses and {@value #DEFAULT_STUDENTS} students with enrollments and
 * per-course grades.
 */
public final class SampleDataSeeder {

    /** Logger of this class. */
    private static final Logger LOG = Logger.getLogger(SampleDataSeeder.class.getName());

    /** Number of students created by {@link #seedIfEmpty(StudentManager)}. */
    public static final int DEFAULT_STUDENTS = 60;
    /** Number of demo courses. */
    public static final int COURSE_COUNT = 8;

    /** Demo course catalogue. */
    private static final List<Course> COURSES = List.of(
            new Course("CS101", "Introduction to Programming", 6),
            new Course("CS201", "Object-Oriented Programming in Java", 6),
            new Course("CS301", "Databases and SQL", 5),
            new Course("MATH101", "Calculus I", 5),
            new Course("MATH201", "Linear Algebra", 5),
            new Course("PHYS101", "Physics for Engineers", 4),
            new Course("ENG110", "Academic Writing", 3),
            new Course("BUS150", "Introduction to Economics", 4));

    /** First names used for demo students. */
    private static final String[] FIRST = {"Emma", "Liam", "Olivia", "Noah", "Amelia", "Lucas", "Sofia", "Adam",
            "Yasmine", "Omar", "Chloe", "Mateo", "Hana", "Youssef", "Julia", "Ethan", "Lina", "Karim", "Maya", "Elias",
            "Zofia", "Jakub", "Anne-Marie", "Jean-Luc", "Aisha", "Hugo", "Ines", "Leon", "Sara", "David"};
    /** Last names used for demo students. */
    private static final String[] LAST = {"Martin", "Kowalski", "Bennani", "Garcia", "Schmidt", "Nowak", "Dubois",
            "Rossi", "El Amrani", "Johnson", "Van Dijk", "Silva", "Novak", "Haddad", "Lewandowski", "Moreau", "Fischer",
            "Alaoui", "Brown", "Wisniewska", "Costa", "Larsen", "Smith-Jones", "Petrov", "Idrissi"};

    /** Utility class - not instantiable. */
    private SampleDataSeeder() {
    }

    /**
     * Returns the demo course catalogue.
     *
     * @return courses
     */
    public static List<Course> courses() {
        return COURSES;
    }

    /**
     * Generates demo students (deterministic for a given seed).
     *
     * @param count number of students
     * @param seed  random seed
     * @return students with IDs {@code STU0001}, {@code STU0002}, ...
     */
    public static List<Student> generateStudents(int count, long seed) {
        Random rnd = new Random(seed);
        List<Student> list = new ArrayList<>();
        Set<String> names = new LinkedHashSet<>();
        LocalDate start = LocalDate.of(2019, 9, 1);
        int days = (int) (LocalDate.of(2025, 10, 1).toEpochDay() - start.toEpochDay());
        for (int i = 1; i <= count; i++) {
            String name;
            do {
                name = FIRST[rnd.nextInt(FIRST.length)] + " " + LAST[rnd.nextInt(LAST.length)];
            } while (!names.add(name) && names.size() < FIRST.length * LAST.length);
            int age = 18 + (int) Math.min(40, Math.abs(rnd.nextGaussian() * 4 + 3));
            double grade = round2(clamp(rnd.nextGaussian() * 10 + 77));
            LocalDate enrolled = start.plusDays(rnd.nextInt(days));
            int courseCount = 1 + rnd.nextInt(3);
            List<String> codes = new ArrayList<>();
            while (codes.size() < courseCount) {
                String code = COURSES.get(rnd.nextInt(COURSES.size())).courseCode();
                if (!codes.contains(code)) {
                    codes.add(code);
                }
            }
            Student s = new Student(String.format("STU%04d", i), name, age, grade, enrolled, codes);
            for (String code : codes) {
                if (rnd.nextDouble() < 0.8) {
                    s.setCourseGrade(code, round2(clamp(grade + rnd.nextGaussian() * 6)));
                }
            }
            list.add(s);
        }
        return list;
    }

    /**
     * Inserts the demo courses and students if the database contains no students.
     *
     * @param manager target
     * @return number of students inserted (0 if the database was not empty)
     */
    public static int seedIfEmpty(StudentManager manager) {
        if (manager.countStudents() > 0) {
            return 0;
        }
        COURSES.forEach(manager::saveCourse);
        List<Student> students = generateStudents(DEFAULT_STUDENTS, 42L);
        manager.addStudents(students);
        LOG.info(() -> "Seeded database with " + students.size() + " sample students and " + COURSES.size() + " courses");
        return students.size();
    }

    /**
     * Keeps generated grades in a realistic range (35-100).
     *
     * @param v value
     * @return clamped value
     */
    private static double clamp(double v) {
        return Math.max(35, Math.min(100, v));
    }

    /**
     * Rounds to two decimals.
     *
     * @param v value
     * @return rounded value
     */
    private static double round2(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}

package com.sms.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Describes a <em>partial</em> update: only the fields that were set on the builder are changed,
 * everything else keeps its stored value.
 *
 * <pre>{@code
 * manager.patchStudent(id, StudentPatch.builder().grade(91.5).addCourse("CS201").build());
 * }</pre>
 */
public final class StudentPatch {

    /** New name, {@code null} = keep. */
    private final String name;
    /** New age, {@code null} = keep. */
    private final Integer age;
    /** New grade, {@code null} = keep. */
    private final Double grade;
    /** New enrollment date, {@code null} = keep. */
    private final LocalDate enrollmentDate;
    /** Replacement course list, {@code null} = keep. */
    private final List<String> courses;
    /** Courses to add. */
    private final List<String> coursesToAdd;
    /** Courses to remove. */
    private final List<String> coursesToRemove;

    /**
     * Copies the builder state.
     *
     * @param b the builder
     */
    private StudentPatch(Builder b) {
        this.name = b.name;
        this.age = b.age;
        this.grade = b.grade;
        this.enrollmentDate = b.enrollmentDate;
        this.courses = b.courses == null ? null : List.copyOf(b.courses);
        this.coursesToAdd = List.copyOf(b.coursesToAdd);
        this.coursesToRemove = List.copyOf(b.coursesToRemove);
    }

    /**
     * Starts a new builder.
     *
     * @return empty builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Applies the patch to a copy of {@code original}. The original is left untouched.
     * Validation happens through the {@link Student} setters.
     *
     * @param original the current state
     * @return a new, patched student
     * @throws com.sms.exception.ValidationException if a patched value is invalid
     */
    public Student applyTo(Student original) {
        Objects.requireNonNull(original, "original");
        Student s = original.copy();
        getName().ifPresent(s::setName);
        getAge().ifPresent(s::setAge);
        getGrade().ifPresent(s::setGrade);
        getEnrollmentDate().ifPresent(s::setEnrollmentDate);
        if (courses != null) {
            s.setCourses(courses);
        }
        coursesToAdd.forEach(s::addCourse);
        coursesToRemove.forEach(s::removeCourse);
        return s;
    }

    /**
     * Tells whether the patch changes nothing.
     *
     * @return {@code true} if no field was set
     */
    public boolean isEmpty() {
        return name == null && age == null && grade == null && enrollmentDate == null
                && courses == null && coursesToAdd.isEmpty() && coursesToRemove.isEmpty();
    }

    /**
     * Returns new name, if set.
     *
     * @return new name, if set
     */
    public Optional<String> getName() {
        return Optional.ofNullable(name);
    }

    /**
     * Returns new age, if set.
     *
     * @return new age, if set
     */
    public Optional<Integer> getAge() {
        return Optional.ofNullable(age);
    }

    /**
     * Returns new grade, if set.
     *
     * @return new grade, if set
     */
    public Optional<Double> getGrade() {
        return Optional.ofNullable(grade);
    }

    /**
     * Returns new enrollment date, if set.
     *
     * @return new enrollment date, if set
     */
    public Optional<LocalDate> getEnrollmentDate() {
        return Optional.ofNullable(enrollmentDate);
    }

    /**
     * Builder for {@link StudentPatch}. Every method returns the builder for chaining.
     */
    public static final class Builder {
        /** New name, {@code null} = keep. */
        private String name;
        /** New age, {@code null} = keep. */
        private Integer age;
        /** New grade, {@code null} = keep. */
        private Double grade;
        /** New enrollment date, {@code null} = keep. */
        private LocalDate enrollmentDate;
        /** Replacement course list, {@code null} = keep. */
        private Collection<String> courses;
        /** Courses to add. */
        private final List<String> coursesToAdd = new ArrayList<>();
        /** Courses to remove. */
        private final List<String> coursesToRemove = new ArrayList<>();

        /** Use {@link StudentPatch#builder()}. */
        private Builder() {
        }

        /**
         * Sets a new name.
         *
         * @param value the name
         * @return this builder
         */
        public Builder name(String value) {
            this.name = value;
            return this;
        }

        /**
         * Sets a new age.
         *
         * @param value the age
         * @return this builder
         */
        public Builder age(int value) {
            this.age = value;
            return this;
        }

        /**
         * Sets a new grade.
         *
         * @param value the grade
         * @return this builder
         */
        public Builder grade(double value) {
            this.grade = value;
            return this;
        }

        /**
         * Sets a new enrollment date.
         *
         * @param value the date
         * @return this builder
         */
        public Builder enrollmentDate(LocalDate value) {
            this.enrollmentDate = value;
            return this;
        }

        /**
         * Replaces the whole course list.
         *
         * @param value the new course codes
         * @return this builder
         */
        public Builder courses(Collection<String> value) {
            this.courses = value == null ? List.of() : new ArrayList<>(value);
            return this;
        }

        /**
         * Adds a course on top of the existing ones.
         *
         * @param code course code
         * @return this builder
         */
        public Builder addCourse(String code) {
            coursesToAdd.add(code);
            return this;
        }

        /**
         * Removes a course from the existing ones.
         *
         * @param code course code
         * @return this builder
         */
        public Builder removeCourse(String code) {
            coursesToRemove.add(code);
            return this;
        }

        /**
         * Builds the immutable patch.
         *
         * @return the patch
         */
        public StudentPatch build() {
            return new StudentPatch(this);
        }
    }
}

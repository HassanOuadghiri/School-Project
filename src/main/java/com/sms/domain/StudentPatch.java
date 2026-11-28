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

    private final String name;
    private final Integer age;
    private final Double grade;
    private final LocalDate enrollmentDate;
    private final List<String> courses;
    private final List<String> coursesToAdd;
    private final List<String> coursesToRemove;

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

    /** @return new name, if set */
    public Optional<String> getName() {
        return Optional.ofNullable(name);
    }

    /** @return new age, if set */
    public Optional<Integer> getAge() {
        return Optional.ofNullable(age);
    }

    /** @return new grade, if set */
    public Optional<Double> getGrade() {
        return Optional.ofNullable(grade);
    }

    /** @return new enrollment date, if set */
    public Optional<LocalDate> getEnrollmentDate() {
        return Optional.ofNullable(enrollmentDate);
    }

    /**
     * Builder for {@link StudentPatch}. Every method returns the builder for chaining.
     */
    public static final class Builder {
        private String name;
        private Integer age;
        private Double grade;
        private LocalDate enrollmentDate;
        private Collection<String> courses;
        private final List<String> coursesToAdd = new ArrayList<>();
        private final List<String> coursesToRemove = new ArrayList<>();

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

# Advanced Student Management System

A Java desktop application for managing students, courses and enrollments. It has a **Swing GUI (MVC)**, stores data in **SQLite through JDBC**, and is built in layers (presentation → service → repository → domain) using the **Singleton, Factory, Observer and Decorator** design patterns.

![Main window](docs/screenshots/01-main-window.png)

| | |
|---|---|
| **Language / build** | Java 17+, Maven |
| **Libraries** | `sqlite-jdbc` 3.47 (JDBC driver), JFreeChart 1.5 (charts), JUnit 5 (tests), JaCoCo (coverage) |
| **Database** | SQLite file `data/students.db`, shipped pre-populated with 60 students and 8 courses |
| **Tests** | 113 JUnit tests; 96 % line and 91 % branch coverage (Swing window classes excluded, see [Testing](#8-testing)) |
| **Docs** | Javadoc on every class, method and field · UML in `docs/uml` · this README (also as `README.pdf`) |

---

## Contents
1. [Quick start](#1-quick-start)
2. [Features](#2-features)
3. [Using the application](#3-using-the-application)
4. [Architecture](#4-architecture)
5. [Database](#5-database)
6. [Error handling, concurrency and logging](#6-error-handling-concurrency-and-logging)
7. [CSV import / export](#7-csv-import--export)
8. [Testing](#8-testing)
9. [Project structure](#9-project-structure)
10. [Requirements checklist](#10-requirements-checklist)
11. [Troubleshooting](#11-troubleshooting)

---

## 1. Quick start

### Prerequisites
* **JDK 17 or newer.** Check with `java -version`. Get it from [Adoptium](https://adoptium.net/) if needed.
* **Maven 3.8+.** Check with `mvn -v`. You can skip this if you use IntelliJ IDEA, which comes with Maven.
* No database server is needed. SQLite is embedded and its JDBC driver (`org.xerial:sqlite-jdbc`) is downloaded by Maven automatically, together with JFreeChart and JUnit.

### Build, test and run (command line)
```bash
git clone https://github.com/HassanOuadghiri/School-Project.git
cd School-Project

mvn clean verify          # compile, run all tests, check coverage ≥ 80 %, build the jars
java -jar target/student-management-system-1.0.0-all.jar
```
Other useful commands:

| Command | What it does |
|---|---|
| `mvn test` | Runs the JUnit tests. The coverage report is written to `target/site/jacoco/index.html`. |
| `mvn exec:java` | Starts the GUI directly from the compiled classes. |
| `mvn javadoc:javadoc` | Generates the API documentation in `target/site/apidocs/index.html`. |
| `java -jar target/…-all.jar --db other.db` | Uses or creates a different database file. |
| `java -jar target/…-all.jar --no-seed` | Starts with an empty database instead of demo data. |

### Run from IntelliJ IDEA
1. Choose **File → Open…** and select the project folder. IntelliJ detects `pom.xml` and imports the Maven project.
2. Set the project SDK to JDK 17+ under **File → Project Structure → Project SDK**.
3. Open `src/main/java/com/sms/App.java` and click ▶ next to `main`.
4. To run the tests, right-click `src/test/java` and choose **Run 'All Tests'**. Use **Run with Coverage** to see the coverage.

The working directory must be the project folder. The app then opens the committed database `data/students.db`. If the file is missing, it creates one and fills it with the demo data.

---

## 2. Features

**Student records:** add, update, remove, search, sort and paginate. Each student has a validated **name**, **age**, **grade** and **enrollment date**, an auto-generated **ID**, and a list of **courses** with optional per-course grades.

| Area | What the system does |
|---|---|
| Validation | Every rule lives in one class (`StudentValidator`):<br>• **Name:** letters, single spaces and hyphens, 2–100 characters<br>• **Age:** 18–100<br>• **Grade:** 0.00–100.00, at most two decimals<br>• **ID:** 3–36 letters or digits<br>• **Enrollment date:** 1900 to today<br>• **Course code:** like `CS101` or `MATH-201` |
| IDs | `StudentIdGenerator` hashes a random UUID, a nano-time value and a counter with SHA-256, encodes the result in base 36 and adds a prefix, giving IDs like `S7K2Q9XW4MZ1`. The database primary key guarantees uniqueness. |
| GPA | `calculateGPA()` uses a 4.0 scale (`GradeScale`: A = 93+, A- = 90+, …). The overload `calculateGPA(weights)` weights each course grade by its **course credits**. |
| Search | SQL `LIKE` across name, ID, course code and course name, plus **fuzzy matching** (Damerau-Levenshtein). For example, `smiht` finds *Smith* and `kowalsky` finds *Kowalski*. |
| Sorting / paging | Sorting happens in the database (`ORDER BY` from a whitelist, so the whole data set is sorted, not just the visible page). Paging uses `LIMIT`/`OFFSET`, with 10, 25, 50 or 100 rows per page. |
| Statistics | Average grade **with outliers removed** (Tukey's fences, 1.5 × IQR), filterable by course or enrollment date range. Also shows median, min, max, standard deviation and letter distribution. A second average is kept up to date by database triggers. |
| Charts (JFreeChart) | Grade distribution, letter grades, average by course, and average over time by enrollment year. |
| Versioning | Optimistic locking with a `version` column. Triggers copy every previous state into `student_history`, which the **Show History** dialog displays. |
| Partial updates | `patchStudent(id, StudentPatch)` changes only the fields that were set. |
| CSV | RFC 4180 import/export with per-row validation and a chosen conflict strategy (skip, overwrite or abort). Exports are written atomically. |
| Backup | **File → Back up Database** writes a consistent copy with SQLite `VACUUM INTO`. |
| Courses | A course catalogue (code, name, credits) with its own editor. Unknown course codes are created automatically during import. |

---

## 3. Using the application

### Main window
* **Left side, input panel.** Each attribute has its own widget:
  * an ID field, either **Auto** or entered by hand with live validation
  * a name text field
  * an age **spinner**
  * a grade **slider** linked to a **formatted text field**
  * a **date picker** (a text field plus a calendar popup)
  * a **multi-select course list**

  Invalid characters are blocked as you type (`DocumentFilter`). Invalid values get a red border and an explanatory tooltip (`InputVerifier` + `DocumentListener`).
* **Buttons:** *Add Student*, *Update Student*, *Remove Student*, *Display All Students*, *Calculate Average*, *Clear Form*, *Export to CSV*, *Import from CSV*.
* **Right side, tabs:**
  * **Students:** a `JTable` with a colour-coded grade column (green ≥ 90, blue ≥ 75, amber ≥ 60, red < 60), pagination controls and a details pane that shows `displayInfo()` for the selected student.
  * **Statistics & Charts:** the average-grade label, its filters and the charts.
  * **Activity Log:** timestamped messages from every layer.
* **Toolbar:** a live search field (a `KeyListener` with a 300 ms debounce), plus import, export, backup, course management and history.
* **Status bar:** messages, record count and a progress indicator while background work runs.

| Live validation | Statistics & charts |
|---|---|
| ![](docs/screenshots/02-live-validation.png) | ![](docs/screenshots/03-statistics-average.png) |
| **Fuzzy live search** | **Average by course** |
| ![](docs/screenshots/06-fuzzy-search.png) | ![](docs/screenshots/04-chart-by-course.png) |

### Actions
| Action | How |
|---|---|
| Add | Fill in the form and click **Add Student** (Ctrl+N). You are asked to confirm, then the save runs in the background. |
| Update | Double-click a row, press Ctrl+U or use the context menu. A **modal dialog** opens with the data freshly loaded from the database. If someone else saved the record in the meantime, you are offered **Retry**, which reloads the record and opens the dialog again. |
| Remove | Select a row and press **Delete**. With no row selected, a search dialog appears. You must confirm a warning before anything is removed. |
| Display all | **Display All Students** (F5) leaves search mode and shows page 1. |
| Sort | Click a column header. Click again to reverse the order. |
| Average | Use **Calculate Average** on the Statistics tab. Choose *All students*, *By course* or *By enrollment date*. |
| History | **Show History** lists the earlier versions of the selected student. |
| Courses | **Manage Courses** lets you add, rename, re-weight or delete courses. |

| Update dialog | History | Course manager | Remove (search) |
|---|---|---|---|
| ![](docs/screenshots/07-update-dialog.png) | ![](docs/screenshots/08-history-dialog.png) | ![](docs/screenshots/09-course-manager.png) | ![](docs/screenshots/10-remove-search-dialog.png) |

**Keyboard shortcuts:**

| Key | Action |
|---|---|
| Ctrl+N | Add |
| Ctrl+U | Update |
| Delete | Remove |
| Ctrl+F | Search |
| Esc | Clear search |
| F5 | Refresh |
| Ctrl+E | Export |
| Ctrl+I | Import |

---

## 4. Architecture

![Architecture](docs/uml/architecture.png)

| Layer | Package | Responsibility |
|---|---|---|
| Presentation | `com.sms.ui` | `MainFrame` (the **view**) implements the `StudentView` interface. `StudentController` (the **controller**) turns user actions into service calls and runs them through a `TaskRunner`, which uses `SwingWorker`. It also contains the Swing models, renderers, filters and dialogs. |
| Service | `com.sms.service` | `StudentManager` (the interface) and `StudentManagerImpl`, the thread-safe singleton. Decorators, events, CSV mapping, analytics and the retry policy also live here. |
| Repository | `com.sms.repository` | The JDBC layer: `PooledConnectionFactory`, `TransactionManager`, the generic `CrudRepository<T,ID>`, the JDBC repositories, `SchemaMigrator` and `SqlExceptionTranslator`. |
| Domain | `com.sms.domain` | `Student`, `Course` (a record), `StudentPatch`, `StudentFactory`, `StudentValidator`, `GradeScale` and `StudentSortField`. |
| Cross-cutting | `com.sms.exception`, `com.sms.util` | The exception hierarchy, plus CSV, statistics, fuzzy-matching and logging utilities. |

### Design patterns
| Pattern | Where | Why |
|---|---|---|
| **Singleton** | `StudentManagerImpl.getInstance()`, using double-checked locking on a `volatile` field | There is exactly one manager, and therefore one connection pool and one lock, per process. `initialize(config)` lets the tests point it at an in-memory database. |
| **Factory** | `StudentFactory` | The single place where text from forms and CSV files is turned into validated `Student` objects. The ID strategy is pluggable (`Supplier<String>`). |
| **Observer** | `StudentEventListener` / `StudentEvent` | After each commit the manager notifies its listeners. The controller refreshes the table, chart and course lists, and the caching decorator clears its cache. |
| **Decorator** | `StudentManagerDecorator` → `LoggingStudentManager` (timing and metrics) and `CachingStudentManager` (read cache) | Adds behaviour without changing `StudentManagerImpl`. The decorators are stacked in `App`. |
| **MVC** | `MainFrame` / `StudentController` / `StudentManager` | Because the view is passive (`StudentView`), the controller can be unit-tested with a fake view. |
| Repository, Template, Strategy | `CrudRepository<T,ID>`, `JdbcHelper` with `RowMapper` and `SqlWork` lambdas, `ConflictStrategy` and `RetryPolicy` | Separates SQL from business logic, applies functional interfaces and keeps behaviour configurable. |

### Class diagram
![Class diagram](docs/uml/class-diagram.png)

### Sequence diagrams
![Add student](docs/uml/sequence-add-student.png)
![Update student](docs/uml/sequence-update-student.png)

The diagram sources are in `docs/uml/`. Each diagram exists as PlantUML (`*.puml`) and as Graphviz (`*.dot`). The sequence-diagram images are drawn by `sequence_diagrams.py`. To regenerate them:
```bash
plantuml docs/uml/*.puml                                   # with PlantUML
dot -Tpng docs/uml/class-diagram.dot -o docs/uml/class-diagram.png   # or with Graphviz
python3 docs/uml/sequence_diagrams.py                      # sequence diagrams (matplotlib)
```

---

## 5. Database

![ER diagram](docs/uml/er-diagram.png)

### Tables
| Table | Purpose |
|---|---|
| `students` | The required columns (`studentID` PK, `name NOT NULL`, `age CHECK 18–100`, `grade CHECK 0–100`, `enrollmentDate DATE`) plus `version` and `updatedAt`. |
| `courses` | `courseCode` PK, `courseName`, `credits`. |
| `enrollments` | Junction table: `studentID` and `courseCode` are foreign keys with **`ON DELETE CASCADE`**, plus `enrollmentGrade`. |
| `student_history` | Audit trail written by triggers on UPDATE and DELETE. |
| `grade_stats` | A one-row cache of the student count and the average, minimum and maximum grade, maintained by triggers on INSERT, UPDATE and DELETE. |
| `schema_version` | Applied migrations. |

**Indexes:** `idx_students_name` (`name COLLATE NOCASE`), `idx_students_grade`, `idx_students_enrollment_date` and `idx_enrollments_course`. `studentID` is indexed automatically because it is the primary key.

**Pragmas:** every connection enables `PRAGMA foreign_keys = ON` (SQLite disables foreign keys by default, and `ON DELETE CASCADE` depends on them) and sets a busy timeout. File databases use WAL journaling, so readers never block the writer.

### Migrations (schema versioning)
`SchemaMigrator` applies `src/main/resources/db/migration/sqlite/V<n>__*.sql` in order at start-up. Each script runs in its own transaction and is recorded in `schema_version`.

| Script | What it adds |
|---|---|
| V1 | Tables |
| V2 | Indexes |
| V3 | Version column, history table and triggers (`ALTER TABLE … ADD COLUMN`, so existing data is kept) |
| V4 | Statistics cache and triggers |

A test upgrades a V1 database that already contains rows and checks that no data is lost. To evolve the schema, **add** `V5__….sql` and list it in `migrations.txt`. Never edit a script that has already been released.

### Setup and sample data
* **Nothing to do:** the app creates and migrates the database itself. The committed `data/students.db` already contains the demo data: 60 students, 8 courses and 111 enrollments.
* **Manual setup with SQL scripts** (requires the `sqlite3` command-line tool):
  ```bash
  sqlite3 my.db < database/schema.sql        # all tables, indexes, triggers (V1–V4)
  sqlite3 my.db < database/sample-data.sql   # 8 courses, 60 students, enrollments
  java -jar target/student-management-system-1.0.0-all.jar --db my.db
  ```
* `database/useful-queries.sql` has handy queries, for example the average per course, the audit trail and `EXPLAIN QUERY PLAN` to confirm the index is used.
* To reset the demo database to its committed state, run `git checkout data/students.db`. Or delete the file, and the app re-creates it with the demo data.

### Backup and restore
* **From the app:** **File → Back up Database** runs SQLite `VACUUM INTO`. This produces a consistent, compacted copy while the app keeps running.
* **From the shell:** `sqlite3 data/students.db ".backup 'backups/students-2024-06-01.db'"`, or copy the `.db` file while the app is closed.
* **Restore:** close the app and replace `data/students.db` with the backup. Alternatively, start the app with `--db path/to/backup.db`.
* **Text dump:** `sqlite3 data/students.db .dump > backup.sql` and restore with `sqlite3 new.db < backup.sql`.

### Moving to MySQL or PostgreSQL
* **SQL:** all repository SQL is portable ANSI SQL. For example, "insert if missing" is written as `INSERT … SELECT … WHERE NOT EXISTS`, with no vendor-specific upsert.
* **Configuration:** connections come from the `ConnectionFactory` abstraction, and `DatabaseVendor` picks the migration folder from the JDBC URL.
* **Steps to switch:**
  1. Add the JDBC driver dependency.
  2. Put vendor scripts in `db/migration/postgresql/` (the main changes are `SERIAL` instead of `AUTOINCREMENT` and a different trigger syntax).
  3. Create a `DatabaseConfig` with the new URL.

---

## 6. Error handling, concurrency and logging

### Exception hierarchy
All exceptions are unchecked and live in `com.sms.exception`:
```
StudentManagementException
 ├── ValidationException (field name) ─ InvalidName/Age/Grade/StudentId/EnrollmentDate/CourseException
 ├── DataAccessException (SQLState, vendor code)
 │    ├── DatabaseConnectionException   (retryable)
 │    ├── DataIntegrityException        (constraint violations)
 │    └── QueryTimeoutException         (busy/locked, retryable)
 ├── DuplicateStudentException · StudentNotFoundException · StaleStudentException (retryable)
 └── CsvException (line number)
```
* `SqlExceptionTranslator` maps each `SQLException` to the right subtype, using the JDBC exception class, the SQLSTATE and the SQLite result code.
* `TransactionManager` **rolls back** on any failure.
* `RetryPolicy` retries transient errors with exponential back-off.
* In the GUI, validation errors highlight the offending field. Retryable errors offer a **Retry** button. Other errors open a friendly dialog and are logged.
* A **global handler** (`Thread.setDefaultUncaughtExceptionHandler`) catches anything left over, including errors on the Event Dispatch Thread. It logs them and informs the user, at most once every 2 seconds.

### Concurrency
* All database work in the GUI runs on `SwingWorker` threads, so the window never freezes.
* `StudentManagerImpl` uses a fair `ReentrantReadWriteLock`: many readers can work at once (table refresh, search, charts), but writers are exclusive.
* The connection pool is a thread-safe `BlockingQueue`.
* A `javax.swing.Timer` refreshes the table in the background every 30 seconds.
* Results from an outdated live search are discarded using sequence numbers.
* A test runs 120 parallel reads and writes against the manager.

### Logging
`java.util.logging` is configured by `src/main/resources/logging.properties`:
* to the console
* to rotating files `logs/sms-N.log`
* to the **Activity Log** tab, through `UiLogHandler`

Every operation, error and rollback is logged. `LoggingStudentManager` records the call count, failures, and average and maximum duration per operation. These metrics are written to the log when the app closes.

---

## 7. CSV import / export
```
studentID,name,age,grade,enrollmentDate,courses
S1A2B3C4D5E6,Jane Doe,21,88.50,2024-09-02,CS101=91.5;MATH201
```
* A header row is required.
* Column order does not matter, and column names are case-insensitive.
* `name`, `age` and `grade` are mandatory. A missing ID is generated, and a missing date means today.
* `courses` is a `;`-separated list. Add `=grade` to a course to set its course grade.
* Dates are accepted as `yyyy-MM-dd`, `dd/MM/yyyy` or `dd.MM.yyyy`. Grades accept a comma as the decimal separator.
* Quotes, commas and line breaks inside fields follow RFC 4180. A UTF-8 BOM (as written by Excel) is handled.

**Import:**
* Every row is validated first. Invalid rows are skipped and reported with their line number.
* Duplicate IDs inside the file are skipped.
* For IDs that already exist in the database, you choose what happens:

  | Strategy | Effect |
  |---|---|
  | **SKIP** | Keep the existing student and skip the row. |
  | **OVERWRITE** | Replace the existing student with the row's data. |
  | **FAIL** | Abort the whole import; nothing is written (the transaction is rolled back). |

* Valid rows are inserted with JDBC **batch** statements in a single transaction.
* `samples/students-import-example.csv` shows each case.

**Export:**
* The file is written with try-with-resources to a temporary file, then moved into place. A failed export never leaves a half-written file.
* Values that start with `=`, `+` or `@` are neutralised so Excel cannot treat them as formulas.

---

## 8. Testing
```bash
mvn test        # 113 tests; coverage report in target/site/jacoco/index.html
mvn verify      # additionally fails the build if line coverage < 80 %
```
| Test class | Covers |
|---|---|
| `StudentTest`, `StudentValidatorTest`, `DomainMiscTest` | Validation edge cases (boundaries, Unicode names, precision), course grades, the GPA (equal and credit-weighted), `displayInfo`, `equals`/`hashCode`, the factory, patches and ID uniqueness. |
| `RepositoryInfrastructureTest`, `SchemaAndParserTest` | The pool (blocking when exhausted, reset on return, close), commit and rollback, nested transactions, exception translation, the SQL script parser, migrations (including upgrading a V1 database that contains data), constraints and cascade deletes, triggers and repository round-trips. |
| `StudentManagerImplTest` | Singleton lifecycle and thread safety, CRUD, duplicates, optimistic locking and history, partial updates, sorting, pagination, LIKE and fuzzy search, averages with outliers, GPA, courses, CSV round-trip and conflict strategies, backup and restore, listeners, and concurrent readers and writers. |
| `DecoratorTest`, `ServiceSupportTest`, `SampleDataSeederTest` | The decorator chain, metrics, cache hits and invalidation, retry back-off, analytics, CSV mapper errors and seeding. |
| `StudentControllerTest` (fake view + synchronous runner), `ComponentsTest`, `StudentTableModelTest`, `SwingTaskRunnerTest`, `GlobalExceptionHandlerTest` | GUI logic without a display: add/remove/update flows, retry after a stale update, paging, sorting, live search, the import/export dialogs flow, document filters, validators, the date picker and calendar, the renderer, the log panel, charts, the table model and the background runner. |

Every database test uses its own **in-memory SQLite** database (`DatabaseConfig.inMemory(...)`), so tests never touch `data/students.db`.

**Coverage:** 96.0 % of lines and 91.0 % of branches. The JaCoCo rule excludes only the Swing window and dialog classes in `com.sms.ui.view` and the `App` launcher, because they need a real display. Their logic is in the controller, the models and the components, which are tested, and they were tested by hand (see the screenshots). Coverage across *all* classes, including the windows, is about 68 %.

---

## 9. Project structure
```
├── pom.xml                         Maven build (dependencies, tests, JaCoCo, fat jar, javadoc)
├── data/students.db                pre-populated SQLite database
├── database/                       schema.sql · sample-data.sql · useful-queries.sql
├── samples/                        CSV file for trying the import
├── docs/uml/                       PlantUML + Graphviz sources and rendered diagrams
├── docs/screenshots/               GUI screenshots
├── README.md / README.pdf          this document
└── src
    ├── main/java/com/sms
    │   ├── App.java                composition root / entry point
    │   ├── domain/                 Student, Course, StudentFactory, StudentValidator, StudentPatch, ...
    │   ├── exception/              custom exception hierarchy
    │   ├── repository/             pool, transactions, migrations, JDBC repositories
    │   ├── service/                StudentManager(+Impl), decorators, events, CSV, analytics
    │   ├── ui/                     controller/, model/, component/, view/, GlobalExceptionHandler
    │   └── util/                   CsvUtil, FuzzyMatcher, Statistics, LoggingConfig
    ├── main/resources              logging.properties, db/migration/sqlite/V1..V4
    └── test/java/com/sms           JUnit 5 tests (same package layout)
```

---

## 10. Requirements checklist
| Requirement | Implementation |
|---|---|
| Student attributes and validation | `domain/Student`, `domain/StudentValidator` (custom exceptions per field) |
| UUID / hash IDs | `domain/StudentIdGenerator` (SHA-256 of a UUID, base 36) |
| `LocalDate` enrollment date, `ArrayList<String>` courses with add/remove | `Student#getEnrollmentDate`, `Student#addCourse` / `removeCourse` |
| Overloaded constructors | `Student(name, age, grade)` and `Student(id, name, age, grade, date, courses)` |
| `displayInfo()` with StringBuilder and streams | `Student#displayInfo` |
| `calculateGPA()` (weighted, extensible) | `Student#calculateGPA()` and `calculateGPA(Map)`, `StudentManager#calculateGPA(id)` (credit weights) |
| `equals`/`hashCode` on ID | `Student#equals`, `Student#hashCode` |
| `StudentManager` (8 methods) | `service/StudentManager` (+ extensions) |
| Duplicates check, transactions, cascade, partial updates, versioning | `StudentManagerImpl` (`addStudent`, `write(...)`), FK `ON DELETE CASCADE`, `patchStudent`, `version` column + `student_history` |
| Sorting by name/age/grade with comparators and lambdas | `StudentSortField`, `displayAllStudents(field, asc)` / `(Comparator)` |
| Average with streams and outlier filtering | `calculateAverageGrade(Predicate)`, `util/Statistics#withoutOutliers` |
| Search: LIKE + fuzzy | `JdbcStudentRepository#searchLike`, `util/FuzzyMatcher` |
| CSV with try-with-resources | `service/StudentCsvMapper`, `util/CsvUtil` |
| Thread-safe singleton | `StudentManagerImpl#getInstance` |
| Prepared statements, pooling, transactions | `repository/JdbcHelper`, `PooledConnectionFactory`, `TransactionManager` |
| Tables, indexes, triggers | `db/migration/sqlite/V1–V4`, `database/schema.sql` |
| Logging and performance metrics | `logging.properties`, `LoggingStudentManager`, `UiLogHandler` |
| Batch inserts | `JdbcHelper#batch`, `addStudents`, CSV import |
| Migrations / schema versioning | `repository/SchemaMigrator` + `schema_version` |
| Shutdown hook | `StudentManagerImpl#registerShutdownHook` |
| MySQL/PostgreSQL readiness | `ConnectionFactory`, `DatabaseVendor`, portable SQL |
| Swing MVC GUI with every listed widget and button | `ui/view/MainFrame`, `StudentFormPanel`, `ui/controller/StudentController` |
| `InputVerifier` / `DocumentFilter`, tooltips | `ui/component/FieldValidator`, `InputFilters` |
| Spinner, slider + formatted field, date picker, multi-select list | `StudentFormPanel`, `DatePicker`, `CalendarPanel` |
| Confirmation dialog, background thread | `StudentController#addStudent`, `SwingTaskRunner` |
| Remove with search + warning | `StudentController#removeStudent`, `StudentPickerDialog` |
| Modal update dialog, pre-populated from the DB | `StudentEditDialog`, `StudentController#updateStudent` |
| JTable: sortable, paginated, custom renderer | `MainFrame`, `StudentTableModel`, `GradeCellRenderer` |
| Average label with course / date filters | `StatisticsPanel`, `AverageFilter` |
| Live search with KeyListener | `MainFrame#buildToolBar` (KeyListener + debounce timer) |
| File choosers for CSV | `MainFrame#chooseFile` |
| Tabs: table / log (timestamps) / JFreeChart | `MainFrame`, `LogPanel`, `StatisticsPanel`, `SmsCharts` |
| Action, key and mouse listeners; SwingWorker | `MainFrame`, `SwingTaskRunner` |
| ReadWriteLock / synchronized | `StudentManagerImpl#lock`, `PooledConnectionFactory`, `LoggingConfig` |
| Hierarchical exceptions, rollback, retry, global handler | `com.sms.exception`, `TransactionManager`, `RetryPolicy`, `ui/GlobalExceptionHandler` |
| Layered architecture; Factory, Observer, Decorator | see [Architecture](#4-architecture) |
| Generics, streams, functional interfaces | `CrudRepository<T,ID>`, `Page<T>`, `SqlWork<T>`, `RowMapper<T>`, `StudentAnalytics`, `TaskRunner` |
| JUnit ≥ 80 % with in-memory DB | `src/test`, JaCoCo gate in `pom.xml` |
| Javadoc everywhere | `mvn javadoc:javadoc` (clean with `-Xdoclint:all`) |
| PDF README with build/run/test, architecture, UML, DB scripts, backup | `README.pdf` |
| Maven project, Git, pre-populated DB | `pom.xml`, this repository, `data/students.db` |

---

## 11. Troubleshooting
| Problem | Fix |
|---|---|
| `java: invalid target release: 17` | Install JDK 17+ and make `JAVA_HOME` (or the IntelliJ project SDK) point to it. |
| `A graphical display is required` | The GUI needs a desktop session. It cannot run over SSH without X forwarding. |
| `Cannot open the database` | Check that the folder is writable, or pass `--db` with a path you can write to. |
| The table is empty | Make sure you are not in search mode: press Esc in the search field or press F5. |
| Demo data was changed | Run `git checkout data/students.db`. |
| `database is locked` | Close other programs that have the `.db` file open, such as DB Browser for SQLite. The app retries automatically. |

"""Renders the two UML sequence diagrams as PNG with matplotlib.

The PlantUML sources (sequence-*.puml) describe the same interactions; this script exists so the
images can be regenerated without Java/PlantUML:  python3 docs/uml/sequence_diagrams.py
"""
import os

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))


def draw(filename, title, participants, steps, height_per_step=0.42):
    """participants: list of names; steps: list of (from, to, text, kind) or ('note'/'alt', text)."""
    n = len(participants)
    rows = len(steps)
    width = max(12, 1.9 * n)
    height = 1.6 + rows * height_per_step
    fig, ax = plt.subplots(figsize=(width, height))
    ax.set_xlim(0, n)
    ax.set_ylim(-rows - 0.6, 1.2)
    ax.axis("off")
    ax.set_title(title, fontsize=14, fontweight="bold", loc="left")
    xs = {p: i + 0.5 for i, p in enumerate(participants)}
    for p, x in xs.items():
        ax.add_patch(plt.Rectangle((x - 0.45, 0.35), 0.9, 0.6, facecolor="#E3F2FD", edgecolor="#1565C0"))
        ax.text(x, 0.65, p, ha="center", va="center", fontsize=8.5, wrap=True)
        ax.plot([x, x], [0.35, -rows - 0.4], color="#9E9E9E", linestyle="--", linewidth=0.8)
    number = 0
    for i, step in enumerate(steps):
        y = -i - 0.2
        if step[0] in ("note", "alt"):
            color = "#FFF59D" if step[0] == "note" else "#E0E0E0"
            ax.add_patch(plt.Rectangle((0.05, y - 0.18), n - 0.1, 0.36, facecolor=color, edgecolor="#757575",
                                       linewidth=0.6, alpha=0.9))
            ax.text(0.12, y, step[1], va="center", fontsize=8.5, fontstyle="italic" if step[0] == "alt" else "normal")
            continue
        src, dst, text, kind = step
        number += 1
        x1, x2 = xs[src], xs[dst]
        style = "--" if kind == "return" else "-"
        if src == dst:
            ax.annotate("", xy=(x1 + 0.02, y - 0.22), xytext=(x1 + 0.02, y),
                        arrowprops=dict(arrowstyle="->", connectionstyle="arc3,rad=-1.2", color="#263238"))
            ax.text(x1 + 0.28, y - 0.05, f"{number}. {text}", fontsize=8, va="center")
            continue
        ax.annotate("", xy=(x2, y), xytext=(x1, y),
                    arrowprops=dict(arrowstyle="->", linestyle=style, color="#263238", linewidth=1))
        ax.text((x1 + x2) / 2, y + 0.07, f"{number}. {text}", ha="center", va="bottom", fontsize=8)
    fig.tight_layout()
    fig.savefig(os.path.join(HERE, filename), dpi=130)
    plt.close(fig)


ADD = ["User", "MainFrame\n(View)", "StudentController", "StudentFactory", "SwingWorker",
       "Decorators\n(Logging, Caching)", "StudentManagerImpl", "TransactionManager\n+ Repository", "SQLite"]
draw("sequence-add-student.png", 'Sequence diagram: "Add Student"', ADD, [
    ("User", "MainFrame\n(View)", 'click "Add Student"', "call"),
    ("MainFrame\n(View)", "StudentController", "addStudent()", "call"),
    ("StudentController", "MainFrame\n(View)", "getFormData()", "call"),
    ("StudentController", "StudentFactory", "create(id, name, age, grade, date, courses)", "call"),
    ("alt", "alt [invalid input]  ValidationException -> highlightInvalidField(field) + error dialog"),
    ("alt", "alt [valid]"),
    ("StudentController", "MainFrame\n(View)", 'confirm("Add student ...?")', "call"),
    ("StudentController", "SwingWorker", "run(task) - EDT stays responsive", "call"),
    ("SwingWorker", "Decorators\n(Logging, Caching)", "addStudent(s)", "call"),
    ("Decorators\n(Logging, Caching)", "StudentManagerImpl", "addStudent(s)", "call"),
    ("StudentManagerImpl", "StudentManagerImpl", "writeLock.lock()", "call"),
    ("StudentManagerImpl", "TransactionManager\n+ Repository", "inTransaction: exists? insert + batch enrollments", "call"),
    ("TransactionManager\n+ Repository", "SQLite", "INSERT (prepared); trigger; COMMIT", "call"),
    ("StudentManagerImpl", "StudentManagerImpl", "writeLock.unlock()", "call"),
    ("StudentManagerImpl", "StudentController", "onStudentEvent(ADDED)  [Observer]", "return"),
    ("SwingWorker", "StudentController", "done() on the EDT", "return"),
    ("StudentController", "MainFrame\n(View)", "clearForm(), showInfo(), showStudents(page)", "call"),
])

UPD = ["User", "MainFrame\n(View)", "StudentController", "StudentManagerImpl", "JdbcStudent-\nRepository", "SQLite"]
draw("sequence-update-student.png", 'Sequence diagram: "Update Student" with optimistic locking', UPD, [
    ("User", "MainFrame\n(View)", "double-click row / Update", "call"),
    ("MainFrame\n(View)", "StudentController", "updateStudent(id)", "call"),
    ("StudentController", "StudentManagerImpl", "getStudent(id)  [background]", "call"),
    ("StudentManagerImpl", "JdbcStudent-\nRepository", "findById(id)", "call"),
    ("JdbcStudent-\nRepository", "StudentController", "Student (version n)", "return"),
    ("StudentController", "MainFrame\n(View)", "editStudent(student)  [modal, pre-filled]", "call"),
    ("MainFrame\n(View)", "StudentController", "edited Student (version n)", "return"),
    ("StudentController", "StudentManagerImpl", "updateStudent(id, edited)  [background]", "call"),
    ("StudentManagerImpl", "SQLite", "UPDATE ... SET version = version + 1 WHERE studentID = ? AND version = n", "call"),
    ("alt", "alt [1 row updated]  trigger archives old row in student_history; event UPDATED -> table refresh"),
    ("alt", "alt [0 rows - someone saved first]"),
    ("StudentManagerImpl", "StudentController", "StaleStudentException (retryable)", "return"),
    ("StudentController", "MainFrame\n(View)", "askRetry(...)", "call"),
    ("StudentController", "StudentController", "updateStudent(id) with fresh data", "call"),
])
print("sequence diagrams written to", HERE)

package school;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * Runs against a real Oracle database, after 'init'. Every test is rolled back, so it leaves no data behind.
 * Skipped when SCHOOL_DB_URL is not set.
 */
@EnabledIfEnvironmentVariable(named = "SCHOOL_DB_URL", matches = ".+")
class SchoolTest {
    private Connection db;
    private School school;

    @BeforeEach
    void connect() throws SQLException {
        db = DriverManager.getConnection(System.getenv("SCHOOL_DB_URL"), System.getenv("SCHOOL_DB_USER"), System.getenv("SCHOOL_DB_PASSWORD"));
        db.setAutoCommit(false);
        school = new School(db);
    }

    @AfterEach
    void undo() throws SQLException {
        db.rollback();
        db.close();
    }

    private static BigDecimal n(String s) { return new BigDecimal(s); }

    @Test
    void aMarkCanBeCorrected() throws SQLException {
        long id = school.addStudent("Test One");
        school.addCourse("Test course");
        school.setGrade(id, "Test course", n("8"));
        school.setGrade(id, "test COURSE", n("12.5"));
        List<School.Grade> grades = school.grades(id);
        assertEquals(1, grades.size());
        assertEquals(0, grades.get(0).mark().compareTo(n("12.5")));
    }

    @Test
    void equalMarksShareAPosition() throws SQLException {
        school.addCourse("Test course");
        for (String mark : List.of("15", "18", "15", "9")) school.setGrade(school.addStudent("Student " + mark), "Test course", n(mark));
        assertEquals(List.of(1, 2, 2, 4), school.ranking("Test course").stream().map(School.Ranked::position).toList());
        var s = school.summary().stream().filter(c -> c.course().equals("Test course")).findFirst().orElseThrow();
        assertEquals(4, s.students());
        assertEquals(3, s.passed());
        assertEquals(0, s.average().compareTo(n("14.25")));
    }

    @Test
    void aCourseWithoutMarksIsInTheSummary() throws SQLException {
        school.addCourse("Test empty");
        var s = school.summary().stream().filter(c -> c.course().equals("Test empty")).findFirst().orElseThrow();
        assertEquals(0, s.students());
        assertNull(s.average());
    }

    @Test
    void searchIgnoresCaseAndTreatsSymbolsAsText() throws SQLException {
        school.addStudent("Zoubir O'Test-é");
        assertEquals(1, school.findStudents("o'test-É").size());
        assertEquals(0, school.findStudents("Zou%Test").size());
        assertEquals(0, school.findStudents("' or 1=1 --").size());
    }

    @Test
    void badInputIsRefused() throws SQLException {
        long id = school.addStudent("Test One");
        school.addCourse("Test course");
        for (String bad : List.of("-1", "20.01", "12.345")) assertThrows(SchoolException.class, () -> school.setGrade(id, "Test course", n(bad)));
        assertThrows(SchoolException.class, () -> school.setGrade(-5, "Test course", n("10")));
        assertThrows(SchoolException.class, () -> school.setGrade(id, "No such course", n("10")));
        assertThrows(SchoolException.class, () -> school.addCourse("TEST course"));
        assertThrows(SchoolException.class, () -> school.addStudent("  "));
    }
}

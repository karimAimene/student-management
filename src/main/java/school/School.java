package school;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Everything the application does with the database. */
public class School {
    public record Student(long id, String name, LocalDate enrolled) {}
    public record Grade(String course, BigDecimal mark) {}
    public record Ranked(int position, long studentId, String name, BigDecimal mark) {}
    public record CourseSummary(String course, int students, BigDecimal average, BigDecimal lowest, BigDecimal highest, int passed) {}

    private static final int UNIQUE_VIOLATED = 1, NAME_ALREADY_USED = 955;
    private final Connection db;

    public School(Connection db) {
        this.db = db;
    }

    public void createTables() throws SQLException {
        String script;
        try (InputStream in = School.class.getResourceAsStream("/schema.sql")) {
            script = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        try (Statement st = db.createStatement()) {
            for (String sql : script.split(";")) if (!sql.isBlank()) st.execute(sql);
        } catch (SQLException e) {
            if (e.getErrorCode() == NAME_ALREADY_USED) throw new SchoolException("The tables already exist.");
            throw e;
        }
    }

    public long addStudent(String name) throws SQLException {
        return insertNamed("insert into student (full_name) values (?)", clean(name, 80));
    }

    public long addCourse(String name) throws SQLException {
        try {
            return insertNamed("insert into course (name) values (?)", clean(name, 60));
        } catch (SQLException e) {
            if (e.getErrorCode() == UNIQUE_VIOLATED) throw new SchoolException("The course '" + name.trim() + "' already exists.");
            throw e;
        }
    }

    /** Records a mark, or corrects it if the student already has one in this course. */
    public void setGrade(long studentId, String course, BigDecimal mark) throws SQLException {
        if (mark.signum() < 0 || mark.compareTo(BigDecimal.valueOf(20)) > 0) throw new SchoolException("A mark must be between 0 and 20.");
        if (mark.stripTrailingZeros().scale() > 2) throw new SchoolException("A mark can have two decimals at most.");
        student(studentId);
        long courseId = courseId(course);
        String sql = """
            merge into grade g
            using (select ? as student_id, ? as course_id, ? as mark from dual) n
            on (g.student_id = n.student_id and g.course_id = n.course_id)
            when matched then update set g.mark = n.mark
            when not matched then insert (student_id, course_id, mark) values (n.student_id, n.course_id, n.mark)""";
        try (PreparedStatement st = db.prepareStatement(sql)) {
            st.setLong(1, studentId);
            st.setLong(2, courseId);
            st.setBigDecimal(3, mark);
            st.executeUpdate();
        }
    }

    public Student student(long id) throws SQLException {
        try (PreparedStatement st = db.prepareStatement("select id, full_name, enrolled from student where id = ?")) {
            st.setLong(1, id);
            try (ResultSet rs = st.executeQuery()) {
                if (!rs.next()) throw new SchoolException("There is no student number " + id + ".");
                return read(rs);
            }
        }
    }

    /** Students whose name contains the text, in any case. An empty text finds everyone. */
    public List<Student> findStudents(String text) throws SQLException {
        String sql = "select id, full_name, enrolled from student where instr(lower(full_name), lower(?)) > 0 or ? is null order by full_name, id";
        List<Student> found = new ArrayList<>();
        try (PreparedStatement st = db.prepareStatement(sql)) {
            st.setString(1, text);
            st.setString(2, text);
            try (ResultSet rs = st.executeQuery()) {
                while (rs.next()) found.add(read(rs));
            }
        }
        return found;
    }

    public List<Grade> grades(long studentId) throws SQLException {
        String sql = "select c.name, g.mark from grade g join course c on c.id = g.course_id where g.student_id = ? order by c.name";
        List<Grade> grades = new ArrayList<>();
        try (PreparedStatement st = db.prepareStatement(sql)) {
            st.setLong(1, studentId);
            try (ResultSet rs = st.executeQuery()) {
                while (rs.next()) grades.add(new Grade(rs.getString(1), rs.getBigDecimal(2)));
            }
        }
        return grades;
    }

    /** Best mark first. Students with the same mark share a position. */
    public List<Ranked> ranking(String course) throws SQLException {
        String sql = """
            select rank() over (order by g.mark desc) as position, s.id, s.full_name, g.mark
            from grade g join student s on s.id = g.student_id
            where g.course_id = ?
            order by position, s.full_name""";
        List<Ranked> ranking = new ArrayList<>();
        try (PreparedStatement st = db.prepareStatement(sql)) {
            st.setLong(1, courseId(course));
            try (ResultSet rs = st.executeQuery()) {
                while (rs.next()) ranking.add(new Ranked(rs.getInt(1), rs.getLong(2), rs.getString(3), rs.getBigDecimal(4)));
            }
        }
        return ranking;
    }

    /** One line per course, including courses that have no marks yet. */
    public List<CourseSummary> summary() throws SQLException {
        String sql = """
            select c.name, count(g.mark), round(avg(g.mark), 2), min(g.mark), max(g.mark),
                   count(case when g.mark >= 10 then 1 end)
            from course c left join grade g on g.course_id = c.id
            group by c.id, c.name order by c.name""";
        List<CourseSummary> lines = new ArrayList<>();
        try (Statement st = db.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) lines.add(new CourseSummary(rs.getString(1), rs.getInt(2), rs.getBigDecimal(3), rs.getBigDecimal(4), rs.getBigDecimal(5), rs.getInt(6)));
        }
        return lines;
    }

    private long insertNamed(String sql, String name) throws SQLException {
        try (PreparedStatement st = db.prepareStatement(sql, new String[] {"ID"})) {
            st.setString(1, name);
            st.executeUpdate();
            try (ResultSet keys = st.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    private long courseId(String name) throws SQLException {
        try (PreparedStatement st = db.prepareStatement("select id from course where lower(name) = lower(?)")) {
            st.setString(1, name.trim());
            try (ResultSet rs = st.executeQuery()) {
                if (!rs.next()) throw new SchoolException("There is no course named '" + name.trim() + "'.");
                return rs.getLong(1);
            }
        }
    }

    private static Student read(ResultSet rs) throws SQLException {
        return new Student(rs.getLong(1), rs.getString(2), rs.getObject(3, LocalDate.class));
    }

    private static String clean(String name, int max) {
        String s = name.trim();
        if (s.isEmpty()) throw new SchoolException("The name is empty.");
        if (s.length() > max) throw new SchoolException("The name is longer than " + max + " characters.");
        return s;
    }
}

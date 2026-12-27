package school;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;

/** The command line. */
public class Main {
    static final String HELP = """
        Usage: java -jar student-management.jar COMMAND

          init                          create the tables
          add-student NAME              add a student
          add-course NAME               add a course
          grade STUDENT COURSE MARK     record or correct a mark, from 0 to 20
          students [TEXT]               list students, or search by name
          report STUDENT                all marks and the average of one student
          ranking COURSE                students of a course, best mark first
          summary                       averages and passes for every course

        STUDENT is the student's number. Put names with spaces in quotes.
        The connection comes from SCHOOL_DB_URL, SCHOOL_DB_USER and SCHOOL_DB_PASSWORD.""";

    public static void main(String[] args) {
        System.exit(run(args));
    }

    static int run(String[] args) {
        if (args.length == 0 || args[0].equals("help")) {
            System.out.println(HELP);
            return args.length == 0 ? 2 : 0;
        }
        try (Connection db = DriverManager.getConnection(setting("SCHOOL_DB_URL"), setting("SCHOOL_DB_USER"), setting("SCHOOL_DB_PASSWORD"))) {
            command(new School(db), args);
            return 0;
        } catch (SchoolException e) {
            System.err.println(e.getMessage());
        } catch (SQLException e) {
            System.err.println("Database error: " + e.getMessage().strip());
        }
        return 1;
    }

    private static void command(School school, String[] a) throws SQLException {
        switch (a[0]) {
            case "init" -> { need(a, 0); school.createTables(); System.out.println("Tables created."); }
            case "add-student" -> { need(a, 1); System.out.println("Added student number " + school.addStudent(a[1]) + "."); }
            case "add-course" -> { need(a, 1); school.addCourse(a[1]); System.out.println("Added the course."); }
            case "grade" -> { need(a, 3); school.setGrade(number(a[1]), a[2], mark(a[3])); System.out.println("Mark saved."); }
            case "students" -> {
                List<School.Student> found = school.findStudents(a.length > 1 ? a[1] : "");
                if (found.isEmpty()) System.out.println("No student found.");
                for (var s : found) System.out.printf("%5d  %-40s enrolled %s%n", s.id(), s.name(), s.enrolled());
            }
            case "report" -> {
                need(a, 1);
                var student = school.student(number(a[1]));
                var grades = school.grades(student.id());
                System.out.println(student.name());
                if (grades.isEmpty()) System.out.println("No marks yet.");
                for (var g : grades) System.out.printf("  %-30s %6.2f%n", g.course(), g.mark());
                grades.stream().mapToDouble(g -> g.mark().doubleValue()).average().ifPresent(avg -> System.out.printf("  %-30s %6.2f%n", "Average", avg));
            }
            case "ranking" -> {
                need(a, 1);
                var ranking = school.ranking(a[1]);
                if (ranking.isEmpty()) System.out.println("No marks in this course yet.");
                for (var r : ranking) System.out.printf("%3d. %-40s %6.2f%n", r.position(), r.name(), r.mark());
            }
            case "summary" -> {
                need(a, 0);
                System.out.printf("%-30s %8s %8s %7s %8s %7s%n", "Course", "Students", "Average", "Lowest", "Highest", "Passed");
                for (var s : school.summary())
                    System.out.printf("%-30s %8d %8s %7s %8s %7d%n", s.course(), s.students(), text(s.average()), text(s.lowest()), text(s.highest()), s.passed());
            }
            default -> throw new SchoolException("Unknown command: " + a[0] + "\n\n" + HELP);
        }
    }

    private static void need(String[] args, int count) {
        if (args.length != count + 1) throw new SchoolException("'" + args[0] + "' needs " + count + (count == 1 ? " value" : " values") + ". Run 'help' for examples.");
    }

    private static long number(String s) {
        try { return Long.parseLong(s); } catch (NumberFormatException e) { throw new SchoolException("'" + s + "' is not a student number."); }
    }

    private static BigDecimal mark(String s) {
        try { return new BigDecimal(s.replace(',', '.')); } catch (NumberFormatException e) { throw new SchoolException("'" + s + "' is not a mark."); }
    }

    private static String text(BigDecimal n) {
        return n == null ? "-" : String.format("%.2f", n);
    }

    private static String setting(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new SchoolException("Set " + name + " first.");
        return value;
    }
}

# Student management

A command-line application in Java and Oracle for students, courses and marks, with reports and rankings. Marks go from 0 to 20, and 10 is a pass.

```
$ java -jar target/student-management.jar summary
Course                         Students  Average  Lowest  Highest  Passed
Databases                             2    12.75    9.00    16.50       1
Linux                                 1    14.00   14.00    14.00       1
```

## Run it

You need Java 17 or later, Maven and Docker.

```bash
docker compose up -d      # wait until 'docker logs school-db' says DATABASE IS READY TO USE
mvn package
export SCHOOL_DB_URL=jdbc:oracle:thin:@//localhost:1521/FREEPDB1
export SCHOOL_DB_USER=school
export SCHOOL_DB_PASSWORD=LabOnly_1
java -jar target/student-management.jar init
```

Then:

```bash
java -jar target/student-management.jar add-student "Amina Test"
java -jar target/student-management.jar add-course Databases
java -jar target/student-management.jar grade 1 Databases 16.5
java -jar target/student-management.jar report 1
java -jar target/student-management.jar ranking Databases
```

Run it with `help` to see every command.

## How it is built

- [`schema.sql`](src/main/resources/schema.sql) holds the rules: one mark per student and course, marks from 0 to 20, no duplicate course names.
- [`School.java`](src/main/java/school/School.java) does all the database work. Every value goes in as a parameter, never glued into the SQL.
- [`Main.java`](src/main/java/school/Main.java) reads the commands and prints the results.

## Tests

`mvn test` runs against the database above, after `init`. Each test is rolled back, so your data stays as it was. Without the `SCHOOL_DB_` settings, the tests are skipped.

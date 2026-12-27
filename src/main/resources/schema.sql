create table student (
  id        number generated always as identity primary key,
  full_name varchar2(80 char) not null,
  enrolled  date default trunc(sysdate) not null
);
create table course (
  id   number generated always as identity primary key,
  name varchar2(60 char) not null
);
-- "SQL" and "sql" are the same course
create unique index course_name_uk on course (lower(name));
create table grade (
  student_id number not null constraint grade_student_fk references student on delete cascade,
  course_id  number not null constraint grade_course_fk references course,
  mark       number(4,2) not null constraint grade_mark_ck check (mark between 0 and 20),
  constraint grade_pk primary key (student_id, course_id)
);
create index grade_course_ix on grade (course_id);

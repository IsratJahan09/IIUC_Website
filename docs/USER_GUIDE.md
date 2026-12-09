# IIUC UMS - User guide

## Administrator

1. **Accounts** (`User accounts`, `Pending approvals`): approve or reject registrations, create accounts
   (the person sets their own password with "Forgot password"), edit details, change staff roles,
   remove a login lock, deactivate / re-activate.
2. **Academic structure**: Departments → Programs (+ Curriculum: which course in which level semester)
   → Courses (+ Prerequisites) → Semesters. Press **Make current** on the running semester.
3. **Sections & teachers**: *Offer a course* → choose semester, course, section, seats, room and **teacher**.
   Open the section to add class times (room and teacher clashes are refused) and to open/close registration.
4. **Master routine**: the whole semester timetable (printable).
5. **Result publication**: sections whose teacher has submitted marks. Check the sheet → **Publish**
   (students are notified) or **Re-open** with a reason for corrections.
6. **Announcements**: audience PUBLIC (also on the homepage), ALL, STUDENT, INSTRUCTOR or STAFF.
7. **Academic calendar**, **Settings** (credit limit, attendance warning %, attendance edit days,
   invoice due days) and **Audit log**.
8. Everything in the **Office** menu (below).

## Accounts office (STAFF, also ADMIN)

- **Fees & waivers**: fee lines per program (tuition per credit, lab per lab course, semester fee,
  admission fee on the first invoice, other); waivers in % of tuition per student and semester.
- **Invoices**: choose the semester → **Generate invoices** after registration closes (re-run after
  add/drop or new waivers; invoices that already have payments are not changed).
- **Verify payments**: compare the student's transaction ID and amount with the bKash/Nagad/Rocket
  merchant statement or bank statement → **Verify** (receipt issued, balance updated, student notified
  by portal and email) or **Reject** with a reason. Only this step changes a balance.
- **Reports**: choose a report and semester (and section where needed) → view, **Excel**, or **Print / PDF**.
- **Student records**, **Contact messages** (from the public contact form), **Help desk** tickets.

## Teacher (INSTRUCTOR)

- **Dashboard**: sections this semester and today's classes (tap a class to take attendance).
- **My courses → a section**:
  - **Stream**: post an *Announcement* or *Class material* (text and/or file). Every student registered
    in this section gets a notification and sees it on their course page.
  - **Assignments**: create (deadline, marks, late and resubmission rules, optional file) → open it to
    download submissions and give marks + feedback (the student is notified).
  - **Attendance**: *Take attendance* (Present / Late / Absent, "All present" button), edit within the
    allowed days, export to Excel.
  - **Students**: the class list.
  - **Marks & results**: enter attendance (10), class tests (20), mid (30), final (40) → **Save** →
    **Submit for publication** when complete (the sheet locks).

## Student

- **Course registration**: during the registration window, register for sections of your program's
  courses. Seats, prerequisites, credit limit and time clashes are checked. Drop until the add/drop deadline.
- **My courses** (grouped by semester) → a course: teacher's stream, assignments (submit files),
  your attendance, your published result.
- **Class routine**, **Attendance** (alert below the minimum %), **Results & CGPA** + printable transcript.
- **Fees & payments**: invoices with line items; after paying through bKash/Nagad/Rocket/bank, report
  the transaction ID; download the receipt once the office has verified it.
- **My profile**: phone, address, guardian and photo. Name, ID and program are managed by the office.

## Everyone

Notifications (bell), Notice board, Calendar, Directory, Help desk tickets, Account & password
(change password, photo). Forgot password: 6-digit email code, valid 5 minutes.

## Try the whole flow (about 15 minutes)

Start with the demo data (README) or create the data by hand:

1. Admin: create department, program, course, semester (registration dates around today) → **Make current**.
   Add the course to the program curriculum (level semester 1).
2. Admin: create a teacher and a student account (or approve self-registrations); edit the student
   and set the **program**.
3. Admin: **Offer a course** with the teacher; add two class times.
4. Student: **Course registration → Register**. The course appears in *My courses* and *Class routine*.
5. Teacher: *My courses* → the section → post an announcement and an assignment.
   Student: the bell shows new notifications; the course page shows both.
6. Student: submit a PDF. Teacher: give marks. Student: sees marks + feedback.
7. Teacher: take attendance twice. Student: *Attendance* shows the percentage.
8. Teacher: enter marks for all students → **Submit for publication**. Admin: **Result publication** → **Publish**.
   Student: *Results & CGPA* shows the grade; open the transcript and print it.
9. Office: add a tuition fee for the program → **Invoices → Generate**. Student: report a payment.
   Office: **Verify payments → Verify**. Student: invoice PAID, receipt available.
10. Try what should fail: a second student opening the first student's invoice URL (404), the teacher
    opening another teacher's section URL (404), a student opening `/admin/...` (403), registering
    twice, reporting the same transaction ID twice, uploading a renamed `.exe` as `.pdf`.

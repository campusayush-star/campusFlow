package com.campusflow.demo;

import java.time.LocalDate;
import java.util.List;

/** Declarative description of the three fictional demonstration institutions. */
final class DemoSpecs {
    private DemoSpecs() {}

    static final String PASSWORD = "CampusFlow@Demo1";

    record Campus(String code, String name, double lat, double lng) {}

    /** sections: {sectionName, campusCode}; baseAge used for dates of birth. */
    record ClassGroup(String name, int seq, int baseAge, List<String[]> sections, int tuition) {}

    record Program(String code, String name, String level, String deptCode, List<ClassGroup> classes, List<String[]> subjects) {}

    /** roles: role codes; email: local part or null for no login. */
    record Staff(String first, String last, String gender, String category, String designation, String deptCode, String campus,
                 String email, List<String> roles, int basic) {}

    /** installments: {label, monthOffset, dayOfMonth, percent}. */
    record FeeLine(String categoryCode, String categoryName, String applicability, Integer fixedAmount, boolean tuitionByClass,
                   List<Object[]> installments, String finePolicy) {}

    /** status: PUBLISHED, PARTIAL (marks being entered), SCHEDULED. classFilter null = all class groups. */
    record Exam(String name, String type, int monthOffset, int day, int maxMarks, String status, String classFilter) {}

    record Inst(String code, String name, String type, String plan, String city, String state, String domain,
                LocalDate yearStart, List<Campus> campuses, List<String[]> departments, List<Program> programs, List<Staff> staff,
                List<FeeLine> fees, List<Exam> exams, String gradingScheme, int studentsPerSection,
                double hostelShare, double transportShare, String demoSection, String demoSubject, boolean showcase) {}

    static List<String[]> sec(String... pairs) {
        java.util.ArrayList<String[]> l = new java.util.ArrayList<>();
        for (int i = 0; i < pairs.length; i += 2) l.add(new String[]{pairs[i], pairs[i + 1]});
        return l;
    }

    static List<Object[]> inst(Object... v) {
        java.util.ArrayList<Object[]> l = new java.util.ArrayList<>();
        for (int i = 0; i < v.length; i += 4) l.add(new Object[]{v[i], v[i + 1], v[i + 2], v[i + 3]});
        return l;
    }

    static LocalDate yearStart(LocalDate today, int month) {
        LocalDate s = LocalDate.of(today.getYear(), month, 1);
        return s.isAfter(today) ? s.minusYears(1) : s;
    }

    static List<Inst> all(LocalDate today) {
        var schoolSubjects = List.of(new String[]{"ENG", "English"}, new String[]{"HIN", "Hindi"}, new String[]{"MATH", "Mathematics"},
                new String[]{"SCI", "Science"}, new String[]{"SST", "Social Science"});
        Inst school = new Inst("SVPS", "Sunrise Valley Public School", "SCHOOL", "ENTERPRISE", "Prayagraj", "Uttar Pradesh", "sunrise.test",
                yearStart(today, 4),
                List.of(new Campus("CIVIL", "Civil Lines Campus", 25.452900, 81.834000), new Campus("JHUSI", "Jhusi Campus", 25.440300, 81.905600)),
                List.of(new String[]{"LANG", "Languages"}, new String[]{"SCIMATH", "Science & Mathematics"}, new String[]{"HUM", "Humanities"},
                        new String[]{"ADMIN", "Administration"}, new String[]{"FIN", "Accounts"}, new String[]{"TRANS", "Transport"}, new String[]{"SUPPORT", "Support Services"}),
                List.of(new Program("CBSE", "Secondary School (CBSE)", "SCHOOL", "SCIMATH", List.of(
                        new ClassGroup("Class 6", 6, 11, sec("A", "CIVIL", "B", "JHUSI"), 38000),
                        new ClassGroup("Class 7", 7, 12, sec("A", "CIVIL"), 40000),
                        new ClassGroup("Class 8", 8, 13, sec("A", "CIVIL", "B", "JHUSI"), 42000),
                        new ClassGroup("Class 9", 9, 14, sec("A", "CIVIL"), 46000),
                        new ClassGroup("Class 10", 10, 15, sec("A", "CIVIL"), 48000)), schoolSubjects)),
                List.of(
                        new Staff("Vandana", "Saxena", "FEMALE", "LEADERSHIP", "Principal", "ADMIN", "CIVIL", "principal", List.of("PRINCIPAL"), 92000),
                        new Staff("Alok", "Srivastava", "MALE", "ADMINISTRATIVE", "Administrative Officer", "ADMIN", "CIVIL", "admin", List.of("INSTITUTION_ADMIN"), 48000),
                        new Staff("Ritu", "Agarwal", "FEMALE", "FINANCE", "Accountant", "FIN", "CIVIL", "accounts", List.of("ACCOUNTANT"), 36000),
                        new Staff("Naveen", "Mishra", "MALE", "ADMINISTRATIVE", "HR Manager", "ADMIN", "CIVIL", "hr", List.of("HR_MANAGER"), 45000),
                        new Staff("Geeta", "Pandey", "FEMALE", "LIBRARY", "Librarian", "SUPPORT", "CIVIL", "library", List.of("LIBRARIAN"), 30000),
                        new Staff("Harish", "Yadav", "MALE", "TRANSPORT", "Transport Manager", "TRANS", "CIVIL", "transport", List.of("TRANSPORT_MANAGER"), 34000),
                        new Staff("Seema", "Tiwari", "FEMALE", "HOSTEL", "Hostel Warden", "SUPPORT", "CIVIL", "warden", List.of("HOSTEL_WARDEN"), 29000),
                        new Staff("Pradeep", "Chaturvedi", "MALE", "ADMINISTRATIVE", "Examination Controller", "ADMIN", "CIVIL", "exams", List.of("EXAM_CONTROLLER"), 52000),
                        new Staff("Swati", "Rastogi", "FEMALE", "ADMINISTRATIVE", "Admission Counsellor", "ADMIN", "CIVIL", "admissions", List.of("ADMISSION_COUNSELLOR"), 28000),
                        new Staff("Ramesh", "Yadav", "MALE", "TRANSPORT", "Driver", "TRANS", "CIVIL", "driver", List.of("DRIVER"), 17000),
                        new Staff("Suresh", "Kumar", "MALE", "TRANSPORT", "Driver", "TRANS", "JHUSI", null, List.of(), 16500),
                        new Staff("Vinod", "Singh", "MALE", "TRANSPORT", "Conductor", "TRANS", "CIVIL", null, List.of(), 12500),
                        new Staff("Lata", "Devi", "FEMALE", "SUPPORT", "Peon", "SUPPORT", "CIVIL", "staff", List.of("STAFF"), 11500),
                        new Staff("Anil", "Chauhan", "MALE", "SECURITY", "Security Guard", "SUPPORT", "CIVIL", null, List.of(), 13000),
                        new Staff("Kiran", "Das", "FEMALE", "HOUSEKEEPING", "Housekeeping Staff", "SUPPORT", "JHUSI", null, List.of(), 11000),
                        new Staff("Mohit", "Joshi", "MALE", "LABORATORY", "Lab Assistant", "SCIMATH", "CIVIL", null, List.of(), 18000),
                        new Staff("Imran", "Siddiqui", "MALE", "IT", "IT Administrator", "ADMIN", "CIVIL", null, List.of(), 33000)),
                List.of(new FeeLine("TUITION", "Tuition fee", "ALL", null, true,
                                inst("Quarter 1", 0, 10, 25, "Quarter 2", 3, 10, 25, "Quarter 3", 6, 10, 25, "Quarter 4", 9, 10, 25), "Tuition late fine"),
                        new FeeLine("ANNUAL", "Annual charges (lab, library, activities)", "ALL", 6500, false, inst("Annual", 0, 30, 100), null),
                        new FeeLine("ADMISSION", "Admission fee", "NEW_ADMISSION", 12000, false, inst("One-time", 0, 15, 100), null),
                        new FeeLine("TRANSPORT", "Transport fee", "TRANSPORT", 15600, false,
                                inst("Term 1", 0, 10, 50, "Term 2", 6, 10, 50), "Transport late fine"),
                        new FeeLine("HOSTEL", "Hostel & mess fee", "HOSTELLER", 72000, false,
                                inst("Term 1", 0, 10, 50, "Term 2", 6, 10, 50), "Tuition late fine")),
                List.of(new Exam("Unit Test 1", "UNIT_TEST", 3, 20, 25, "PUBLISHED", null),
                        new Exam("Half-Yearly Examination", "MIDTERM", 5, 22, 80, "PUBLISHED", null),
                        new Exam("Unit Test 2", "UNIT_TEST", 8, 7, 25, "PARTIAL", null),
                        new Exam("Pre-Board Examination 1", "TERM", 8, 18, 80, "SCHEDULED", "Class 10")),
                "CBSE 9-point grading", 12, 0.12, 0.35, "Class 8|A", "MATH", true);

        Inst college = new Inst("KIEM", "Kaveri Institute of Engineering & Management", "COLLEGE", "PROFESSIONAL", "Bengaluru", "Karnataka", "kaveri.test",
                yearStart(today, 7),
                List.of(new Campus("MAIN", "Hosur Road Campus", 12.902100, 77.640200)),
                List.of(new String[]{"CSE", "Computer Science & Engineering"}, new String[]{"MGMT", "School of Management"}, new String[]{"ADMIN", "Administration"},
                        new String[]{"FIN", "Finance"}),
                List.of(new Program("BTCSE", "B.Tech Computer Science & Engineering", "UG", "CSE", List.of(
                                new ClassGroup("B.Tech CSE · Year 1", 1, 18, sec("A", "MAIN"), 145000),
                                new ClassGroup("B.Tech CSE · Year 2", 2, 19, sec("A", "MAIN"), 145000)),
                                List.of(new String[]{"CS201", "Data Structures"}, new String[]{"CS202", "Database Systems"}, new String[]{"MA201", "Engineering Mathematics"},
                                        new String[]{"CS203", "Operating Systems"})),
                        new Program("MBA", "Master of Business Administration", "PG", "MGMT", List.of(
                                new ClassGroup("MBA · Year 1", 1, 23, sec("A", "MAIN"), 180000)),
                                List.of(new String[]{"MB101", "Marketing Management"}, new String[]{"MB102", "Financial Accounting"}, new String[]{"MB103", "Organisational Behaviour"}))),
                List.of(new Staff("Meenakshi", "Iyer", "FEMALE", "LEADERSHIP", "Director", "ADMIN", "MAIN", "director", List.of("PRINCIPAL"), 150000),
                        new Staff("Ashok", "Reddy", "MALE", "ADMINISTRATIVE", "Registrar", "ADMIN", "MAIN", "admin", List.of("INSTITUTION_ADMIN"), 70000),
                        new Staff("Shalini", "Menon", "FEMALE", "FINANCE", "Finance Officer", "FIN", "MAIN", "accounts", List.of("ACCOUNTANT"), 52000),
                        new Staff("Nitin", "Kulkarni", "MALE", "ADMINISTRATIVE", "HR Executive", "ADMIN", "MAIN", "hr", List.of("HR_MANAGER"), 48000),
                        new Staff("Rekha", "Nair", "FEMALE", "HOSTEL", "Hostel Warden", "ADMIN", "MAIN", "warden", List.of("HOSTEL_WARDEN"), 34000),
                        new Staff("Deepak", "Joshi", "MALE", "SECURITY", "Security Supervisor", "ADMIN", "MAIN", null, List.of(), 21000)),
                List.of(new FeeLine("TUITION", "Tuition fee", "ALL", null, true, inst("Semester 1", 0, 15, 50, "Semester 2", 6, 15, 50), "Semester late fine"),
                        new FeeLine("HOSTEL", "Hostel fee", "HOSTELLER", 96000, false, inst("Semester 1", 0, 15, 50, "Semester 2", 6, 15, 50), "Semester late fine"),
                        new FeeLine("TRANSPORT", "Bus pass", "TRANSPORT", 24000, false, inst("Annual", 0, 31, 100), null)),
                List.of(new Exam("Mid-Semester Examination", "MIDTERM", 2, 15, 50, "PUBLISHED", null),
                        new Exam("End-Semester Examination", "FINAL", 5, 8, 100, "PARTIAL", null)),
                "10-point CGPA", 10, 0.4, 0.1, "B.Tech CSE · Year 2|A", "CS202", false);

        Inst coaching = new Inst("PCA", "Pinnacle Coaching Academy", "COACHING", "STARTER", "Kota", "Rajasthan", "pinnacle.test",
                yearStart(today, 4),
                List.of(new Campus("MAIN", "Talwandi Centre", 25.138200, 75.837400)),
                List.of(new String[]{"ACAD", "Academics"}, new String[]{"ADMIN", "Administration"}),
                List.of(new Program("JEE27", "JEE Main + Advanced 2027", "COACHING", "ACAD", List.of(
                                new ClassGroup("JEE 2027", 1, 17, sec("Morning", "MAIN", "Evening", "MAIN"), 135000)),
                                List.of(new String[]{"PHY", "Physics"}, new String[]{"CHEM", "Chemistry"}, new String[]{"MATHS", "Mathematics"})),
                        new Program("NEET27", "NEET 2027", "COACHING", "ACAD", List.of(
                                new ClassGroup("NEET 2027", 2, 17, sec("Morning", "MAIN"), 125000)),
                                List.of(new String[]{"PHY", "Physics"}, new String[]{"CHEM", "Chemistry"}, new String[]{"BIO", "Biology"}))),
                List.of(new Staff("Gaurav", "Mehta", "MALE", "LEADERSHIP", "Centre Director", "ADMIN", "MAIN", "director", List.of("PRINCIPAL"), 110000),
                        new Staff("Nidhi", "Jain", "FEMALE", "ADMINISTRATIVE", "Centre Administrator", "ADMIN", "MAIN", "admin", List.of("INSTITUTION_ADMIN", "HR_MANAGER", "ACCOUNTANT"), 42000),
                        new Staff("Om", "Prakash", "MALE", "SUPPORT", "Office Assistant", "ADMIN", "MAIN", null, List.of(), 12000)),
                List.of(new FeeLine("COURSE", "Course fee", "ALL", null, true, inst("Instalment 1", 0, 5, 40, "Instalment 2", 4, 5, 30, "Instalment 3", 8, 5, 30), "Coaching late fine"),
                        new FeeLine("MATERIAL", "Study material & test series", "ALL", 9500, false, inst("One-time", 0, 20, 100), null)),
                List.of(new Exam("All-India Test Series · Test 6", "UNIT_TEST", 7, 23, 100, "PUBLISHED", null),
                        new Exam("All-India Test Series · Test 7", "UNIT_TEST", 8, 20, 100, "SCHEDULED", null)),
                "Percentage bands", 10, 0, 0, "JEE 2027|Morning", "PHY", false);
        return List.of(school, college, coaching);
    }
}

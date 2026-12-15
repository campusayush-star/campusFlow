package com.campusflow.ai;

import com.campusflow.common.security.Auth;
import com.campusflow.student.StudentAccess;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * AI-ready layer. No AI provider is connected in this release and no
 * institutional data is sent to any third party. Insights offered here are
 * transparent, rule-based indicators for staff to review; they never take an
 * action or make a decision about a student or employee on their own.
 * A provider can later be plugged in behind {@link AiProvider} once the
 * institution has configured it, signed a data-processing agreement and
 * enabled it per use case.
 */
@Service
public class AiService {
    public interface AiProvider {
        String name();
        /** Must only be called with data minimised for the use case and with institution consent recorded. */
        String complete(String useCase, String prompt);
    }

    private final JdbcClient jdbc;
    private final StudentAccess access;

    public AiService(JdbcClient jdbc, StudentAccess access) {
        this.jdbc = jdbc;
        this.access = access;
    }

    public Map<String, Object> status() {
        Auth.user();
        return Map.of("providerConfigured", false, "provider", "NONE",
                "policy", List.of(
                        "No institutional data is shared with third-party AI providers without an authorised configuration.",
                        "AI output is advisory; admissions, discipline, grading, payroll and attendance decisions stay with authorised staff.",
                        "Indicators shown today are rule-based and fully explainable."),
                "useCases", List.of("Early-warning indicators (rule-based, available)", "Report-card remark drafts (needs provider)",
                        "Parent message drafting (needs provider)", "Timetable suggestions (needs provider)"));
    }

    /** Rule-based early-warning list: attendance under 75%, overdue fees over 30 days, failed latest exam. */
    public List<Map<String, Object>> earlyWarnings() {
        var f = access.filter("student.read");
        var rows = f.bind(jdbc.sql("""
                WITH att AS (
                  SELECT r.student_id, round(100.0 * count(*) FILTER (WHERE r.status IN ('PRESENT','LATE','EXCUSED')) / NULLIF(count(*),0), 1) AS pct, count(*) AS n
                  FROM attendance_record r JOIN attendance_session a ON a.id = r.session_id WHERE a.session_date > current_date - 60 GROUP BY r.student_id),
                fee AS (SELECT student_id, sum(amount - concession_amount + fine_amount - fine_waived - paid_amount) AS overdue
                        FROM student_fee WHERE status IN ('DUE','PARTIAL') AND due_date < current_date - 30 GROUP BY student_id),
                res AS (SELECT DISTINCT ON (r.student_id) r.student_id, r.result_status, r.percentage FROM exam_result r JOIN exam x ON x.id = r.exam_id
                        WHERE x.status = 'PUBLISHED' ORDER BY r.student_id, r.published_at DESC)
                SELECT s.id, s.first_name || ' ' || s.last_name AS name, s.admission_no AS "admissionNo", att.pct AS attendance, fee.overdue, res.result_status AS "lastResult", res.percentage
                FROM student s LEFT JOIN att ON att.student_id = s.id LEFT JOIN fee ON fee.student_id = s.id LEFT JOIN res ON res.student_id = s.id
                WHERE s.lifecycle_status = 'ENROLLED' AND ((att.n >= 5 AND att.pct < 75) OR fee.overdue > 0 OR res.result_status = 'FAIL') AND\s""" + f.sql() + " ORDER BY att.pct NULLS LAST LIMIT 100")).query().listOfRows();
        List<Map<String, Object>> out = new ArrayList<>();
        for (var r : rows) {
            var m = new LinkedHashMap<>(r);
            List<String> reasons = new ArrayList<>();
            if (r.get("attendance") != null && ((Number) r.get("attendance")).doubleValue() < 75) reasons.add("Attendance " + r.get("attendance") + "% in the last 60 days");
            if (r.get("overdue") != null) reasons.add("Fees overdue by more than 30 days");
            if ("FAIL".equals(r.get("lastResult"))) reasons.add("Did not pass the latest published exam");
            m.put("reasons", reasons);
            m.put("advisory", true);
            out.add(m);
        }
        return out;
    }
}

package com.campusflow.institution;

import com.campusflow.automation.WorkflowCatalogue;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.UUID;

/** Reference configuration installed for every new institution. */
@Component
public class InstitutionDefaults {
    private final JdbcClient jdbc;
    private final ObjectMapper mapper;

    public InstitutionDefaults(JdbcClient jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    public void install(UUID inst) {
        jdbc.sql("UPDATE institution SET settings = ?::jsonb WHERE id = ?").params("""
                {"attendance":{"correctionWindowHours":48,"lowAttendanceThreshold":75},
                 "fees":{"receiptPrefix":"RCPT"},"payments":{"orderExpiryMinutes":5},
                 "dashboard":{"defaultWidgets":["students","employees","fees","attendance","admissions","payroll","operations","automation"]}}""", inst).update();
        for (String[] lt : List.of(new String[]{"CL", "Casual leave", "12", "true"}, new String[]{"SL", "Sick leave", "10", "true"},
                new String[]{"EL", "Earned leave", "15", "true"}, new String[]{"ML", "Maternity leave", "182", "true"},
                new String[]{"PL", "Paternity leave", "15", "true"}, new String[]{"EM", "Emergency leave", "3", "true"},
                new String[]{"LWP", "Leave without pay", "365", "false"})) {
            jdbc.sql("INSERT INTO leave_type (institution_id, code, name, annual_quota, paid, carry_forward) VALUES (?,?,?,?,?,?)")
                    .params(inst, lt[0], lt[1], new java.math.BigDecimal(lt[2]), Boolean.parseBoolean(lt[3]), "EL".equals(lt[0])).update();
        }
        Object[][] components = {
                {"BASIC", "Basic salary", "EARNING", "FIXED", 0, true, false, 10},
                {"HRA", "House rent allowance", "EARNING", "PERCENT_OF_BASIC", 40, true, false, 20},
                {"CONV", "Conveyance allowance", "EARNING", "FIXED", 1600, true, false, 30},
                {"SPECIAL", "Special allowance", "EARNING", "FIXED", 0, true, false, 40},
                {"PF", "Provident fund (employee)", "DEDUCTION", "PF", 0, false, true, 100},
                {"ESI", "ESI (employee)", "DEDUCTION", "ESI", 0, false, true, 110},
                {"PT", "Professional tax", "DEDUCTION", "PROFESSIONAL_TAX", 0, false, true, 120}};
        for (Object[] c : components) {
            jdbc.sql("""
                    INSERT INTO salary_component (institution_id, code, name, kind, calc_type, default_value, prorated, statutory, sequence)
                    VALUES (?,?,?,?,?,?,?,?,?)""").params(inst, c[0], c[1], c[2], c[3], new java.math.BigDecimal(c[4].toString()), c[5], c[6], c[7]).update();
        }
        jdbc.sql("INSERT INTO payroll_settings (institution_id) VALUES (?)").param(inst).update();
        for (String[] ch : List.of(new String[]{"EMAIL", "SMTP"}, new String[]{"SMS", "MOCK_SMS"}, new String[]{"WHATSAPP", "MOCK_WHATSAPP"},
                new String[]{"IN_APP", "CAMPUSFLOW"}, new String[]{"PUSH", "MOCK_PUSH"})) {
            jdbc.sql("""
                    INSERT INTO channel_config (institution_id, channel, provider, enabled, sandbox, quiet_hours_start, quiet_hours_end)
                    VALUES (?,?,?,?,true,'21:00','07:00')""").params(inst, ch[0], ch[1], ch[0].equals("IN_APP") || ch[0].equals("EMAIL")).update();
        }
        WorkflowCatalogue.defaults().forEach(w -> jdbc.sql("""
                INSERT INTO automation_workflow (institution_id, code, name, description, trigger_type, trigger_config, conditions, actions, enabled)
                VALUES (?,?,?,?,?,?::jsonb,?::jsonb,?::jsonb,false)""")
                .params(inst, w.code(), w.name(), w.description(), w.triggerType(), mapper.writeValueAsString(w.triggerConfig()),
                        mapper.writeValueAsString(w.conditions()), mapper.writeValueAsString(w.actions())).update());
        WorkflowCatalogue.templates().forEach(t -> jdbc.sql("""
                INSERT INTO message_template (institution_id, code, name, channel, subject, body) VALUES (?,?,?,?,?,?)""")
                .params(inst, t[0], t[1], t[2], t[3], t[4]).update());
        for (String[] ic : List.of(new String[]{"RAZORPAY", "PAYMENT"}, new String[]{"ZOHO_CRM", "CRM"}, new String[]{"ZOHO_PEOPLE", "HR"},
                new String[]{"ZOHO_BOOKS", "ACCOUNTING"}, new String[]{"ZOHO_ANALYTICS", "ANALYTICS"}, new String[]{"WHATSAPP_CLOUD", "MESSAGING"},
                new String[]{"SMS_GATEWAY", "MESSAGING"}, new String[]{"SMTP", "MESSAGING"}, new String[]{"FCM_PUSH", "MESSAGING"},
                new String[]{"GOOGLE_WORKSPACE", "IDENTITY"}, new String[]{"MICROSOFT_ENTRA", "IDENTITY"})) {
            jdbc.sql("INSERT INTO integration_connection (institution_id, provider, category) VALUES (?,?,?)").params(inst, ic[0], ic[1]).update();
        }
    }
}

package com.campusflow.automation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class TemplateRendererTest {
    @Test
    void replacesKnownVariablesAndBlanksUnknownOnes() {
        String out = TemplateRenderer.render("Dear {{guardianName}}, {{ studentName }} was absent on {{date}}.{{missing}}",
                Map.of("guardianName", "Ms. Rao", "studentName", "Arnav", "date", "15 Dec"));
        assertThat(out).isEqualTo("Dear Ms. Rao, Arnav was absent on 15 Dec.");
    }

    @Test
    void valuesAreInsertedLiterally() {
        assertThat(TemplateRenderer.render("Amount: {{amt}}", Map.of("amt", "$1 \\ {{x}}"))).isEqualTo("Amount: $1 \\ {{x}}");
        assertThat(TemplateRenderer.render(null, Map.of())).isNull();
    }
}

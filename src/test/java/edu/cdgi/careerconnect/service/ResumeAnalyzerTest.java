package edu.cdgi.careerconnect.service;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ResumeAnalyzerTest {
    @Test
    void scoresClearContactSectionsReadableTextAndDates() {
        var result = ResumeAnalyzer.score("""
            Asha Student
            asha@example.test
            Education:
            MCA 2025. Studied software testing, relational data modeling and application design.
            Skills
            Java, Spring Boot, unit testing, SQL and API design.
            Projects:
            Built a student placement portal with search, moderation and reporting.
            Worked with a team of developers to build and review the application.
            """);
        assertThat(result.score()).isEqualTo(100);
        assertThat(result.points()).hasSize(6);
    }

    @Test
    void reportsMissingStructureAndUnreadableContent() {
        var result = ResumeAnalyzer.score("");
        assertThat(result.score()).isZero();
        assertThat(result.feedback()).hasSize(6);
    }
}

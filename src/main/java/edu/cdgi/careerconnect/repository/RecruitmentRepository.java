package edu.cdgi.careerconnect.repository;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import static edu.cdgi.careerconnect.exception.ApiException.missing;

@Repository
public class RecruitmentRepository {
    private final JdbcTemplate jdbc;
    public RecruitmentRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<Map<String, Object>> list(String sql, Object... values) {
        return jdbc.queryForList(sql, values);
    }

    public Map<String, Object> one(String sql, Object... values) {
        return list(sql, values).stream().findFirst().orElseThrow(() -> missing("Record not found."));
    }

    public int write(String sql, Object... values) {
        return jdbc.update(sql, values);
    }

    public long owner(String email) {
        return number(one("SELECT r.id FROM recruiters r JOIN accounts a ON a.id=r.account_id WHERE a.email=?", email), "id");
    }

    public Map<String, Object> application(String email, boolean recruiter, long id) {
        String owner = recruiter ? "r.account_id" : "s.account_id";
        return one("""
            SELECT ap.id, ap.student_id, j.recruiter_id, j.id AS job_id, j.title AS job_title,
                   j.company_name, j.skills AS required_skills, j.qualification AS required_qualification,
                   j.eligibility, ap.stage, ap.created_at, s.account_id AS student_account,
                   r.account_id AS recruiter_account, person.name AS student_name
            FROM job_applications ap JOIN jobs j ON j.id=ap.job_id
            JOIN recruiters r ON r.id=j.recruiter_id JOIN students s ON s.id=ap.student_id
            JOIN accounts person ON person.id=s.account_id JOIN accounts actor ON actor.id=
            """ + " " + owner + " WHERE ap.id=? AND actor.email=?", id, email);
    }

    public static long number(Map<String,Object> row, String key) {
        return ((Number) row.get(key)).longValue();
    }
}

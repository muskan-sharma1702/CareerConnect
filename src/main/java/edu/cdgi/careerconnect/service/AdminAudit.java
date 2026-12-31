package edu.cdgi.careerconnect.service;

import edu.cdgi.careerconnect.repository.RecruitmentRepository;
import org.springframework.stereotype.Service;

@Service
public class AdminAudit {
    private final RecruitmentRepository data;
    public AdminAudit(RecruitmentRepository data) { this.data = data; }

    public void append(long actor, String action, String target, long id, Object previous, Object updated, String reason) {
        data.write("""
            INSERT INTO admin_audit_logs(actor_id,action,target_type,target_id,previous_status,updated_status,reason,created_at)
            VALUES(?,?,?,?,?,?,?,UTC_TIMESTAMP(6))
            """, actor,action,target,id,previous == null ? null : previous.toString(),updated == null ? null : updated.toString(),reason);
    }
}

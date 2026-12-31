CREATE TABLE IF NOT EXISTS admin_preferences (
 account_id BIGINT PRIMARY KEY, phone VARCHAR(32), theme VARCHAR(8) NOT NULL DEFAULT 'DARK',
 notify BOOLEAN NOT NULL DEFAULT TRUE, photo MEDIUMBLOB,
 FOREIGN KEY(account_id) REFERENCES accounts(id) ON DELETE CASCADE
);
CREATE TABLE IF NOT EXISTS admin_platform_settings (
 id INT PRIMARY KEY, fee_minor INT NOT NULL DEFAULT 49900, support_email VARCHAR(254),
 retention_days INT NOT NULL DEFAULT 90
);
INSERT IGNORE INTO admin_platform_settings(id) VALUES (1);
CREATE TABLE IF NOT EXISTS admin_audit_logs (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, actor_id BIGINT NOT NULL, action VARCHAR(50) NOT NULL,
 target_type VARCHAR(40) NOT NULL,target_id BIGINT NOT NULL, previous_status VARCHAR(80), updated_status VARCHAR(80),
 reason VARCHAR(1000), created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY(actor_id) REFERENCES accounts(id), INDEX idx_audit_time(created_at)
);
CREATE TABLE IF NOT EXISTS platform_complaints (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, reporter_id BIGINT,
 category VARCHAR(32) NOT NULL, subject VARCHAR(140) NOT NULL, description VARCHAR(3000) NOT NULL,
 target_reference VARCHAR(250), evidence MEDIUMBLOB, evidence_type VARCHAR(32),
 priority VARCHAR(12) NOT NULL DEFAULT 'NORMAL', status VARCHAR(26) NOT NULL DEFAULT 'OPEN',
 resolution VARCHAR(1000), created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY(reporter_id) REFERENCES accounts(id) ON DELETE SET NULL, INDEX idx_complaint_status(status)
);
CREATE TABLE IF NOT EXISTS admin_messages (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, sender_id BIGINT, recipient_id BIGINT,
 topic VARCHAR(32) NOT NULL, subject VARCHAR(140) NOT NULL, body VARCHAR(3000) NOT NULL,
 attachment MEDIUMBLOB, attachment_type VARCHAR(32), read_at DATETIME(6),
 created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY(sender_id) REFERENCES accounts(id) ON DELETE SET NULL,
 FOREIGN KEY(recipient_id) REFERENCES accounts(id) ON DELETE SET NULL,
 INDEX idx_admin_message_recipient(recipient_id,read_at)
);
CREATE TABLE IF NOT EXISTS verification_cases (
 request_id BIGINT PRIMARY KEY, state VARCHAR(40) NOT NULL DEFAULT 'SUBMITTED',
 company_data JSON NOT NULL, contact_otp VARCHAR(254), payment_state VARCHAR(24) NOT NULL DEFAULT 'NOT_INITIATED',
 state_note VARCHAR(1000), updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY(request_id) REFERENCES recruiter_verifications(id) ON DELETE CASCADE
);
CREATE TABLE IF NOT EXISTS verification_files (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,request_id BIGINT NOT NULL, label VARCHAR(90) NOT NULL,
 media_type VARCHAR(40) NOT NULL, content MEDIUMBLOB NOT NULL, status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
 note VARCHAR(1000), created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY(request_id) REFERENCES recruiter_verifications(id) ON DELETE CASCADE, INDEX idx_verification_files(request_id)
);
CREATE TABLE IF NOT EXISTS verification_checks (
 request_id BIGINT NOT NULL, check_key VARCHAR(28) NOT NULL, status VARCHAR(20) NOT NULL,
 reviewer_id BIGINT NOT NULL, notes VARCHAR(1000), reviewed_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 PRIMARY KEY(request_id,check_key), FOREIGN KEY(request_id) REFERENCES recruiter_verifications(id) ON DELETE CASCADE,
 FOREIGN KEY(reviewer_id) REFERENCES accounts(id)
);
CREATE TABLE IF NOT EXISTS verification_appointments (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, request_id BIGINT NOT NULL,
 starts_at DATETIME(6) NOT NULL, meeting_url VARCHAR(500) NOT NULL,
 state VARCHAR(30) NOT NULL DEFAULT 'PROPOSED', notes VARCHAR(1000),
 FOREIGN KEY(request_id) REFERENCES recruiter_verifications(id) ON DELETE CASCADE,
 INDEX idx_case_appointment(request_id,starts_at)
);
CREATE TABLE IF NOT EXISTS platform_email_verifications (
 account_id BIGINT PRIMARY KEY, email VARCHAR(254) NOT NULL, mode VARCHAR(16) NOT NULL,
 verified_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY(account_id) REFERENCES accounts(id) ON DELETE CASCADE
);

INSERT IGNORE INTO verification_cases(request_id,state,company_data,payment_state)
SELECT id, CASE status WHEN 'VERIFIED' THEN 'APPROVED' WHEN 'REJECTED' THEN 'REJECTED' ELSE 'SUBMITTED' END,
       JSON_OBJECT(), IF(paid_at IS NULL,'PENDING','SUCCESSFUL')
FROM recruiter_verifications;

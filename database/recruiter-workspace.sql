CREATE TABLE IF NOT EXISTS recruiter_settings (
    recruiter_id BIGINT PRIMARY KEY,
    phone VARCHAR(32),
    notify BOOLEAN NOT NULL DEFAULT TRUE,
    logo MEDIUMBLOB,
    FOREIGN KEY (recruiter_id) REFERENCES recruiters(id) ON DELETE CASCADE
);
CREATE TABLE IF NOT EXISTS recruiter_job_views (
    job_id BIGINT NOT NULL,
    observed_on DATE NOT NULL,
    views BIGINT NOT NULL DEFAULT 1,
    PRIMARY KEY (job_id, observed_on),
    FOREIGN KEY (job_id) REFERENCES jobs(id) ON DELETE CASCADE
);
CREATE TABLE IF NOT EXISTS application_referrals (
    application_id BIGINT PRIMARY KEY,
    source VARCHAR(24) NOT NULL,
    FOREIGN KEY (application_id) REFERENCES job_applications(id) ON DELETE CASCADE
);
CREATE TABLE IF NOT EXISTS recruiter_interviews (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    application_id BIGINT NOT NULL UNIQUE,
    starts_at DATETIME(6) NOT NULL,
    mode VARCHAR(12) NOT NULL,
    venue VARCHAR(500) NOT NULL,
    cancelled BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (application_id) REFERENCES job_applications(id) ON DELETE CASCADE,
    INDEX idx_interview_start (starts_at)
);
CREATE TABLE IF NOT EXISTS application_messages (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    application_id BIGINT NOT NULL,
    sender VARCHAR(10) NOT NULL,
    body VARCHAR(2500) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    read_at DATETIME(6),
    FOREIGN KEY (application_id) REFERENCES job_applications(id) ON DELETE CASCADE,
    INDEX idx_message_thread (application_id, id)
);
CREATE TABLE IF NOT EXISTS company_announcements (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    recruiter_id BIGINT NOT NULL,
    title VARCHAR(140) NOT NULL,
    content VARCHAR(5000) NOT NULL,
    category VARCHAR(30) NOT NULL,
    image MEDIUMBLOB,
    approval VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    review_note VARCHAR(500),
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (recruiter_id) REFERENCES recruiters(id) ON DELETE CASCADE,
    INDEX idx_announcement_feed (approval, archived, created_at)
);
CREATE TABLE IF NOT EXISTS recruiter_verifications (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    recruiter_id BIGINT NOT NULL,
    company_name VARCHAR(140) NOT NULL,
    document MEDIUMBLOB NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    reference VARCHAR(64) UNIQUE,
    amount_minor INT NOT NULL,
    paid_at DATETIME(6),
    review_note VARCHAR(500),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (recruiter_id) REFERENCES recruiters(id) ON DELETE CASCADE,
    INDEX idx_verification_owner (recruiter_id, id)
);
CREATE TABLE IF NOT EXISTS workspace_notification_reads (
    account_id BIGINT NOT NULL,
    notice_key VARCHAR(128) NOT NULL,
    PRIMARY KEY (account_id, notice_key),
    FOREIGN KEY (account_id) REFERENCES accounts(id) ON DELETE CASCADE
);
CREATE TABLE IF NOT EXISTS recruiter_support_requests (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    recruiter_id BIGINT NOT NULL,
    subject VARCHAR(140) NOT NULL,
    body VARCHAR(3000) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'OPEN',
    response VARCHAR(3000),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (recruiter_id) REFERENCES recruiters(id) ON DELETE CASCADE
);

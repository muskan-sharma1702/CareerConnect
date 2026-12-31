-- Run with a schema owner in the existing CareerConnect database.
CREATE TABLE IF NOT EXISTS student_details (
    student_id BIGINT PRIMARY KEY,
    interests VARCHAR(500),
    experience VARCHAR(2000),
    FOREIGN KEY (student_id) REFERENCES students(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS student_documents (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    student_id BIGINT NOT NULL,
    slot VARCHAR(40) NOT NULL,
    certification_id BIGINT,
    issue_date DATE,
    filename VARCHAR(160),
    media_type VARCHAR(50),
    content MEDIUMBLOB,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    UNIQUE (student_id, slot),
    UNIQUE (certification_id),
    FOREIGN KEY (student_id) REFERENCES students(id) ON DELETE CASCADE,
    FOREIGN KEY (certification_id) REFERENCES student_certifications(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS student_notification_reads (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    student_id BIGINT NOT NULL,
    notification_key VARCHAR(110) NOT NULL,
    UNIQUE (student_id, notification_key),
    FOREIGN KEY (student_id) REFERENCES students(id) ON DELETE CASCADE
);

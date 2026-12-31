CREATE DATABASE IF NOT EXISTS careerconnect_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE careerconnect_db;

CREATE TABLE IF NOT EXISTS accounts (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL, updated_at DATETIME(6) NOT NULL,
  name VARCHAR(100) NOT NULL, email VARCHAR(254) NOT NULL UNIQUE,
  password_hash VARCHAR(60) NOT NULL, role ENUM('STUDENT','RECRUITER','ADMIN') NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  INDEX idx_account_role (role)
);

CREATE TABLE IF NOT EXISTS students (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL, updated_at DATETIME(6) NOT NULL,
  account_id BIGINT NOT NULL UNIQUE, phone VARCHAR(32), location VARCHAR(120),
  qualification VARCHAR(120), bio VARCHAR(1500),
  FOREIGN KEY (account_id) REFERENCES accounts(id)
);

CREATE TABLE IF NOT EXISTS recruiters (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL, updated_at DATETIME(6) NOT NULL,
  account_id BIGINT NOT NULL UNIQUE, company_name VARCHAR(140) NOT NULL,
  location VARCHAR(120), website VARCHAR(255), description VARCHAR(2000),
  FOREIGN KEY (account_id) REFERENCES accounts(id)
);

CREATE TABLE IF NOT EXISTS jobs (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL, updated_at DATETIME(6) NOT NULL,
  recruiter_id BIGINT NOT NULL, title VARCHAR(140) NOT NULL, company_name VARCHAR(140) NOT NULL,
  description VARCHAR(6000) NOT NULL, skills VARCHAR(1000) NOT NULL, eligibility VARCHAR(1500) NOT NULL,
  qualification VARCHAR(120) NOT NULL, location VARCHAR(120) NOT NULL,
  employment ENUM('INTERNSHIP','FULL_TIME','PART_TIME','CONTRACT') NOT NULL,
  salary VARCHAR(120), deadline DATE NOT NULL, approval ENUM('PENDING','APPROVED','REJECTED') NOT NULL,
  closed BOOLEAN NOT NULL DEFAULT FALSE, review_note VARCHAR(500),
  FOREIGN KEY (recruiter_id) REFERENCES recruiters(id),
  INDEX idx_job_visibility (approval, closed, deadline),
  INDEX idx_job_recruiter (recruiter_id, created_at)
);

CREATE TABLE IF NOT EXISTS job_applications (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL, updated_at DATETIME(6) NOT NULL,
  student_id BIGINT NOT NULL, job_id BIGINT NOT NULL,
  stage ENUM('APPLIED','UNDER_REVIEW','SHORTLISTED','INTERVIEW_SCHEDULED','SELECTED','REJECTED') NOT NULL,
  FOREIGN KEY (student_id) REFERENCES students(id),
  FOREIGN KEY (job_id) REFERENCES jobs(id),
  CONSTRAINT uq_student_job UNIQUE (student_id, job_id),
  INDEX idx_application_job (job_id, stage)
);

CREATE TABLE IF NOT EXISTS student_skills (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL, updated_at DATETIME(6) NOT NULL,
  student_id BIGINT NOT NULL, title VARCHAR(160) NOT NULL, level VARCHAR(100) NOT NULL,
  FOREIGN KEY (student_id) REFERENCES students(id),
  INDEX idx_student_skills_student (student_id)
);

CREATE TABLE IF NOT EXISTS student_education (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL, updated_at DATETIME(6) NOT NULL,
  student_id BIGINT NOT NULL, title VARCHAR(160) NOT NULL, institution VARCHAR(160) NOT NULL,
  graduation_year INT CHECK (graduation_year BETWEEN 1900 AND 2200),
  FOREIGN KEY (student_id) REFERENCES students(id),
  INDEX idx_student_education_student (student_id)
);

CREATE TABLE IF NOT EXISTS student_projects (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL, updated_at DATETIME(6) NOT NULL,
  student_id BIGINT NOT NULL, title VARCHAR(160) NOT NULL, description VARCHAR(1200) NOT NULL,
  FOREIGN KEY (student_id) REFERENCES students(id),
  INDEX idx_student_projects_student (student_id)
);

CREATE TABLE IF NOT EXISTS student_certifications (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL, updated_at DATETIME(6) NOT NULL,
  student_id BIGINT NOT NULL, title VARCHAR(160) NOT NULL, issuer VARCHAR(160) NOT NULL,
  credential_year INT CHECK (credential_year BETWEEN 1900 AND 2200),
  FOREIGN KEY (student_id) REFERENCES students(id),
  INDEX idx_student_certifications_student (student_id)
);

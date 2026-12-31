package edu.cdgi.careerconnect.entity;

public final class Types {
    private Types() {}

    public enum Role { STUDENT, RECRUITER, ADMIN }
    public enum Approval { PENDING, APPROVED, REJECTED }
    public enum Employment { INTERNSHIP, FULL_TIME, PART_TIME, CONTRACT }
    public enum Stage { APPLIED, UNDER_REVIEW, SHORTLISTED, INTERVIEW_SCHEDULED, SELECTED, REJECTED }
    public enum Availability { OPEN, CLOSED, EXPIRED }
}

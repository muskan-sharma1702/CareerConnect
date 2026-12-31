"""Exercise the recruiter workspace against a dedicated test schema."""
import argparse
from datetime import datetime, timedelta, timezone
import os
from pathlib import Path
from urllib.parse import urlencode
import uuid

from api_workflow import Client, listing, local_code, register
from student_upgrade_smoke import png_image, sample_pdf, upload


def run(url, browser_accounts):
    recruiter, admin, student, other, guest = [Client(url) for _ in range(5)]
    tag = uuid.uuid4().hex[:8]
    password = os.getenv("CC_TEST_RECRUITER_PASSWORD", uuid.uuid4().hex)
    student_password = os.getenv("CC_TEST_STUDENT_PASSWORD", uuid.uuid4().hex)
    recruiter_email = f"recruiter-upgrade-{tag}@example.test"
    student_email = f"candidate-upgrade-{tag}@example.test"
    admin.login(os.environ["ADMIN_EMAIL"], os.environ["ADMIN_PASSWORD"])
    for client, role, email, name, secret in [
        (recruiter, "recruiter", recruiter_email, "Workspace Recruiter", password),
        (other, "recruiter", f"other-{tag}@example.test", "Other Recruiter", password),
        (student, "student", student_email, "Asha Candidate", student_password)
    ]:
        register(client, role, email, secret, name)
        client.login(email, secret)

    workspace = "/api/recruiter/workspace"
    moderation = "/api/admin/recruitment"
    student_api = "/api/student"
    student.send(student_api + "/profile", "PUT", {"name": "Asha Candidate", "phone": "+91 90000 00000",
        "location": "Indore, Madhya Pradesh", "qualification": "MCA", "bio": "Software placement candidate"})
    student.send(student_api + "/profile/SKILLS", "POST", {"title": "Java", "detail": "Experienced"})
    student.send(student_api + "/portfolio/details", "PUT", {"experience": "Built and tested a campus application during my 2025 internship."}, 204)
    png = png_image()
    pdf = sample_pdf()
    upload(student, student_api + "/portfolio/photo", {}, file=("photo.png", "image/png", png))
    upload(student, student_api + "/portfolio/resume", {}, file=("resume.pdf", "application/pdf", pdf))
    upload(recruiter, workspace + "/logo", {}, file=("logo.png", "image/png", png))
    recruiter.send(workspace + "/settings", "PUT", {"phone": "+91 90000 00001", "notifyEnabled": False}, 204)
    assert recruiter.send(workspace + "/settings")["phone"] == "+91 90000 00001"
    recruiter.send(workspace + "/settings", "PUT", {"phone": "+91 90000 00001", "notifyEnabled": True}, 204)
    company = recruiter.send(workspace + "/identity")
    company_id = company["id"]
    assert guest.send(f"/api/public/companies/{company_id}/logo", raw=True).startswith(b"\x89PNG")
    assert not company["verified"]

    job_data = {**listing("Recruiter engagement " + tag), "skills": "Java", "eligibility": "MCA with internship experience"}
    job = recruiter.send("/api/recruiter/jobs", "POST", job_data)
    job_id = job["id"]
    stats = recruiter.send(workspace)
    assert stats["stats"]["Pending approvals"] == 1
    assert stats["jobs"][0]["approval"] == "PENDING"
    recruiter.send(f"/api/recruiter/jobs/{job_id}", "PUT", {**job_data, "description": "Maintain internal Java services"})
    admin_workspace = admin.send("/api/admin/workspace/platform", check=False) == 200
    if admin_workspace:
        from admin_upgrade_smoke import verify
        verified_case = verify(admin, recruiter, recruiter_email)
    admin.send(f"/api/admin/jobs/{job_id}/approval", "PUT", {"approval": "APPROVED"})
    student.send(f"/api/jobs/{job_id}?source=LINKEDIN")
    student.send(f"/api/jobs/{job_id}?source=DIRECT")
    applied = student.send(student_api + f"/jobs/{job_id}/applications", "POST")
    application_id = applied["id"]
    history = recruiter.send(workspace + "/candidates")
    candidate = next(row for row in history if row["id"] == application_id)
    assert candidate["source"] == "LINKEDIN" and candidate["qualified"], candidate
    assert candidate["ats"] == 100 and candidate["experienceRating"] == 100, candidate
    assert candidate["match"] == 100 and candidate["completion"] > 0
    assert candidate["email"] == student_email and candidate["location"] == "Indore, Madhya Pradesh"
    assert recruiter.send(workspace + f"/candidates/{application_id}/resume", raw=True) == pdf
    assert recruiter.send(workspace + f"/candidates/{application_id}/photo", raw=True).startswith(b"\x89PNG")
    other.send(workspace + f"/candidates/{application_id}/resume", check=404)
    stats = recruiter.send(workspace)
    assert stats["stats"]["Total applicants"] == 1 and stats["stats"]["Qualified candidates"] == 1
    assert stats["stats"]["Active jobs"] == 1 and stats["weekly"]["Total applicants"] == 1
    assert stats["sources"]["LINKEDIN"] == 1
    assert stats["recent"][0]["id"] == application_id
    assert stats["jobs"][0]["views"] == 1 and stats["jobs"][0]["applicants"] == 1
    recruiter.send(f"/api/recruiter/applications/{application_id}/stage", "PUT", {"stage": "SHORTLISTED"})
    assert recruiter.send(workspace)["stages"]["SHORTLISTED"] == 1

    recruiter_hiring = "/api/recruiter/hiring"
    student_hiring = "/api/student/hiring"
    thread = f"/threads/{application_id}"
    recruiter.send(recruiter_hiring + thread, "POST", {"body": "Please share your availability."}, 204)
    assert student.send(student_hiring + "/threads")[0]["unread"] == 1
    assert student.send(student_hiring + thread)[0]["sender"] == "RECRUITER"
    student.send(student_hiring + thread + "/read", "POST", check=204)
    assert student.send(student_hiring + "/threads")[0]["unread"] == 0
    student.send(student_hiring + thread, "POST", {"body": "I am available on Monday."}, 204)
    other.send(recruiter_hiring + thread, check=404)
    interview = f"/interviews/{application_id}"
    starts = (datetime.now(timezone.utc) + timedelta(days=1)).isoformat()
    schedule = {"startsAt": starts, "mode": "ONLINE", "venue": "https://example.test/meeting"}
    student.send(student_hiring + interview, "PUT", schedule, 403)
    recruiter.send(recruiter_hiring + interview, "PUT", schedule, 204)
    assert student.send(student_hiring + "/interviews")[0]["venue"] == schedule["venue"]
    recruiter.send(recruiter_hiring + interview, "PUT", {**schedule, "mode": "OFFLINE", "venue": "Campus seminar hall"}, 204)
    assert student.send(student_api + "/dashboard")["counts"]["INTERVIEW_SCHEDULED"] == 1
    recruiter.send(recruiter_hiring + interview, "DELETE", check=204)
    assert student.send(student_hiring + "/interviews")[0]["cancelled"]

    post = {"title": "Hiring notice " + tag, "content": "Join our campus drive.", "category": "HIRING"}
    upload(recruiter, workspace + "/announcements", post, file=("photo.png", "image/png", png), file_field="image")
    post_id = recruiter.send(workspace + "/announcements")[0]["id"]
    guest.send(f"/api/public/announcements/{post_id}/image", check=404)
    admin.send(f"{moderation}/announcements/{post_id}/image", raw=True)
    admin.send(f"{moderation}/announcements/{post_id}", "PUT", {"decision": "APPROVED"}, 204)
    assert any(item["id"] == post_id for item in guest.send("/api/public/announcements"))
    upload(recruiter, workspace + f"/announcements/{post_id}", {**post, "content": "Bring a resume."})
    assert not any(item["id"] == post_id for item in guest.send("/api/public/announcements"))
    admin.send(f"{moderation}/announcements/{post_id}", "PUT", {"decision": "REJECTED", "note": "Add a time."}, 204)
    admin.send(f"{moderation}/announcements/{post_id}", "PUT", {"decision": "APPROVED"}, 204)

    if not admin_workspace:
        upload(recruiter, workspace + "/verification", {}, file=("company.pdf", "application/pdf", pdf))
    request = recruiter.send(workspace + "/verification")[0]
    request_id = request["id"]
    if not admin_workspace:
        assert request["status"] == "PENDING"
        admin.send(f"{moderation}/verification/{request_id}", "PUT", {"decision": "APPROVED"}, 409)
        other.send(workspace + f"/verification/{request_id}/pay", "POST", check=409)
        recruiter.send(workspace + f"/verification/{request_id}/pay", "POST", check=204)
        assert recruiter.send(workspace + "/verification")[0]["status"] == "PAID"
        assert not recruiter.send(workspace + "/identity")["verified"]
        admin.send(f"{moderation}/verification/{request_id}", "PUT", {"decision": "APPROVED"}, 204)
    else:
        assert request_id == verified_case and request["status"] == "VERIFIED"
    assert b"no money transferred" in recruiter.send(workspace + f"/verification/{request_id}/receipt", raw=True)
    assert admin.send(f"{moderation}/verification/{request_id}/document", raw=True) == pdf
    assert guest.send(f"/api/jobs/{job_id}/company")["verified"]
    assert any(item["id"] == post_id and item["verified"] for item in guest.send("/api/public/announcements"))

    notices = recruiter.send(workspace + "/notifications")
    for prefix in ("APP:", "JOB:", "PAY:", "POST:", "MSG:"):
        assert any(item["key"].startswith(prefix) and item["unread"] for item in notices), notices
    recruiter.send(workspace + "/notifications/read", "POST", check=204)
    assert all(not notice["unread"] for notice in recruiter.send(workspace + "/notifications"))
    recruiter.send(workspace + "/support", "POST", {"subject": "Support " + tag, "body": "Test support request."}, 204)
    ticket = recruiter.send(workspace + "/support")[0]
    admin.send(moderation + f"/support/{ticket['id']}", "PUT", {"response": "Request reviewed."}, 204)
    assert recruiter.send(workspace + "/support")[0]["response"] == "Request reviewed."

    new_email = f"recruiter-updated-{tag}@example.test"
    code = local_code(recruiter, workspace + "/email/otp", new_email)
    recruiter.send(workspace + "/email", "PUT", {"email": new_email, "code": code, "currentPassword": password}, 204)
    recruiter.login(recruiter_email, password, 401)
    recruiter.login(new_email, password)
    recruiter.send(f"/api/recruiter/jobs/{job_id}/close", "POST", check=200)
    assert recruiter.send(workspace)["jobs"][0]["availability"] == "CLOSED"
    if browser_accounts:
        browser_accounts.write_text(student_email + "\n" + new_email, encoding="utf-8")
    else:
        recruiter.send(workspace + f"/announcements/{post_id}", "DELETE", check=204)
        recruiter.send(workspace + "/account", "DELETE", {"confirmation": "no", "currentPassword": password}, 400)
        recruiter.send(workspace + "/account", "DELETE", {"confirmation": "DELETE", "currentPassword": password}, 204)
        recruiter.login(new_email, password, 401)
        assert student.send(student_api + "/applications")[0]["id"] == application_id
        guest.send(f"/api/public/companies/{company_id}", check=404)
    print("Recruiter workspace passed: jobs, candidate screening/ownership, referrals/views, interviews, messages, moderation, demo payments, badge, notifications, support, and account settings.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", default="http://127.0.0.1:8098")
    parser.add_argument("--browser-accounts", type=Path)
    args = parser.parse_args()
    run(args.base, args.browser_accounts)

"""Run a real HTTP workflow against an authorized local CareerConnect database."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import datetime
from http.cookiejar import CookieJar
import json
import os
from pathlib import Path
import secrets
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import HTTPCookieProcessor, Request, build_opener
import uuid
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError


class Client:
    def __init__(self, base):
        self.base = base.rstrip("/")
        self.http = build_opener(HTTPCookieProcessor(CookieJar()))

    def send(self, path, method="GET", data=None, check=True, use_csrf=True, as_form=False, raw=False, content_type=None):
        headers = {"Accept": "application/json"}
        if method != "GET" and use_csrf:
            token = self.send("/api/auth/csrf")
            headers[token["headerName"]] = token["token"]
        body = None
        if data is not None:
            headers["Content-Type"] = content_type or ("application/x-www-form-urlencoded" if as_form else "application/json")
            body = data if isinstance(data, bytes) else (urlencode(data) if as_form else json.dumps(data)).encode()
        request = Request(self.base + path, data=body, headers=headers, method=method)
        try:
            response = self.http.open(request, timeout=12)
        except HTTPError as error:
            response = error
        with response:
            content = response.read()
            if check is False:
                return response.status
            payload = content if raw else json.loads(content) if content else None
            expected = {"GET": 200, "POST": 201, "PUT": 200, "DELETE": 204}[method] if check is True else check
            assert response.status == expected, (method, path, expected, response.status, payload)
            return payload

    def login(self, email, password, check=204):
        return self.send("/api/auth/login", "POST", {"email": email, "password": password}, check, as_form=True)


def placement_date():
    try:
        now = datetime.datetime.now(ZoneInfo("Asia/Kolkata"))
    except ZoneInfoNotFoundError:
        now = datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=5, minutes=30)))
    return now.date()


def register(client, role, email, password, name):
    data = {"email": email, "password": password, "name": name}
    if role == "recruiter":
        data["companyName"] = "Northstar Labs (fictional)"
    elif role == "student":
        data["phone"] = "+91 90000 00000"
        data["code"] = local_code(client, "/api/auth/register/student/otp", email)
    return client.send("/api/auth/register/" + role, "POST", data)


def local_code(client, endpoint, email):
    delivery = client.send(endpoint, "POST", {"email": email}, 200)
    assert delivery["mode"] == "local-demo"
    return Path(delivery["file"]).read_text(encoding="utf-8").strip()


def listing(title):
    return dict(title=title, companyName="Northstar Labs (fictional)", description="Help maintain internal Java tools.",
                skills="Java, SQL", eligibility="Current or recent MCA students", qualification="MCA",
                location="Indore", employment="INTERNSHIP", salary="INR 15,000 per month",
                deadline=str(placement_date() + datetime.timedelta(days=30)))


def verify_persistence(base, file):
    state = json.loads(file.read_text(encoding="utf-8"))
    student, recruiter = Client(base), Client(base)
    student.login(state["student"], os.environ["CC_TEST_STUDENT_PASSWORD"])
    recruiter.login(state["recruiter"], os.environ["CC_TEST_RECRUITER_PASSWORD"])
    assert student.send("/api/student/profile")["education"][0]["title"] == "MCA"
    entries = student.send("/api/student/applications")
    assert any(entry["jobId"] == state["job"] and entry["stage"] == "SELECTED" for entry in entries)
    jobs = recruiter.send("/api/recruiter/jobs")
    assert any(job["id"] == state["job"] and job["availability"] == "CLOSED" for job in jobs)
    print("Verified saved profile, closed job, and selected application using new login sessions.")


def workflow(args):
    admin, student, recruiter, other, guest = [Client(args.base) for _ in range(5)]
    suffix = uuid.uuid4().hex[:8]
    student_email = f"mca-student-{suffix}@example.test"
    recruiter_email = f"campus-recruiter-{suffix}@example.test"
    other_email = f"other-recruiter-{suffix}@example.test"
    student_password = os.getenv("CC_TEST_STUDENT_PASSWORD") or secrets.token_urlsafe(18)
    initial_password = student_password if args.demo else secrets.token_urlsafe(18)
    recruiter_password = os.getenv("CC_TEST_RECRUITER_PASSWORD") or secrets.token_urlsafe(18)
    admin.login(os.environ["ADMIN_EMAIL"], os.environ["ADMIN_PASSWORD"])
    assert admin.send("/api/auth/me")["role"] == "ADMIN"
    assert guest.send("/api/student/profile", check=False) == 401
    guest.send("/api/auth/register/student", "POST", {}, 403, use_csrf=False)
    guest.send("/api/auth/register/admin", "POST", {}, 401)
    guest.send("/api/auth/register/student", "POST", {"email": "bad"}, 400)
    registered = register(student, "student", student_email, initial_password, "Asha Verma (fictional)")
    assert registered["role"] == "STUDENT" and "passwordHash" not in registered
    register(recruiter, "recruiter", recruiter_email, recruiter_password, "Dev Mehta (fictional)")
    register(other, "recruiter", other_email, recruiter_password, "Anita Shah (fictional)")
    student.login(student_email, "incorrect-password", 401)
    student.login(student_email.upper(), initial_password)
    recruiter.login(recruiter_email, recruiter_password)
    other.login(other_email, recruiter_password)
    if admin.send("/api/admin/workspace/platform", check=False) == 200:
        from admin_upgrade_smoke import verify
        verify(admin, recruiter, recruiter_email)
    student.send("/api/admin/overview", check=403)
    recruiter.send("/api/student/profile", check=403)
    student.send("/api/student/profile", "PUT", {"name": "Asha Verma (fictional)", "qualification": "MCA",
                                              "phone": "+91 90000 00000"})
    recruiter.send("/api/recruiter/profile", "PUT", {"name": "Dev Mehta", "companyName": "Northstar Labs (fictional)",
                                                        "location": "Indore", "description": "A fictional software company."})
    assert recruiter.send("/api/recruiter/profile")["location"] == "Indore"
    for section, title, detail in [
        ("SKILLS", "Java", "Intermediate"), ("EDUCATION", "MCA", "CDGI"),
        ("PROJECTS", "Campus portal", "A student portal"), ("CERTIFICATIONS", "Java fundamentals", "Example Institute")
    ]:
        path = "/api/student/profile/" + section
        item = student.send(path, "POST", {"title": title, "detail": detail, "year": 2026})
        student.send(path + "/" + str(item["id"]), "PUT", {"title": title, "detail": detail + " · Updated", "year": 2026})
        if section == "PROJECTS" and not args.demo:
            student.send(path + "/" + str(item["id"]), "DELETE")
    assert student.send("/api/student/profile")["education"][0]["title"] == "MCA"

    title = f"Graduate Software Intern {suffix}"
    data = listing(title)
    past = {**data, "deadline": str(placement_date() - datetime.timedelta(days=1))}
    recruiter.send("/api/recruiter/jobs", "POST", past, 400)
    job = recruiter.send("/api/recruiter/jobs", "POST", data)
    job_id = job["id"]
    admin_job = f"/api/admin/jobs/{job_id}/approval"
    recruiter_job = f"/api/recruiter/jobs/{job_id}"
    student_apply = f"/api/student/jobs/{job_id}/applications"
    assert job["approval"] == "PENDING"
    guest.send(f"/api/jobs/{job_id}", check=404)
    student.send(student_apply, "POST", check=409)
    other.send(recruiter_job, "PUT", data, 404)
    other.send(recruiter_job + "/applications", check=404)
    admin.send(admin_job, "PUT", {"approval": "REJECTED", "note": "Clarify expectations."})
    assert recruiter.send("/api/recruiter/jobs")[0]["approval"] == "REJECTED"
    student.send(student_apply, "POST", check=409)
    edited = recruiter.send(recruiter_job, "PUT", {**data, "description": "Build and test internal Java tools."})
    assert edited["approval"] == "PENDING"
    admin.send(admin_job, "PUT", {"approval": "APPROVED", "note": "Reviewed by placement office."})
    visible = guest.send("/api/jobs?" + urlencode({"title": title, "company": "Northstar", "location": "Indore",
                                                    "employment": "INTERNSHIP", "skills": "SQL"}))
    assert any(job["id"] == job_id and job["reviewNote"] is None for job in visible)
    assert guest.send("/api/jobs?" + urlencode({"title": "%"})) == []

    alternate = Client(args.base)
    alternate.login(student_email, initial_password)
    with ThreadPoolExecutor(max_workers=2) as pool:
        outcomes = list(pool.map(lambda client: client.send(student_apply, "POST", check=False), [student, alternate]))
    assert sorted(outcomes) == [201, 409], outcomes
    entry = recruiter.send(recruiter_job + "/applications")[0]
    applicant = f"/api/recruiter/applications/{entry['id']}"
    assert recruiter.send(applicant + "/profile")["account"]["email"] == student_email
    other.send(applicant + "/profile", check=404)
    other.send(applicant + "/stage", "PUT", {"stage": "SELECTED"}, 404)
    recruiter.send(applicant + "/stage", "PUT", {"stage": "INVALID"}, 400)
    for stage in ["UNDER_REVIEW", "SHORTLISTED", "INTERVIEW_SCHEDULED", "SELECTED"]:
        recruiter.send(applicant + "/stage", "PUT", {"stage": stage})
        assert student.send("/api/student/applications")[0]["stage"] == stage
    assert student.send("/api/student/overview")["Selected"] == 1
    assert recruiter.send("/api/recruiter/overview")["Applications"] == 1
    assert admin.send("/api/admin/overview")["Applications"] >= 1
    account_path = f"/api/admin/accounts/{registered['id']}"

    if args.demo:
        for title in ["Junior QA Analyst", "Data Operations Intern"]:
            demo = recruiter.send("/api/recruiter/jobs", "POST", listing(f"{title} {suffix}"))
            admin.send(f"/api/admin/jobs/{demo['id']}/approval", "PUT", {"approval": "APPROVED"})
        print(f"Student login: {student_email} / {student_password}")
        print(f"Recruiter login: {recruiter_email} / {recruiter_password}")
        print("Three approved fictional opportunities are ready for the demo.")
        return

    recruiter.send(recruiter_job + "/close", "POST", check=200)
    guest.send(f"/api/jobs/{job_id}", check=404)
    student.send(student_apply, "POST", check=409)
    admin.send(account_path, "PUT", {"enabled": False, "reason": "Account restriction smoke test",
                                      "password": os.environ["ADMIN_PASSWORD"]})
    student.send("/api/student/profile", check=401)
    student.login(student_email, initial_password, 401)
    admin.send(account_path, "PUT", {"enabled": True, "reason": "Restore test account",
                                      "password": os.environ["ADMIN_PASSWORD"]})
    student.login(student_email, initial_password)
    student.send("/api/auth/password", "POST", {"currentPassword": "incorrect-password", "newPassword": student_password}, 400)
    student.send("/api/auth/password", "POST", {"currentPassword": initial_password, "newPassword": student_password}, 204)
    student.send("/api/auth/me", check=401)
    student.login(student_email, initial_password, 401)
    student.login(student_email, student_password)
    student.send("/api/auth/logout", "POST", check=204)
    student.send("/api/auth/me", check=401)
    if args.state:
        args.state.write_text(json.dumps({"student": student_email, "recruiter": recruiter_email, "job": job_id}), encoding="utf-8")
    print("HTTP workflow passed, including approval, ownership, concurrent duplicate prevention, status updates and account access.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", default="http://localhost:8080")
    parser.add_argument("--state", type=Path)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--demo", action="store_true", help="Leave open fictional postings and print demo credentials.")
    mode.add_argument("--verify-persistence", action="store_true", help="Read prior state and verify after restarting the server.")
    args = parser.parse_args()
    if args.verify_persistence:
        if not args.state:
            parser.error("--verify-persistence requires --state")
        verify_persistence(args.base, args.state)
    else:
        if args.state and not (os.getenv("CC_TEST_STUDENT_PASSWORD") and os.getenv("CC_TEST_RECRUITER_PASSWORD")):
            parser.error("Set both CC_TEST_STUDENT_PASSWORD and CC_TEST_RECRUITER_PASSWORD to reuse accounts after restart.")
        workflow(args)

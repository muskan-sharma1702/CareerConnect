"""Exercise the student upgrade against careerconnect_test with local OTP enabled."""
import argparse
import datetime
import os
import struct
import uuid
import zlib
from pathlib import Path

from api_workflow import Client, listing, local_code, placement_date, register


def upload(client, path, fields, expected=204, file=None, file_field="file"):
    boundary = uuid.uuid4().hex
    body = bytearray()
    for name, value in fields.items():
        body.extend(f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"\r\n\r\n{value}\r\n'.encode())
    if file:
        name, media, contents = file
        body.extend(f'--{boundary}\r\nContent-Disposition: form-data; name="{file_field}"; filename="{name}"\r\n'
                    f'Content-Type: {media}\r\n\r\n'.encode())
        body.extend(contents + b"\r\n")
    body.extend(f"--{boundary}--\r\n".encode())
    return client.send(path, "POST", bytes(body), expected, content_type="multipart/form-data; boundary=" + boundary)


def png_image():
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 1, 1, 8, 2, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(b"\0\x4f\x46\xe5")) + chunk(b"IEND", b""))


def sample_pdf():
    # Minimal valid text-based PDF fixture with a standard font.
    lines = ["Asha Student", "asha@example.test", "Education", "MCA in Computer Applications 2025",
             "Skills", "Java SQL Spring Testing", "Projects", "Built a placement platform that supports account security",
             "and helps students manage applications and recruiters find candidates.",
             "Worked on REST API testing and developed project documentation."]
    stream = "BT /F1 12 Tf 60 740 Td 16 TL " + " T* ".join(f"({line}) Tj" for line in lines) + " ET"
    items = [
        "<< /Type /Catalog /Pages 2 0 R >>",
        "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
        "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>",
        f"<< /Length {len(stream)} >>\nstream\n{stream}\nendstream",
        "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>"
    ]
    result = bytearray(b"%PDF-1.4\n")
    offsets = [0]
    for index, item in enumerate(items, start=1):
        offsets.append(len(result))
        result.extend(f"{index} 0 obj\n{item}\nendobj\n".encode())
    xref = len(result)
    result.extend(f"xref\n0 {len(offsets)}\n0000000000 65535 f \n".encode())
    for offset in offsets[1:]:
        result.extend(f"{offset:010d} 00000 n \n".encode())
    result.extend(f"trailer\n<< /Size {len(offsets)} /Root 1 0 R >>\nstartxref\n{xref}\n%%EOF\n".encode())
    return bytes(result)


def run(base, keep=None):
    student, admin, recruiter, other = [Client(base) for _ in range(4)]
    unique = uuid.uuid4().hex[:10]
    student_email = f"student-upgrade-{unique}@example.test"
    recruiter_email = f"recruiter-upgrade-{unique}@example.test"
    password = os.getenv("CC_TEST_STUDENT_PASSWORD", uuid.uuid4().hex)
    recruiter_password = os.getenv("CC_TEST_RECRUITER_PASSWORD", uuid.uuid4().hex)
    signup = "/api/auth/register/student"
    payload = {"name": "Asha Student", "email": student_email, "password": password, "phone": "+91 98765 43210"}
    student.send(signup, "POST", {**payload, "code": "123456"}, 400)
    code = local_code(student, signup + "/otp", student_email)
    student.send(signup, "POST", {**payload, "code": "000001" if code != "000001" else "000002"}, 400)
    other.send(signup, "POST", {**payload, "code": code}, 400)
    student.send(signup, "POST", {**payload, "code": code})
    student.send(signup, "POST", {**payload, "code": code}, 400)
    student.login(student_email, password)

    p = "/api/student"
    dashboard = p + "/dashboard"
    profile = p + "/profile"
    assert student.send(dashboard)["portfolio"]["completion"] == 27
    student.send(profile, "PUT", {"name": "Asha Student", "phone": "    "}, 400)
    student.send(profile, "PUT", {"name": "Asha Student", "phone": payload["phone"], "bio": "Placement candidate", "qualification": "MCA"})
    student.send(p + "/portfolio/details", "PUT", {"interests": "Java, testing", "experience": "QA internship"}, 204)
    for kind, title, detail in [("SKILLS", "Java", "Advanced"), ("EDUCATION", "MCA", "CDGI"), ("PROJECTS", "Placement tracker", "Spring Boot")]:
        student.send(profile + "/" + kind, "POST", {"title": title, "detail": detail, "year": 2025})

    upload(student, p + "/portfolio/photo", {}, 400, ("bad.png", "image/png", b"not an image"))
    upload(student, p + "/portfolio/photo", {}, file=("headshot.png", "image/png", png_image()))
    assert student.send(p + "/portfolio/photo", raw=True).startswith(b"\x89PNG")
    pdf = sample_pdf()
    cert = upload(student, p + "/portfolio/certificates", {"title": "Java Training", "issuer": "Demo Institute",
        "issueDate": str(placement_date())}, 201, ("certificate.pdf", "application/pdf", pdf))
    assert student.send(p + f"/portfolio/certificates/{cert['id']}/file", raw=True) == pdf
    upload(student, p + "/portfolio/resume", {}, file=("resume.pdf", "application/pdf", pdf))
    assert student.send(p + "/portfolio/resume", raw=True) == pdf
    result = student.send(p + "/portfolio/resume/ats")
    assert result["score"] == 100, result
    assert result["feedback"]
    view = student.send(dashboard)["portfolio"]
    assert view["completion"] == 100 and view["strength"]["percent"] == 64, view
    assert view["certificates"][str(cert["id"])]["issueDate"] == str(placement_date())

    register(recruiter, "recruiter", recruiter_email, recruiter_password, "Demo Recruiter")
    recruiter.login(recruiter_email, recruiter_password)
    admin.login(os.environ["ADMIN_EMAIL"], os.environ["ADMIN_PASSWORD"])
    if admin.send("/api/admin/workspace/platform", check=False) == 200:
        from admin_upgrade_smoke import verify
        verify(admin, recruiter, recruiter_email)
    posted = recruiter.send("/api/recruiter/jobs", "POST", {**listing("Java QA " + unique),
        "deadline": str(placement_date() + datetime.timedelta(days=2))})
    admin.send(f"/api/admin/jobs/{posted['id']}/approval", "PUT", {"approval": "APPROVED"})
    snapshot = student.send(dashboard)
    assert any(job["id"] == posted["id"] and "Java" in job["matches"] for job in snapshot["recommendations"]), snapshot["recommendations"]
    assert any(job["id"] == posted["id"] and job["daysLeft"] == 2 for job in snapshot["deadlines"])
    application = student.send(p + f"/jobs/{posted['id']}/applications", "POST")
    candidate = f"/api/recruiter/applications/{application['id']}"
    assert recruiter.send(candidate + "/profile")["portfolio"]["strength"]["percent"] == 64
    recruiter.send(candidate + "/stage", "PUT", {"stage": "SHORTLISTED"})
    current = student.send(dashboard)
    assert current["counts"]["SHORTLISTED"] == 1 and current["recent"][0]["id"] == application["id"]
    assert any(item["key"].startswith("APP:") and item["unread"] for item in current["notices"])
    student.send(p + "/notifications/read", "POST", check=204)
    assert all(not item["unread"] for item in student.send(dashboard)["notices"])
    recruiter.send(candidate + "/stage", "PUT", {"stage": "INTERVIEW_SCHEDULED"})
    assert any(item["key"].startswith("APP:") and item["unread"] for item in student.send(dashboard)["notices"])

    new_email = f"updated-{unique}@example.test"
    change = p + "/account/email"
    change_code = local_code(student, change + "/otp", new_email)
    student.send(change, "PUT", {"email": new_email, "currentPassword": password, "code": change_code}, 204)
    student.send("/api/auth/me", check=401)
    student.login(student_email, password, 401)
    student.login(new_email, password)
    assert student.send(profile)["account"]["email"] == new_email
    student.send(p + "/account", "DELETE", {"currentPassword": password, "confirmation": "no"}, 400)
    if keep:
        keep.write_text(new_email + "\n" + recruiter_email, encoding="utf-8")
    else:
        student.send(p + "/account", "DELETE", {"currentPassword": password, "confirmation": "DELETE"}, 204)
        student.login(new_email, password, 401)
        recruiter.send(candidate + "/profile", check=404)
    print("Student upgrade API passed:", "OTP, completion, uploads, ATS, recommendations, deadlines, counts, notifications, rating, and email change"
          + (", including permanent account deletion." if not keep else ". Browser test accounts retained."))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", default="http://127.0.0.1:8097")
    parser.add_argument("--keep-browser-accounts", type=Path)
    args = parser.parse_args()
    run(args.base, args.keep_browser_accounts)

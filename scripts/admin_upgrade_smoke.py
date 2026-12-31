"""Exercise administration and trust gating against a migrated test database."""
import argparse
from datetime import datetime, timedelta, timezone
import os
from pathlib import Path
import uuid
from api_workflow import Client, listing, local_code, register
from student_upgrade_smoke import png_image, sample_pdf, upload

BASE = "/api/admin/workspace"
CENTER = "/api/recruiter/verification-center"
RECRUITER = "/api/recruiter/workspace"
PASSWORD = os.environ.get("ADMIN_PASSWORD")
CHECKS = ("EMAIL","PHONE","COMPANY","WEBSITE","DOMAIN","ADDRESS","DOCUMENTS","HR_AUTHORIZATION","VIDEO_OR_ALTERNATIVE","PAYMENT")


def verify(admin, recruiter, contact, check_flow=False):
    upload(recruiter, RECRUITER + "/verification", {}, file=("registration.pdf","application/pdf",sample_pdf()))
    case = recruiter.send(CENTER)[0]
    cid = case["id"]
    path = f"{CENTER}/{cid}"
    verify_path = f"{BASE}/verification/{cid}"
    if check_flow:
        admin.send(verify_path,"PUT",{"state":"APPROVED","reason":"Attempt before review","password":PASSWORD},409)
    fields = dict(legalName=case["company_name"], displayName=case["company_name"], industry="Software",
        size="10–50", year="2015", description="Campus recruitment partner", domain="example.test", hrName="Asha HR",
        designation="HR Manager", contactEmail=contact, phone="+91 90000 00000", registeredAddress="Industrial area",
        officeAddress="Office campus", city="Indore", state="Madhya Pradesh", country="India", pin="452001",
        website="https://example.test", careers="https://example.test/careers")
    if check_flow:
        recruiter.send(path,"PUT",{"fields":{**fields,"website":"http://localhost/private"}},400)
    recruiter.send(path,"PUT",{"fields":fields},204)
    if check_flow:
        code=local_code(recruiter,path+"/otp",contact)
        recruiter.send(path+"/otp","PUT",{"email":contact,"code":code},204)
        assert recruiter.send(path)["contactOtp"]==contact
        starts=(datetime.now(timezone.utc)+timedelta(days=2)).isoformat()
        admin.send(verify_path+"/appointments","POST",{"startsAt":starts,"meetingUrl":"https://example.test/meeting","notes":"Manual review call"},204)
        slot=recruiter.send(path)["appointments"][0]["id"]
        recruiter.send(path+f"/appointments/{slot}","PUT",{"state":"ACCEPTED"},204)
        admin.send(verify_path+f"/appointments/{slot}","PUT",{"state":"COMPLETED","notes":"Reviewed by appointment"},204)
    recruiter.send(f"{RECRUITER}/verification/{cid}/pay","POST",check=204)
    assert not recruiter.send(RECRUITER+"/identity")["verified"]
    detail=admin.send(verify_path)
    assert detail["payment_state"]=="SUCCESSFUL"
    doc=detail["files"][0]["id"]
    assert admin.send(verify_path+f"/files/{doc}",raw=True).startswith(b"%PDF")
    admin.send(verify_path+f"/files/{doc}","PUT",{"status":"VERIFIED","notes":"Document reviewed"},204)
    for key in CHECKS:
        admin.send(verify_path+"/checks/"+key,"PUT",{"status":"VERIFIED","notes":"Test fixture manual review"},204)
    admin.send(verify_path,"PUT",{"state":"APPROVED","reason":"Manual review completed","password":PASSWORD},204)
    assert recruiter.send(RECRUITER+"/identity")["verified"]
    return cid


def run(url, state):
    admin,recruiter,student,guest=[Client(url) for _ in range(4)]
    admin.login(os.environ["ADMIN_EMAIL"],PASSWORD)
    key=uuid.uuid4().hex[:9]
    student_email=f"admin-test-student-{key}@example.test"
    recruiter_email=f"admin-test-recruiter-{key}@example.test"
    sp=os.environ.get("CC_TEST_STUDENT_PASSWORD",uuid.uuid4().hex)
    rp=os.environ.get("CC_TEST_RECRUITER_PASSWORD",uuid.uuid4().hex)
    s=register(student,"student",student_email,sp,"Admin Test Student")
    register(recruiter,"recruiter",recruiter_email,rp,"Admin Test Recruiter")
    student.login(student_email,sp)
    recruiter.login(recruiter_email,rp)
    student.send(BASE,check=403)
    student.send(BASE+"/table/students",check=403)
    guest.send(BASE+"/table/students",check=401)
    job=recruiter.send("/api/recruiter/jobs","POST",listing("Verification gated job "+key))
    job_path=f"{BASE}/jobs/{job['id']}"
    admin.send(job_path,"PUT",{"decision":"APPROVED"},409)
    guest.send(f"/api/jobs/{job['id']}",check=404)
    cid=verify(admin,recruiter,recruiter_email,True)
    student.send(f"{BASE}/verification/{cid}",check=403)
    admin.send(job_path,"PUT",{"decision":"REJECTED","reason":"Update requirements"},204)
    admin.send(job_path,"PUT",{"decision":"PENDING","reason":"Corrections requested"},204)
    admin.send(job_path,"PUT",{"decision":"APPROVED"},204)
    guest.send(f"/api/jobs/{job['id']}")
    application=student.send(f"/api/student/jobs/{job['id']}/applications","POST")
    recruiter.send(f"/api/recruiter/applications/{application['id']}/stage","PUT",{"stage":"SHORTLISTED"})
    views=admin.send(BASE)
    assert views["counts"]["Applications"]>=1
    assert any(row["id"]==application["id"] for row in admin.send(BASE+"/table/applications"))
    assert any(row["id"]==s["id"] and row["email_verification"]=="LOCAL_DEMO" for row in admin.send(BASE+"/table/students"))
    admin.send(BASE+f"/accounts/{s['id']}","PUT",{"enabled":False,"reason":"Test restriction","password":"wrong-password"},400)
    admin.send(BASE+f"/accounts/{s['id']}","PUT",{"enabled":False,"reason":"Test restriction","password":PASSWORD})
    student.send("/api/auth/me",check=401)
    admin.send(BASE+f"/accounts/{s['id']}","PUT",{"enabled":True,"reason":"Test restored","password":PASSWORD})
    student.login(student_email,sp)
    upload(student,"/api/platform/complaints",{"category":"FAKE_JOB","subject":"Review "+key,"description":"Test complaint","targetReference":str(job["id"])},
        file=("evidence.png","image/png",png_image()),file_field="evidence")
    complaint=admin.send(BASE+"/table/complaints")[0]
    assert admin.send(BASE+f"/complaints/{complaint['id']}/evidence",raw=True).startswith(b"\x89PNG")
    admin.send(BASE+f"/complaints/{complaint['id']}","PUT",{"status":"UNDER_INVESTIGATION","priority":"HIGH","reason":"Investigating"},204)
    admin.send(BASE+f"/complaints/{complaint['id']}","PUT",{"status":"RESOLVED","priority":"NORMAL","reason":"Closed after review"},204)
    upload(admin,"/api/platform/messages",{"recipient":s["id"],"subject":"Complaint response "+key,"body":"Review complete."},
        file=("summary.pdf","application/pdf",sample_pdf()),file_field="attachment")
    message=next(row for row in student.send("/api/platform/messages") if key in row["subject"])
    assert student.send(f"/api/platform/messages/{message['id']}/attachment",raw=True).startswith(b"%PDF")
    recruiter.send(f"/api/platform/messages/{message['id']}/attachment",check=404)
    student.send(f"/api/platform/messages/{message['id']}/read","POST",check=204)
    upload(recruiter,RECRUITER+"/announcements",{"title":"Admin approved "+key,"content":"Walk in drive","category":"WALK_IN"})
    post=recruiter.send(RECRUITER+"/announcements")[0]
    admin.send(BASE+f"/announcements/{post['id']}","PUT",{"decision":"APPROVED"},204)
    assert any(item["id"]==post["id"] for item in guest.send("/api/public/announcements"))
    admin.send(BASE+f"/verification/{cid}","PUT",{"state":"SUSPENDED","reason":"Test suspension","password":PASSWORD},204)
    assert not recruiter.send(RECRUITER+"/identity")["verified"]
    guest.send(f"/api/jobs/{job['id']}",check=404)
    assert not any(item["id"]==post["id"] for item in guest.send("/api/public/announcements"))
    admin.send(BASE+f"/verification/{cid}","PUT",{"state":"APPROVED","reason":"Test clearance","password":PASSWORD},204)
    keys={row["action"] for row in admin.send(BASE+"/table/audit")}
    assert {"CHANGE_VERIFICATION","MODERATE_JOB","ACCOUNT_STATUS","REVIEW_COMPLAINT","MODERATE_ANNOUNCEMENT"}<=keys
    note=next(item for item in admin.send(BASE+"/notifications") if item["unread"])
    from urllib.parse import quote
    admin.send(BASE+"/notifications/read?key="+quote(note["key"]),"POST",check=204)
    assert not next(item for item in admin.send(BASE+"/notifications") if item["key"]==note["key"])["unread"]
    assert admin.send(BASE+"/analytics")["pipeline"]
    assert b"Metric" in admin.send(BASE+"/export/csv",raw=True)
    assert admin.send(BASE+"/export/pdf",raw=True).startswith(b"%PDF")
    prefs=admin.send(BASE+"/preferences")
    admin.send(BASE+"/preferences","PUT",{"name":prefs["name"],"phone":prefs["phone"],"theme":"LIGHT","notifyEnabled":True},204)
    assert admin.send(BASE+"/preferences")["theme"]=="LIGHT"
    if state:
        admin.send(BASE+f"/verification/{cid}","PUT",{"state":"UNDER_REVIEW","reason":"Browser camera fixture"},204)
        state.write_text(student_email+"\n"+recruiter_email+"\n"+str(cid),encoding="utf-8")
    print("Admin workspace passed: role checks, verification and OTP, PDF review, appointments, demo payment, publishing gates, account controls, complaints, messages, notices, reports and audit.")

if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base",default="http://127.0.0.1:8099")
    parser.add_argument("--browser-accounts",type=Path)
    args=parser.parse_args()
    run(args.base,args.browser_accounts)

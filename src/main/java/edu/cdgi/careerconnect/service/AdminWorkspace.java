package edu.cdgi.careerconnect.service;

import edu.cdgi.careerconnect.dto.AdminApi.*;
import edu.cdgi.careerconnect.dto.Api.*;
import edu.cdgi.careerconnect.dto.StudentApi.Notice;
import edu.cdgi.careerconnect.entity.Types.Approval;
import edu.cdgi.careerconnect.repository.RecruitmentRepository;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import static edu.cdgi.careerconnect.exception.ApiException.*;
import static edu.cdgi.careerconnect.repository.RecruitmentRepository.number;

@Service
@Transactional
public class AdminWorkspace {
    private static final String VERIFIED = """
        EXISTS(SELECT 1 FROM recruiter_verifications v WHERE v.recruiter_id=r.id
        AND v.status='VERIFIED' AND BINARY v.company_name=BINARY r.company_name)
        """;
    private final RecruitmentRepository db;
    private final VerificationWorkspace verification;
    private final RecruitmentPublishing publishing;
    private final Placement placement;
    private final Accounts accounts;
    private final AdminAudit audit;
    private final PrivateFiles files;
    private final Clock clock;

    public AdminWorkspace(RecruitmentRepository db, VerificationWorkspace verification, RecruitmentPublishing publishing, Placement placement,
                         Accounts accounts, AdminAudit audit, PrivateFiles files, Clock clock) {
        this.db=db; this.verification=verification;this.publishing=publishing;this.placement=placement;
        this.accounts=accounts;this.audit=audit;this.files=files;this.clock=clock;
    }

    public List<Map<String,Object>> table(String view) {
        return switch(view) {
            case "students" -> db.list("""
                SELECT a.id,s.id AS student_id,a.name,a.email,s.phone,s.location,s.qualification,a.enabled,a.created_at,
                 COALESCE(e.mode,'LEGACY') AS email_verification,
                 (SELECT GROUP_CONCAT(k.title ORDER BY k.id SEPARATOR ', ') FROM student_skills k WHERE k.student_id=s.id) AS skills,
                 (SELECT GROUP_CONCAT(k.title ORDER BY k.id SEPARATOR ', ') FROM student_education k WHERE k.student_id=s.id) AS education,
                 (SELECT COUNT(*) FROM student_certifications k WHERE k.student_id=s.id) AS certifications,
                 d.experience, EXISTS(SELECT 1 FROM student_documents f WHERE f.student_id=s.id AND f.slot='PHOTO') AS photo,
                 EXISTS(SELECT 1 FROM student_documents f WHERE f.student_id=s.id AND f.slot='RESUME') AS resume,
                 ROUND(100 * ((TRIM(a.name)<>'')+(TRIM(a.email)<>'')+(COALESCE(TRIM(s.phone),'')<>'')+
                   EXISTS(SELECT 1 FROM student_documents f WHERE f.student_id=s.id AND f.slot='PHOTO')+
                   EXISTS(SELECT 1 FROM student_documents f WHERE f.student_id=s.id AND f.slot='RESUME')+
                   EXISTS(SELECT 1 FROM student_skills k WHERE k.student_id=s.id)+
                   EXISTS(SELECT 1 FROM student_education k WHERE k.student_id=s.id)+
                   EXISTS(SELECT 1 FROM student_projects k WHERE k.student_id=s.id)+
                   EXISTS(SELECT 1 FROM student_certifications k WHERE k.student_id=s.id)+
                   (COALESCE(TRIM(d.interests),'')<>'')+(COALESCE(TRIM(s.bio),'')<>'')) / 11) AS completion,
                 (SELECT COUNT(*) FROM job_applications ap WHERE ap.student_id=s.id) AS applications
                FROM students s JOIN accounts a ON a.id=s.account_id LEFT JOIN student_details d ON d.student_id=s.id
                LEFT JOIN platform_email_verifications e ON e.account_id=a.id AND e.email=a.email ORDER BY a.id DESC
                """);
            case "recruiters" -> db.list("""
                SELECT a.id,r.id AS recruiter_id,a.name,a.email,r.company_name,r.website,r.location,a.enabled,a.created_at,rs.phone,
                  rs.logo IS NOT NULL AS logo,
                """ + VERIFIED + """
                  AS verified, (SELECT COUNT(*) FROM jobs j WHERE j.recruiter_id=r.id AND j.approval='APPROVED'
                    AND NOT j.closed AND j.deadline>=?) AS active_jobs,
                  (SELECT COUNT(*) FROM jobs j JOIN job_applications ap ON ap.job_id=j.id WHERE j.recruiter_id=r.id) AS applicants,
                  (SELECT COALESCE(c.payment_state,v.status) FROM recruiter_verifications v LEFT JOIN verification_cases c ON c.request_id=v.id
                    WHERE v.recruiter_id=r.id ORDER BY v.id DESC LIMIT 1) AS payment_status,
                  (SELECT COALESCE(c.state,v.status) FROM recruiter_verifications v LEFT JOIN verification_cases c ON c.request_id=v.id
                    WHERE v.recruiter_id=r.id ORDER BY v.id DESC LIMIT 1) AS verification_status
                FROM recruiters r JOIN accounts a ON a.id=r.account_id LEFT JOIN recruiter_settings rs ON rs.recruiter_id=r.id
                ORDER BY a.id DESC
                """,LocalDate.now(clock));
            case "jobs" -> db.list("""
                SELECT j.id,j.title,j.company_name,a.name AS recruiter,r.id AS recruiter_id,j.location,j.employment,j.salary,j.skills,j.eligibility,
                    j.description,j.qualification,j.deadline,j.approval,j.review_note,j.closed,j.created_at,
                    (SELECT COUNT(*) FROM job_applications ap WHERE ap.job_id=j.id) AS applicants,
                """ + " a.enabled AND " + VERIFIED + """
                    AS verified FROM jobs j JOIN recruiters r ON r.id=j.recruiter_id JOIN accounts a ON a.id=r.account_id
                    ORDER BY j.id DESC
                """);
            case "applications" -> db.list("""
                SELECT ap.id,s.account_id,j.id AS job_id,j.recruiter_id,a.name AS student,j.title,j.company_name,s.qualification,
                    ap.stage,ap.created_at,ap.updated_at,i.cancelled,
                    DATE_FORMAT(i.starts_at,'%Y-%m-%dT%H:%i:%sZ') AS interview_time
                FROM job_applications ap JOIN jobs j ON j.id=ap.job_id JOIN students s ON s.id=ap.student_id
                JOIN accounts a ON a.id=s.account_id LEFT JOIN recruiter_interviews i ON i.application_id=ap.id ORDER BY ap.id DESC
                """);
            case "interviews" -> db.list("""
                SELECT i.id,'Recruitment' AS type,a.name AS candidate,j.company_name,i.mode,
                  DATE_FORMAT(i.starts_at,'%Y-%m-%dT%H:%i:%sZ') AS starts_at,
                  CASE WHEN i.cancelled THEN 'CANCELLED' WHEN i.starts_at < UTC_TIMESTAMP() THEN 'PAST' ELSE 'UPCOMING' END AS state
                FROM recruiter_interviews i JOIN job_applications ap ON ap.id=i.application_id JOIN jobs j ON j.id=ap.job_id
                JOIN students s ON s.id=ap.student_id JOIN accounts a ON a.id=s.account_id
                UNION ALL
                SELECT va.id,'Verification',a.name,r.company_name,'ONLINE',DATE_FORMAT(va.starts_at,'%Y-%m-%dT%H:%i:%sZ'),va.state
                FROM verification_appointments va JOIN recruiter_verifications v ON v.id=va.request_id
                JOIN recruiters r ON r.id=v.recruiter_id JOIN accounts a ON a.id=r.account_id ORDER BY starts_at DESC
                """);
            case "verification" -> verification.queue(null);
            case "payments" -> db.list("""
                SELECT v.id,v.reference,v.company_name,a.name AS recruiter,a.email,v.amount_minor,v.paid_at,v.created_at,
                  COALESCE(c.payment_state,CASE WHEN v.paid_at IS NULL THEN 'PENDING' ELSE 'SUCCESSFUL' END) AS payment_state,
                  'Local demo' AS method
                FROM recruiter_verifications v JOIN recruiters r ON r.id=v.recruiter_id JOIN accounts a ON a.id=r.account_id
                LEFT JOIN verification_cases c ON c.request_id=v.id ORDER BY v.id DESC
                """);
            case "announcements" -> publishing.posts("admin",null);
            case "support" -> publishing.support(null);
            case "complaints" -> db.list("""
                SELECT c.id,c.category,c.subject,c.description,c.target_reference,c.evidence IS NOT NULL AS evidence,c.priority,c.status,
                  c.resolution,c.created_at,a.name AS reporter,a.email,c.reporter_id FROM platform_complaints c
                  LEFT JOIN accounts a ON a.id=c.reporter_id ORDER BY c.id DESC
                """);
            case "audit" -> db.list("""
                SELECT l.id,l.actor_id,a.name AS administrator,l.action,l.target_type,l.target_id,l.previous_status,l.updated_status,
                  l.reason,l.created_at FROM admin_audit_logs l JOIN accounts a ON a.id=l.actor_id ORDER BY l.id DESC LIMIT 1000
                """);
            default -> throw missing("Unknown administration section.");
        };
    }

    public Map<String,Object> overview() {
        var users=db.one("""
            SELECT COUNT(*) AS total, COALESCE(SUM(role='STUDENT'),0) AS students,
               COALESCE(SUM(role='RECRUITER'),0) AS recruiters FROM accounts
            WHERE email NOT LIKE '%@invalid.example'
            """);
        var jobs=table("jobs");
        var applications=table("applications");
        var verification=table("verification");
        var payments=table("payments");
        var complaints=table("complaints");
        var recruiters=table("recruiters");
        long verified=recruiters.stream().filter(row->flag(row.get("verified"))&&flag(row.get("enabled"))).count();
        Map<String,Long> counts=new LinkedHashMap<>();
        counts.put("Total registered users",number(users,"total"));
        counts.put("Students",number(users,"students"));
        counts.put("Recruiters",number(users,"recruiters"));
        counts.put("Verified recruiters",verified);
        counts.put("Unverified recruiters",Math.max(0,number(users,"recruiters")-verified));
        counts.put("Pending verifications",verification.stream().filter(row -> !Set.of("APPROVED","REJECTED","REVOKED","SUSPENDED").contains(row.get("state"))).count());
        counts.put("Jobs",(long)jobs.size());
        counts.put("Active jobs",jobs.stream().filter(row -> flag(row.get("verified")) && !flag(row.get("closed")) &&
            "APPROVED".equals(row.get("approval")) && !LocalDate.parse(row.get("deadline").toString()).isBefore(LocalDate.now(clock))).count());
        counts.put("Pending job approvals",count(jobs,"approval","PENDING"));
        counts.put("Rejected jobs",count(jobs,"approval","REJECTED"));
        counts.put("Applications",(long)applications.size());
        counts.put("Shortlisted",count(applications,"stage","SHORTLISTED"));
        counts.put("Selected",count(applications,"stage","SELECTED"));
        counts.put("Scheduled interviews",count(table("interviews"),"state","UPCOMING"));
        counts.put("Announcements",(long)table("announcements").size());
        counts.put("Pending complaints",count(complaints,"status","OPEN")+count(complaints,"status","UNDER_INVESTIGATION"));
        counts.put("Demo fee revenue (paise)",payments.stream().filter(row->"SUCCESSFUL".equals(row.get("payment_state"))).mapToLong(row->number(row,"amount_minor")).sum());
        counts.put("Pending payments",count(payments,"payment_state","PENDING"));
        counts.put("Completed payments",count(payments,"payment_state","SUCCESSFUL"));
        counts.put("Refunded payments",count(payments,"payment_state","REFUNDED"));
        var growth=db.list("""
            SELECT role,
             SUM(created_at>=UTC_TIMESTAMP()-INTERVAL 1 DAY) AS day,
             SUM(created_at>=UTC_TIMESTAMP()-INTERVAL 7 DAY) AS week,
             SUM(created_at>=UTC_TIMESTAMP()-INTERVAL 30 DAY) AS month
            FROM accounts GROUP BY role
            """);
        return Map.of("counts",counts,"growth",growth,"widgets",Map.of(
            "students",recent(table("students")), "recruiters",recent(recruiters), "jobs",recent(jobs),
            "applications",recent(applications), "verification",recent(verification),"payments",recent(payments),
            "complaints",recent(complaints),"audit",recent(table("audit"))), "insights",analytics(null,null));
    }

    public Map<String,Object> analytics(LocalDate from,LocalDate to) {
        if(from!=null && to!=null && to.isBefore(from)) throw bad("End date must follow start date.");
        LocalDate first=from==null?LocalDate.of(1970,1,1):from;
        LocalDate last=to==null?LocalDate.now(clock):to;
        var jobs=db.list("SELECT DATE(created_at) AS day,COUNT(*) AS count FROM jobs WHERE DATE(created_at) BETWEEN ? AND ? GROUP BY day ORDER BY day",first,last);
        var users=db.list("SELECT DATE(created_at) AS day, role, COUNT(*) AS count FROM accounts WHERE DATE(created_at) BETWEEN ? AND ? GROUP BY day,role ORDER BY day",first,last);
        var pipeline=db.list("SELECT stage,COUNT(*) AS count FROM job_applications WHERE DATE(created_at) BETWEEN ? AND ? GROUP BY stage",first,last);
        var approval=db.list("SELECT approval,COUNT(*) AS count FROM jobs WHERE DATE(created_at) BETWEEN ? AND ? GROUP BY approval",first,last);
        var categories=db.list("SELECT employment,COUNT(*) AS count FROM jobs WHERE DATE(created_at) BETWEEN ? AND ? GROUP BY employment",first,last);
        var trends=db.list("SELECT DATE(created_at) AS day,COUNT(*) AS count FROM job_applications WHERE DATE(created_at) BETWEEN ? AND ? GROUP BY day ORDER BY day",first,last);
        var revenue=db.list("""
            SELECT DATE(v.paid_at) AS day,SUM(v.amount_minor) AS amount_minor FROM recruiter_verifications v
            LEFT JOIN verification_cases c ON c.request_id=v.id WHERE DATE(v.paid_at) BETWEEN ? AND ?
            AND (c.payment_state='SUCCESSFUL' OR c.payment_state IS NULL) GROUP BY day ORDER BY day
            """,first,last);
        var companies=db.list("""
            SELECT j.company_name,COUNT(*) AS count FROM job_applications ap JOIN jobs j ON j.id=ap.job_id
            WHERE DATE(ap.created_at) BETWEEN ? AND ? GROUP BY j.company_name ORDER BY count DESC LIMIT 20
            """,first,last);
        var place=db.list("""
            SELECT s.location,COUNT(*) AS count FROM job_applications ap JOIN students s ON s.id=ap.student_id
            WHERE DATE(ap.created_at) BETWEEN ? AND ? AND s.location IS NOT NULL
            GROUP BY s.location
            """,first,last);
        Map<String,Long> cities=new TreeMap<>(), states=new TreeMap<>();
        for(var item:place) {
            String[] location=item.get("location").toString().split(",");
            if(location.length>0) addLocation(cities,location[0],number(item,"count"));
            if(location.length>1) addLocation(states,location[1],number(item,"count"));
        }
        var complaints=db.list("SELECT status,COUNT(*) AS count FROM platform_complaints WHERE DATE(created_at) BETWEEN ? AND ? GROUP BY status",first,last);
        var verifications=db.list("""
            SELECT COALESCE(c.state,v.status) AS state,COUNT(*) AS count FROM recruiter_verifications v
            LEFT JOIN verification_cases c ON c.request_id=v.id WHERE DATE(v.created_at) BETWEEN ? AND ?
            GROUP BY COALESCE(c.state,v.status)
            """,first,last);
        var trust=db.list("""
            SELECT IF(a.enabled AND
            """+VERIFIED+"""
            ,'Verified','Unverified') AS label, COUNT(*) AS count FROM recruiters r JOIN accounts a ON a.id=r.account_id
            WHERE DATE(a.created_at) BETWEEN ? AND ? GROUP BY 1
            """,first,last);
        var transactions=db.list("""
            SELECT COALESCE(c.payment_state,IF(v.paid_at IS NULL,'PENDING','SUCCESSFUL')) AS state,
              COUNT(*) AS count,SUM(v.amount_minor) AS amount_minor FROM recruiter_verifications v LEFT JOIN verification_cases c ON c.request_id=v.id
            WHERE DATE(v.created_at) BETWEEN ? AND ? GROUP BY COALESCE(c.payment_state,IF(v.paid_at IS NULL,'PENDING','SUCCESSFUL'))
            """,first,last);
        return Map.ofEntries(Map.entry("users",users),Map.entry("jobs",jobs),Map.entry("pipeline",pipeline),Map.entry("approval",approval),
            Map.entry("employment",categories),Map.entry("applications",trends),Map.entry("revenue",revenue),Map.entry("companies",companies),
            Map.entry("cities",cities),Map.entry("states",states),Map.entry("complaints",complaints),Map.entry("verification",verifications),
            Map.entry("transactions",transactions),Map.entry("trust",trust));
    }

    public void moderateJob(String email,long id,Approval decision,String reason) {
        var old=db.one("SELECT approval FROM jobs WHERE id=? FOR UPDATE",id).get("approval");
        if(decision!=Approval.APPROVED && (reason==null || reason.isBlank())) throw bad("Enter a moderation reason.");
        if(decision==Approval.PENDING) db.write("UPDATE jobs SET approval='PENDING',review_note=?,updated_at=UTC_TIMESTAMP(6) WHERE id=?",reason,id);
        else placement.reviewJob(id,new Decision(decision,reason));
        audit.append(accounts.current(email).id(),"MODERATE_JOB","JOB",id,old,decision,reason);
    }

    public void close(String email,long id,String reason) {
        placement.closeJob(null,id);
        audit.append(accounts.current(email).id(),"CLOSE_JOB","JOB",id,"OPEN","CLOSED",reason);
    }

    public AccountView account(String email,long id,boolean enabled,String reason,String password) {
        accounts.confirmPassword(email,password);
        var old=db.one("SELECT enabled FROM accounts WHERE id=? FOR UPDATE",id).get("enabled");
        var updated=accounts.status(id,enabled);
        audit.append(accounts.current(email).id(),"ACCOUNT_STATUS","ACCOUNT",id,old,enabled,reason);
        return updated;
    }

    public void announcement(String email,long id,Approval decision,String reason) {
        var old=db.one("SELECT approval FROM company_announcements WHERE id=? FOR UPDATE",id).get("approval");
        if(decision!=Approval.APPROVED && (reason==null || reason.isBlank())) throw bad("Enter a moderation reason.");
        if(decision==Approval.PENDING) db.write("UPDATE company_announcements SET approval='PENDING',review_note=?,updated_at=UTC_TIMESTAMP(6) WHERE id=?",reason,id);
        else publishing.reviewPost(id,new edu.cdgi.careerconnect.dto.RecruitmentApi.Review(decision,reason));
        audit.append(accounts.current(email).id(),"MODERATE_ANNOUNCEMENT","ANNOUNCEMENT",id,old,decision,reason);
    }

    public void archive(String email,long id,String reason) {
        db.one("SELECT id FROM company_announcements WHERE id=? FOR UPDATE",id);
        db.write("UPDATE company_announcements SET archived=TRUE,review_note=?,updated_at=UTC_TIMESTAMP(6) WHERE id=?",reason,id);
        audit.append(accounts.current(email).id(),"ARCHIVE_ANNOUNCEMENT","ANNOUNCEMENT",id,"VISIBLE","ARCHIVED",reason);
    }

    public void submitReport(String email,Report report) {
        var file=files.read(report.evidence(),false);
        db.write("""
            INSERT INTO platform_complaints(reporter_id,category,subject,description,target_reference,evidence,evidence_type,created_at)
            VALUES(?,?,?,?,?,?,?,UTC_TIMESTAMP(6))
            """,accounts.current(email).id(),report.category().name(),report.subject().strip(),report.description().strip(),
            report.targetReference(),file==null?null:file.bytes(),file==null?null:file.type());
    }

    public void resolve(String email,long id,Resolve body) {
        var old=db.one("SELECT status FROM platform_complaints WHERE id=? FOR UPDATE",id);
        db.write("UPDATE platform_complaints SET status=?,priority=?,resolution=? WHERE id=?",body.status().name(),body.priority().name(),body.reason(),id);
        audit.append(accounts.current(email).id(),"REVIEW_COMPLAINT","COMPLAINT",id,old.get("status"),body.status(),body.reason());
    }

    public PrivateFiles.File evidence(long id) {
        var row=db.one("SELECT evidence,evidence_type FROM platform_complaints WHERE id=? AND evidence IS NOT NULL",id);
        return new PrivateFiles.File(row.get("evidence_type").toString(),(byte[])row.get("evidence"));
    }

    public List<Map<String,Object>> messages(String email) {
        long owner=accounts.current(email).id();
        return db.list("""
            SELECT m.id,m.subject,m.body,m.sender_id,m.recipient_id,m.attachment IS NOT NULL AS attachment,
              m.read_at,m.created_at,m.topic,s.name AS sender,r.name AS recipient,(m.sender_id=?) AS outgoing
            FROM admin_messages m LEFT JOIN accounts s ON s.id=m.sender_id LEFT JOIN accounts r ON r.id=m.recipient_id
            WHERE m.sender_id=? OR m.recipient_id=? ORDER BY m.id DESC
            """,owner,owner,owner);
    }

    public void message(String email,Message message) {
        var sender=accounts.current(email);
        var recipient=db.one("SELECT id,role FROM accounts WHERE id=? AND enabled",message.recipient());
        if(sender.id()==number(recipient,"id") || (sender.role()!=edu.cdgi.careerconnect.entity.Types.Role.ADMIN &&
            !"ADMIN".equals(recipient.get("role")))) throw bad("Choose an authorized recipient.");
        var file=files.read(message.attachment(),false);
        db.write("""
            INSERT INTO admin_messages(sender_id,recipient_id,topic,subject,body,attachment,attachment_type,created_at)
            VALUES(?,?,'ADMINISTRATIVE',?,?,?,?,UTC_TIMESTAMP(6))
            """,sender.id(),message.recipient(),message.subject().strip(),message.body().strip(),file==null?null:file.bytes(),file==null?null:file.type());
    }

    public void messageRead(String email,long id) {
        if(db.write("UPDATE admin_messages SET read_at=UTC_TIMESTAMP(6) WHERE id=? AND recipient_id=?",id,accounts.current(email).id())==0)
            throw missing("Message not found.");
    }

    public PrivateFiles.File attachment(String email,long id) {
        long owner=accounts.current(email).id();
        var row=db.one("SELECT attachment,attachment_type FROM admin_messages WHERE id=? AND attachment IS NOT NULL AND (sender_id=? OR recipient_id=?)",id,owner,owner);
        return new PrivateFiles.File(row.get("attachment_type").toString(),(byte[])row.get("attachment"));
    }

    public List<Map<String,Object>> administrators() { return db.list("SELECT id,name FROM accounts WHERE role='ADMIN' AND enabled ORDER BY id"); }

    public Map<String,Object> preferences(String email) {
        return db.one("""
            SELECT a.name,a.email,p.phone,COALESCE(p.theme,'DARK') AS theme,COALESCE(p.notify,TRUE) AS notify_enabled,p.photo IS NOT NULL AS photo
            FROM accounts a LEFT JOIN admin_preferences p ON p.account_id=a.id WHERE a.email=?
            """,email);
    }

    public void preferences(String email,Preference input) {
        long owner=accounts.current(email).id();
        if(input.phone()!=null && !input.phone().isBlank()) Accounts.validatePhone(input.phone());
        db.write("UPDATE accounts SET name=?,updated_at=UTC_TIMESTAMP(6) WHERE id=?",input.name().strip(),owner);
        db.write("""
            INSERT INTO admin_preferences(account_id,phone,theme,notify) VALUES(?,?,?,?) AS new
            ON DUPLICATE KEY UPDATE phone=new.phone,theme=new.theme,notify=new.notify
            """,owner,input.phone(),input.theme(),input.notifyEnabled());
    }

    public byte[] photo(String email) {
        return (byte[])db.one("SELECT photo FROM admin_preferences WHERE account_id=? AND photo IS NOT NULL",accounts.current(email).id()).get("photo");
    }

    public void photo(String email,MultipartFile input) {
        var photo=files.read(input,false);
        if(photo==null || !"image/png".equals(photo.type())) throw bad("Choose a PNG or JPEG profile photo.");
        db.write("INSERT INTO admin_preferences(account_id,photo) VALUES(?,?) AS new ON DUPLICATE KEY UPDATE photo=new.photo",
            accounts.current(email).id(),photo.bytes());
    }

    public Map<String,Object> platform() { return db.one("SELECT fee_minor,support_email,retention_days FROM admin_platform_settings WHERE id=1"); }

    public void platform(String email,Platform input) {
        accounts.confirmPassword(email,input.password());
        var old=platform();
        db.write("UPDATE admin_platform_settings SET fee_minor=?,support_email=?,retention_days=? WHERE id=1",
            input.feeMinor(),input.supportEmail(),input.retentionDays());
        audit.append(accounts.current(email).id(),"UPDATE_PLATFORM_SETTINGS","PLATFORM",1,old.get("fee_minor"),input.feeMinor(),"Updated fee, support contact or retention settings.");
    }

    public int purgeVideo(String email,String password) {
        accounts.confirmPassword(email,password);
        int days=(int)number(platform(),"retention_days");
        int removed=db.write("""
            DELETE f FROM verification_files f JOIN verification_cases c ON c.request_id=f.request_id
            WHERE f.media_type='video/webm' AND c.state IN ('APPROVED','REJECTED','REVOKED')
              AND f.created_at<UTC_TIMESTAMP()-INTERVAL ? DAY
            """,days);
        audit.append(accounts.current(email).id(),"PURGE_EXPIRED_VIDEO","PLATFORM",1,null,removed,"Manual evidence retention run.");
        return removed;
    }

    public List<Notice> notices(String email) {
        long account=accounts.current(email).id();
        var seen=new HashSet<>(db.list("SELECT notice_key FROM workspace_notification_reads WHERE account_id=?",account)
            .stream().map(row->row.get("notice_key").toString()).toList());
        List<Notice> notices=new ArrayList<>();
        for(String type:List.of("verification","jobs","announcements","payments","complaints","support","interviews")) {
            for(var row:recent(table(type))) {
                String status=Objects.toString(row.getOrDefault("state",row.getOrDefault("approval",row.getOrDefault("payment_state",row.get("status")))),"NEW");
                String key=type+":"+row.get("id")+":"+status;
                notices.add(new Notice(key,type.substring(0,1).toUpperCase(Locale.ROOT)+type.substring(1),
                    Objects.toString(row.getOrDefault("title",row.getOrDefault("subject",row.getOrDefault("company_name",status))))+" · "+status,!seen.contains(key)));
            }
        }
        return notices;
    }

    public void read(String email,String key) {
        long account=accounts.current(email).id();
        for(var notice:notices(email)) if((key==null || notice.key().equals(key)) && notice.unread())
            db.write("INSERT IGNORE INTO workspace_notification_reads(account_id,notice_key) VALUES(?,?)",account,notice.key());
    }

    private static boolean flag(Object value){return Boolean.TRUE.equals(value) || value instanceof Number n && n.intValue()==1;}
    private static List<Map<String,Object>> recent(List<Map<String,Object>> rows){return rows.stream().limit(5).toList();}
    private static long count(List<Map<String,Object>> rows,String key,String value){return rows.stream().filter(row->value.equals(row.get(key))).count();}
    private static void addLocation(Map<String,Long> target,String value,long count){
        String location=value.strip();
        if(location.matches("[\\p{L} .'-]{2,45}") && !location.matches("(?i).*\\b(street|road|lane|floor|block)\\b.*"))
            target.merge(location,count,Long::sum);
    }
}

package edu.cdgi.careerconnect.service;

import edu.cdgi.careerconnect.dto.AdminApi.*;
import edu.cdgi.careerconnect.repository.RecruitmentRepository;
import java.net.URI;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;
import static edu.cdgi.careerconnect.exception.ApiException.*;
import static edu.cdgi.careerconnect.repository.RecruitmentRepository.number;

@Service
@Transactional
public class VerificationWorkspace {
    private static final Set<String> REQUIRED = Set.of("legalName","displayName","industry","size","year","description",
        "domain","hrName","designation","contactEmail","phone","registeredAddress","officeAddress","city","state","country","pin");
    private static final Set<String> OPTIONAL = Set.of("registration","taxId","website","linkedin","careers","social","officeLink","alternativePhone");
    private static final Set<String> URLS = Set.of("website","linkedin","careers","social","officeLink");
    private final RecruitmentRepository db;
    private final Accounts accounts;
    private final AdminAudit audit;
    private final PrivateFiles files;
    private final ObjectMapper json;
    private final Clock clock;

    public VerificationWorkspace(RecruitmentRepository db, Accounts accounts, AdminAudit audit, PrivateFiles files,
                                 ObjectMapper json, Clock clock) {
        this.db=db;this.accounts=accounts;this.audit=audit;this.files=files;this.json=json;this.clock=clock;
    }

    public List<Map<String,Object>> queue(String email) {
        String sql = """
            SELECT v.id,v.recruiter_id,v.company_name,v.amount_minor,v.reference,v.status AS legacy_status,
              COALESCE(c.state,CASE v.status WHEN 'VERIFIED' THEN 'APPROVED' WHEN 'REJECTED' THEN 'REJECTED' ELSE 'SUBMITTED' END) AS state,
              COALESCE(c.payment_state,CASE WHEN v.paid_at IS NULL THEN 'NOT_INITIATED' ELSE 'SUCCESSFUL' END) AS payment_state,
              c.state_note,v.created_at,a.name AS recruiter,a.email,r.account_id
            FROM recruiter_verifications v JOIN recruiters r ON r.id=v.recruiter_id JOIN accounts a ON a.id=r.account_id
            LEFT JOIN verification_cases c ON c.request_id=v.id
            """;
        return email == null ? db.list(sql+" ORDER BY v.id DESC") :
            db.list(sql+" WHERE r.id=? ORDER BY v.id DESC",db.owner(email));
    }

    public Map<String,Object> detail(String email,long id) {
        var item = new LinkedHashMap<>(owned(email,id));
        db.list("SELECT CAST(company_data AS CHAR) AS company_data, contact_otp FROM verification_cases WHERE request_id=?",id)
            .stream().findFirst().ifPresent(row -> {
                item.put("companyData",json.readTree(row.get("company_data").toString()));
                item.put("contactOtp",row.get("contact_otp"));
            });
        item.put("files",db.list("SELECT id,label,media_type,status,note,created_at FROM verification_files WHERE request_id=? ORDER BY id",id));
        item.put("checks",db.list("""
            SELECT c.check_key,c.status,c.notes,c.reviewed_at,a.name AS reviewer FROM verification_checks c
            JOIN accounts a ON a.id=c.reviewer_id WHERE c.request_id=? ORDER BY c.check_key
            """,id));
        item.put("appointments",db.list("""
            SELECT id,state,meeting_url,notes,DATE_FORMAT(starts_at,'%Y-%m-%dT%H:%i:%sZ') AS starts_at
            FROM verification_appointments WHERE request_id=? ORDER BY starts_at DESC
            """,id));
        item.put("stateHistory",db.list("""
            SELECT action,previous_status,updated_status,reason,created_at FROM admin_audit_logs
            WHERE target_type='VERIFICATION' AND target_id=? ORDER BY id DESC
            """,id));
        return item;
    }

    public void save(String email,long id,CaseData input) {
        var row = owned(email,id);
        if (Set.of("APPROVED","REVOKED","SUSPENDED").contains(row.get("state"))) throw conflict("Ask the administrator to reopen this case.");
        Map<String,String> values = new TreeMap<>();
        input.fields().forEach((key,value) -> {
            if ((!REQUIRED.contains(key) && !OPTIONAL.contains(key)) || value == null || value.length()>1500) throw bad("Invalid company field.");
            if (URLS.contains(key) && !value.isBlank()) https(value);
            values.put(key,value.strip());
        });
        if (REQUIRED.stream().anyMatch(key -> values.getOrDefault(key,"").isBlank())) throw bad("Complete all required company and contact fields.");
        String contact = Accounts.emailKey(values.get("contactEmail"));
        String domain = values.get("domain").toLowerCase(Locale.ROOT);
        if (!contact.matches("[^@\\s]+@[a-z0-9.-]+\\.[a-z]{2,}") || !contact.endsWith("@"+domain)) throw bad("Use an official contact email matching the company domain.");
        Accounts.validatePhone(values.get("phone"));
        if (!values.getOrDefault("alternativePhone","").isBlank()) Accounts.validatePhone(values.get("alternativePhone"));
        if (!values.get("year").matches("[0-9]{4}") || Integer.parseInt(values.get("year"))<1700 ||
            Integer.parseInt(values.get("year"))>LocalDate.now(clock).getYear()) throw bad("Enter a valid establishment year.");
        db.write("""
            INSERT INTO verification_cases(request_id,company_data,payment_state) VALUES(?,?,?) AS new
            ON DUPLICATE KEY UPDATE company_data=new.company_data,contact_otp=NULL,state='SUBMITTED',updated_at=UTC_TIMESTAMP(6)
            """,id,json.writeValueAsString(values),row.get("payment_state"));
        db.write("DELETE FROM verification_checks WHERE request_id=?",id);
    }

    public void contact(String email,long id,String value) {
        Map<String,Object> detail = detail(email,id);
        var company = (tools.jackson.databind.JsonNode)detail.get("companyData");
        if(company==null || !company.path("contactEmail").asString().equalsIgnoreCase(value)) throw bad("Match the saved official contact email.");
        db.write("UPDATE verification_cases SET contact_otp=?,updated_at=UTC_TIMESTAMP(6) WHERE request_id=?",Accounts.emailKey(value),id);
    }

    public void upload(String email,long id,String label,MultipartFile upload,boolean consent) {
        var row = owned(email,id);
        if(Set.of("APPROVED","REVOKED","SUSPENDED").contains(row.get("state"))) throw conflict("Ask the administrator to reopen this case.");
        if(label==null || label.isBlank() || label.length()>90) throw bad("Enter a document label up to 90 characters.");
        var file = files.read(upload,consent);
        if(file==null) throw bad("Choose a verification file.");
        db.write("INSERT INTO verification_files(request_id,label,media_type,content,created_at) VALUES(?,?,?,?,UTC_TIMESTAMP(6))",
            id,label.strip(),file.type(),file.bytes());
        db.write("DELETE FROM verification_checks WHERE request_id=? AND check_key IN ('DOCUMENTS','VIDEO_OR_ALTERNATIVE')",id);
        db.write("UPDATE verification_cases SET updated_at=UTC_TIMESTAMP(6) WHERE request_id=?",id);
    }

    public PrivateFiles.File file(String email,long id,long file) {
        owned(email,id);
        var row=db.one("SELECT content,media_type FROM verification_files WHERE request_id=? AND id=?",id,file);
        return new PrivateFiles.File(row.get("media_type").toString(),(byte[])row.get("content"));
    }

    public void fileReview(String admin,long id,long file,DocumentEdit review) {
        var row=db.one("SELECT status FROM verification_files WHERE request_id=? AND id=? FOR UPDATE",id,file);
        if((review.status()==FileState.REJECTED || review.status()==FileState.REPLACEMENT_REQUIRED) &&
            (review.notes()==null || review.notes().isBlank())) throw bad("Give the recruiter a reason.");
        db.write("UPDATE verification_files SET status=?,note=? WHERE id=?",review.status().name(),review.notes(),file);
        audit.append(accounts.current(admin).id(),"REVIEW_DOCUMENT","VERIFICATION",id,row.get("status"),review.status(),review.notes());
    }

    public void check(String admin,long id,Check key,CheckEdit review) {
        requireCase(id);
        if(review.status()==CheckState.NOT_APPLICABLE && !Set.of(Check.PHONE,Check.WEBSITE).contains(key))
            throw bad("Record a completed check or manual alternative for this item.");
        db.write("""
            INSERT INTO verification_checks(request_id,check_key,status,reviewer_id,notes,reviewed_at)
            VALUES(?,?,?,?,?,UTC_TIMESTAMP(6)) AS new ON DUPLICATE KEY UPDATE
            status=new.status,reviewer_id=new.reviewer_id,notes=new.notes,reviewed_at=new.reviewed_at
            """,id,key.name(),review.status().name(),accounts.current(admin).id(),review.notes());
    }

    public void review(String admin,long id,CaseReview review) {
        requireCase(id);
        var previous=db.one("SELECT state FROM verification_cases WHERE request_id=? FOR UPDATE",id).get("state");
        if(Set.of(CaseState.APPROVED,CaseState.REJECTED,CaseState.REVOKED,CaseState.SUSPENDED).contains(review.state()))
            accounts.confirmPassword(admin,review.password());
        if(review.state()==CaseState.APPROVED) {
            var names=db.one("""
                SELECT v.company_name, r.company_name AS current_name, JSON_LENGTH(c.company_data) AS details
                FROM recruiter_verifications v JOIN verification_cases c ON c.request_id=v.id
                JOIN recruiters r ON r.id=v.recruiter_id WHERE v.id=?
                """,id);
            if(number(names,"details")==0 || !Objects.equals(names.get("company_name"),names.get("current_name")))
                throw conflict("Company details and the current company name must match the request.");
            long complete=number(db.one("SELECT COUNT(*) AS n FROM verification_checks WHERE request_id=? AND status IN ('VERIFIED','NOT_APPLICABLE')",id),"n");
            long evidence=number(db.one("SELECT COUNT(*) AS n FROM verification_files WHERE request_id=? AND media_type<>'video/webm' AND status='VERIFIED'",id),"n");
            var payment=db.one("SELECT v.amount_minor,v.paid_at,c.payment_state FROM recruiter_verifications v JOIN verification_cases c ON c.request_id=v.id WHERE v.id=?",id);
            if(complete!=Check.values().length || evidence==0 ||
                (number(payment,"amount_minor")>0 && (!"SUCCESSFUL".equals(payment.get("payment_state")) || payment.get("paid_at")==null)))
                throw conflict("Approval requires completed checks, a verified document and applicable payment.");
        }
        String legacy=switch(review.state()){case APPROVED->"VERIFIED";case REJECTED,SUSPENDED,REVOKED->"REJECTED";default->"PAID";};
        db.write("UPDATE verification_cases SET state=?,state_note=?,updated_at=UTC_TIMESTAMP(6) WHERE request_id=?",review.state().name(),review.reason(),id);
        db.write("UPDATE recruiter_verifications SET status=IF(?='PAID' AND paid_at IS NULL,'PENDING',?),review_note=?,updated_at=UTC_TIMESTAMP(6) WHERE id=?",
            legacy,legacy,review.reason(),id);
        audit.append(accounts.current(admin).id(),"CHANGE_VERIFICATION","VERIFICATION",id,previous,review.state(),review.reason());
    }

    public void appointment(String admin,long id,Appointment input) {
        requireCase(id);
        if(!input.startsAt().isAfter(clock.instant())) throw bad("Choose a future appointment.");
        https(input.meetingUrl());
        db.write("UPDATE verification_appointments SET state='CANCELLED' WHERE request_id=? AND state IN ('PROPOSED','ACCEPTED','RESCHEDULE_REQUESTED')",id);
        db.write("INSERT INTO verification_appointments(request_id,starts_at,meeting_url,notes) VALUES(?,?,?,?)",
            id,java.sql.Timestamp.valueOf(LocalDateTime.ofInstant(input.startsAt(),ZoneOffset.UTC)),input.meetingUrl().strip(),input.notes());
        review(admin,id,new CaseReview(CaseState.VIDEO_VERIFICATION_SCHEDULED,"Verification appointment scheduled.",null));
    }

    public void appointmentReply(String email,boolean admin,long id,long slot,AppointmentReply response) {
        owned(admin?null:email,id);
        if(!admin && Set.of("COMPLETED","CANCELLED").contains(response.state())) throw bad("Only an admin can complete or cancel this appointment.");
        int changed=db.write("UPDATE verification_appointments SET state=?,notes=COALESCE(?,notes) WHERE id=? AND request_id=? AND state NOT IN ('CANCELLED','COMPLETED')",
            response.state(),response.notes(),slot,id);
        if(changed==0) throw missing("Appointment not found.");
        if(admin) audit.append(accounts.current(email).id(),"REVIEW_APPOINTMENT","VERIFICATION",id,null,response.state(),response.notes());
    }

    public void payment(String email,long id,PaymentReview body) {
        accounts.confirmPassword(email,body.password());
        requireCase(id);
        var prior=db.one("SELECT payment_state FROM verification_cases WHERE request_id=? FOR UPDATE",id).get("payment_state").toString();
        var allowed=switch(prior) {
            case "NOT_INITIATED","PENDING" -> Set.of(PaymentState.FAILED,PaymentState.CANCELLED);
            case "SUCCESSFUL" -> Set.of(PaymentState.REFUND_PENDING);
            case "REFUND_PENDING" -> Set.of(PaymentState.REFUNDED);
            default -> Set.<PaymentState>of();
        };
        if(!allowed.contains(body.state())) throw conflict("Invalid demo transaction transition.");
        db.write("UPDATE verification_cases SET payment_state=?,updated_at=UTC_TIMESTAMP(6) WHERE request_id=?",body.state().name(),id);
        if(body.state()==PaymentState.REFUNDED) {
            db.write("UPDATE verification_cases SET state='REVOKED',state_note=? WHERE request_id=? AND state='APPROVED'",body.reason(),id);
            db.write("UPDATE recruiter_verifications SET status='REJECTED',review_note=?,updated_at=UTC_TIMESTAMP(6) WHERE id=?",body.reason(),id);
        }
        audit.append(accounts.current(email).id(),"REVIEW_DEMO_PAYMENT","VERIFICATION",id,prior,body.state(),body.reason());
    }

    private void requireCase(long id) { db.one("SELECT request_id FROM verification_cases WHERE request_id=?",id); }
    private Map<String,Object> owned(String email,long id) {
        return queue(email).stream().filter(item->number(item,"id")==id).findFirst().orElseThrow(()->missing("Verification request not found."));
    }

    private static void https(String value) {
        try {
            URI uri=URI.create(value.strip());
            if(!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost()==null || uri.getUserInfo()!=null || value.length()>500)
                throw bad("Use a valid HTTPS address.");
        } catch(IllegalArgumentException invalid) { throw bad("Use a valid HTTPS address."); }
    }
}

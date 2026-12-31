package edu.cdgi.careerconnect.service;

import edu.cdgi.careerconnect.dto.RecruitmentApi.*;
import edu.cdgi.careerconnect.entity.Types.Approval;
import edu.cdgi.careerconnect.repository.RecruitmentRepository;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import org.apache.pdfbox.Loader;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import static edu.cdgi.careerconnect.exception.ApiException.*;
import static edu.cdgi.careerconnect.repository.RecruitmentRepository.number;

@Service
@Transactional
public class RecruitmentPublishing {
    private final RecruitmentRepository data;

    public RecruitmentPublishing(RecruitmentRepository data) { this.data = data; }

    @Transactional(readOnly=true)
    public Map<String,Object> identity(long id) {
        return data.one("""
            SELECT r.id,r.company_name,r.website,r.description,r.location, rs.logo IS NOT NULL AS logo,
                 EXISTS(SELECT 1 FROM recruiter_verifications v WHERE v.recruiter_id=r.id
                   AND v.status='VERIFIED' AND BINARY v.company_name=BINARY r.company_name) AS verified
            FROM recruiters r JOIN accounts a ON a.id=r.account_id
            LEFT JOIN recruiter_settings rs ON rs.recruiter_id=r.id WHERE a.enabled AND r.id=?
            """, id);
    }

    @Transactional(readOnly=true)
    public Map<String,Object> identity(String email) { return identity(data.owner(email)); }

    @Transactional(readOnly=true)
    public byte[] logo(long id) {
        identity(id);
        return binary(data.one("SELECT logo FROM recruiter_settings WHERE recruiter_id=?", id), "logo");
    }

    @Transactional(readOnly=true)
    public Map<String,Object> settings(String email) {
        return data.one("""
            SELECT rs.phone,COALESCE(rs.notify,TRUE) AS notify_enabled
            FROM recruiters r LEFT JOIN recruiter_settings rs ON rs.recruiter_id=r.id WHERE r.id=?
            """, data.owner(email));
    }

    public void settings(String email, Settings settings) {
        String phone = settings.phone();
        if (phone != null && !phone.isBlank()) Accounts.validatePhone(phone);
        data.write("""
            INSERT INTO recruiter_settings (recruiter_id,phone,notify) VALUES (?,?,?) AS incoming
            ON DUPLICATE KEY UPDATE phone=incoming.phone,notify=incoming.notify
            """, data.owner(email), phone, settings.notifyEnabled());
    }

    public void logo(String email, MultipartFile file) {
        byte[] image = image(file);
        if (image == null) throw bad("Choose a PNG or JPEG logo.");
        data.write("""
            INSERT INTO recruiter_settings (recruiter_id,logo) VALUES (?,?) AS incoming
            ON DUPLICATE KEY UPDATE logo=incoming.logo
            """, data.owner(email), image);
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> posts(String scope, String email) {
        String columns = """
            SELECT p.id,p.recruiter_id,p.title,p.content,p.category,p.approval,p.archived,p.review_note,
              p.image IS NOT NULL AS image,r.company_name,
              DATE_FORMAT(p.created_at,'%Y-%m-%dT%H:%i:%sZ') AS created_at,
              DATE_FORMAT(p.updated_at,'%Y-%m-%dT%H:%i:%s.%fZ') AS updated_at,
              EXISTS(SELECT 1 FROM recruiter_verifications v WHERE v.recruiter_id=r.id AND v.status='VERIFIED'
                AND BINARY v.company_name=BINARY r.company_name) AS verified
            FROM company_announcements p JOIN recruiters r ON r.id=p.recruiter_id
            JOIN accounts a ON a.id=r.account_id
            """;
        return switch(scope) {
            case "public" -> data.list(columns + """
                WHERE a.enabled AND p.approval='APPROVED' AND NOT p.archived AND EXISTS(
                    SELECT 1 FROM recruiter_verifications v WHERE v.recruiter_id=r.id AND v.status='VERIFIED'
                    AND BINARY v.company_name=BINARY r.company_name) ORDER BY p.created_at DESC LIMIT 60
                """)
                .stream().peek(row -> row.remove("review_note")).toList();
            case "admin" -> data.list(columns + " ORDER BY p.created_at DESC");
            default -> data.list(columns + " WHERE p.recruiter_id=? ORDER BY p.created_at DESC", data.owner(email));
        };
    }

    public void savePost(String email, Long id, PostEdit body) {
        long owner = data.owner(email);
        byte[] image = image(body.image());
        if (id == null) {
            data.write("""
                INSERT INTO company_announcements (recruiter_id,title,content,category,image,created_at,updated_at)
                VALUES (?,?,?,?,?,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))
                """, owner, body.title().strip(), body.content().strip(), body.category().name(), image);
        } else if (data.write("""
                UPDATE company_announcements SET title=?,content=?,category=?,image=COALESCE(?,image),approval='PENDING',
                  review_note=NULL,updated_at=UTC_TIMESTAMP(6)
                WHERE id=? AND recruiter_id=? AND NOT archived
                """, body.title().strip(), body.content().strip(), body.category().name(), image, id, owner) == 0) {
            throw missing("Editable announcement not found.");
        }
    }

    public void archive(String email, long id) {
        changed(data.write("UPDATE company_announcements SET archived=TRUE WHERE id=? AND recruiter_id=?", id, data.owner(email)));
    }

    public void reviewPost(long id, Review body) {
        checkDecision(body);
        var post=data.one("SELECT recruiter_id FROM company_announcements WHERE id=?",id);
        if(body.decision()==Approval.APPROVED) {
            Object verified=identity(number(post,"recruiter_id")).get("verified");
            if(!Boolean.TRUE.equals(verified) && !(verified instanceof Number value && value.intValue()==1)) {
                throw conflict("Company verification is required before publishing an announcement.");
            }
        }
        changed(data.write("""
            UPDATE company_announcements SET approval=?,review_note=?,updated_at=UTC_TIMESTAMP(6)
            WHERE id=? AND NOT archived
            """, body.decision().name(), body.note(), id));
    }

    @Transactional(readOnly=true)
    public byte[] postImage(long id) {
        return binary(data.one("""
            SELECT p.image FROM company_announcements p JOIN recruiters r ON r.id=p.recruiter_id
            JOIN accounts a ON a.id=r.account_id WHERE p.id=? AND p.approval='APPROVED' AND NOT p.archived AND a.enabled
            AND EXISTS(SELECT 1 FROM recruiter_verifications v WHERE v.recruiter_id=r.id AND v.status='VERIFIED'
              AND BINARY v.company_name=BINARY r.company_name)
            """, id), "image");
    }

    @Transactional(readOnly=true)
    public byte[] moderationImage(long id) {
        return binary(data.one("SELECT image FROM company_announcements WHERE id=?", id), "image");
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> verifications(String email) {
        String query = """
            SELECT v.id,v.status,v.reference,v.amount_minor,v.review_note,r.company_name,v.company_name AS submitted_company,
                DATE_FORMAT(v.paid_at,'%Y-%m-%dT%H:%i:%sZ') AS paid_at,
                DATE_FORMAT(v.updated_at,'%Y-%m-%dT%H:%i:%s.%fZ') AS updated_at
            FROM recruiter_verifications v JOIN recruiters r ON r.id=v.recruiter_id
            """;
        return email == null ? data.list(query + " ORDER BY v.id DESC") :
            data.list(query + " WHERE v.recruiter_id=? ORDER BY v.id DESC", data.owner(email));
    }

    public void request(String email, MultipartFile file) {
        long owner = data.owner(email);
        var company = data.one("SELECT company_name FROM recruiters WHERE id=? FOR UPDATE", owner);
        var history = verifications(email);
        if (!history.isEmpty()) {
            var latest = history.getFirst();
            if (List.of("PENDING", "PAID").contains(latest.get("status")) ||
                ("VERIFIED".equals(latest.get("status")) && company.get("company_name").equals(latest.get("submitted_company"))))
                throw conflict("You already have an active verification request or badge.");
        }
        byte[] pdf = pdf(file);
        int fee=(int)number(data.one("SELECT fee_minor FROM admin_platform_settings WHERE id=1"),"fee_minor");
        data.write("""
            INSERT INTO recruiter_verifications (recruiter_id,company_name,document,amount_minor,created_at,updated_at)
            VALUES (?,?,?,?,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))
            """, owner, company.get("company_name"), pdf, fee);
        long request=number(verifications(email).getFirst(),"id");
        data.write("INSERT INTO verification_cases(request_id,state,company_data,payment_state) VALUES(?,'PAYMENT_PENDING',JSON_OBJECT(),'PENDING')",request);
        data.write("""
            INSERT INTO verification_files(request_id,label,media_type,content,created_at)
            VALUES(?,'Initial company document','application/pdf',?,UTC_TIMESTAMP(6))
            """,request,pdf);
    }

    public void pay(String email, long id) {
        if (data.write("""
            UPDATE recruiter_verifications SET status='PAID',reference=?,paid_at=UTC_TIMESTAMP(6),updated_at=UTC_TIMESTAMP(6)
            WHERE id=? AND recruiter_id=? AND status='PENDING' AND NOT EXISTS (
              SELECT 1 FROM verification_cases c WHERE c.request_id=recruiter_verifications.id
              AND c.payment_state NOT IN ('PENDING','NOT_INITIATED'))
            """, "DEMO-" + UUID.randomUUID(), id, data.owner(email)) == 0) throw conflict("Request is unavailable for demo payment.");
        data.write("UPDATE verification_cases SET payment_state='SUCCESSFUL',updated_at=UTC_TIMESTAMP(6) WHERE request_id=? AND payment_state IN ('PENDING','NOT_INITIATED')",id);
    }

    public void reviewVerification(long id, Review body) {
        throw conflict("Review company verification in the dedicated verification queue.");
    }

    @Transactional(readOnly=true)
    public byte[] verificationDocument(long id) {
        return binary(data.one("SELECT document FROM recruiter_verifications WHERE id=?", id), "document");
    }

    @Transactional(readOnly=true)
    public String receipt(String email, long id) {
        var row = data.one("""
            SELECT reference,amount_minor,company_name,paid_at FROM recruiter_verifications
            WHERE id=? AND recruiter_id=? AND reference IS NOT NULL
            """, id, data.owner(email));
        return "CareerConnect demo receipt (no money transferred)\nReference: " + row.get("reference")
            + "\nCompany: " + row.get("company_name") + "\nDemo amount: INR "
            + String.format(Locale.ROOT, "%.2f", number(row, "amount_minor") / 100.0)
            + "\nRecorded at (UTC): " + row.get("paid_at") + "\n";
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> support(String email) {
        String query = """
            SELECT t.id,t.subject,t.body,t.status,t.response,t.created_at,r.company_name
            FROM recruiter_support_requests t JOIN recruiters r ON r.id=t.recruiter_id
            """;
        return email == null ? data.list(query + " ORDER BY t.id DESC") :
            data.list(query + " WHERE t.recruiter_id=? ORDER BY t.id DESC", data.owner(email));
    }

    public void support(String email, Problem body) {
        data.write("""
            INSERT INTO recruiter_support_requests(recruiter_id,subject,body,created_at)
            VALUES (?,?,?,UTC_TIMESTAMP(6))
            """, data.owner(email), body.subject().strip(), body.body().strip());
    }

    public void respond(long id, SupportResponse body) {
        changed(data.write("UPDATE recruiter_support_requests SET response=?,status='ANSWERED' WHERE id=?", body.response().strip(), id));
    }

    private static void changed(int count) {
        if (count == 0) throw missing("Record not found.");
    }

    private static void checkDecision(Review body) {
        if (body.decision() == Approval.PENDING) throw bad("Choose Approve or Reject.");
    }

    private static byte[] binary(Map<String,Object> row, String key) {
        if (row.get(key) instanceof byte[] bytes) return bytes;
        throw missing("File not found.");
    }

    private static byte[] image(MultipartFile file) {
        if (file == null || file.isEmpty()) return null;
        try {
            return StudentPortfolio.normalizePhoto(file.getBytes());
        } catch (IOException exception) {
            throw bad("Upload a readable PNG or JPEG image.");
        }
    }

    private static byte[] pdf(MultipartFile file) {
        if (file == null || file.isEmpty()) throw bad("Upload a company document as PDF.");
        try {
            byte[] bytes = file.getBytes();
            if (bytes.length < 5 || !new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) throw bad("Choose a PDF document.");
            try (var document = Loader.loadPDF(bytes)) {
                if (document.getNumberOfPages() < 1 || document.getNumberOfPages() > 20) throw bad("Use a PDF with 1 to 20 pages.");
            }
            return bytes;
        } catch (IOException exception) {
            throw bad("Upload a readable PDF without a password.");
        }
    }
}

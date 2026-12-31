package edu.cdgi.careerconnect.controller;

import edu.cdgi.careerconnect.dto.AdminApi.*;
import edu.cdgi.careerconnect.dto.Api.*;
import edu.cdgi.careerconnect.dto.StudentApi.*;
import edu.cdgi.careerconnect.entity.Types.Approval;
import edu.cdgi.careerconnect.repository.RecruitmentRepository;
import edu.cdgi.careerconnect.service.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.LocalDate;
import java.util.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import static edu.cdgi.careerconnect.exception.ApiException.*;

@RestController
@RequestMapping("/api/admin/workspace")
public class AdministrationController {
    public record Moderation(@NotNull Approval decision,@Size(max=1000) String reason) {}
    public record Access(@NotNull Boolean enabled,@NotBlank @Size(max=1000) String reason,@NotBlank @Size(max=72) String password) {}
    private final AdminWorkspace admin;
    private final VerificationWorkspace verification;
    private final Profiles profiles;
    private final StudentPortfolio portfolio;
    private final RecruitmentRepository data;
    private final Accounts accounts;
    private final EmailVerification otp;

    public AdministrationController(AdminWorkspace admin,VerificationWorkspace verification,Profiles profiles,StudentPortfolio portfolio,
                                    RecruitmentRepository data,Accounts accounts,EmailVerification otp) {
        this.admin=admin;this.verification=verification;this.profiles=profiles;this.portfolio=portfolio;
        this.data=data;this.accounts=accounts;this.otp=otp;
    }

    @GetMapping Map<String,Object> overview(){return admin.overview();}
    @GetMapping("/table/{section}") List<Map<String,Object>> table(@PathVariable String section){return admin.table(section);}
    @GetMapping("/analytics") Map<String,Object> analytics(@RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to){
        return admin.analytics(from,to);
    }

    @GetMapping("/search") Map<String,List<Map<String,Object>>> search(@RequestParam String q) {
        if(q.isBlank() || q.length()>150) throw bad("Enter up to 150 search characters.");
        String term=q.strip().toLowerCase(Locale.ROOT);
        Map<String,List<Map<String,Object>>> results=new LinkedHashMap<>();
        for (String section:List.of("students","recruiters","jobs","applications","verification","payments")) {
            results.put(section,admin.table(section).stream().filter(row->row.values().stream().anyMatch(value->
                value!=null && value.toString().toLowerCase(Locale.ROOT).contains(term))).limit(8).toList());
        }
        return results;
    }

    @GetMapping("/students/{account}") StudentView student(@PathVariable long account) {
        return profiles.studentProfile(data.one("SELECT email FROM accounts WHERE id=? AND role='STUDENT'",account).get("email").toString());
    }
    @GetMapping("/students/{account}/photo") ResponseEntity<byte[]> studentPhoto(@PathVariable long account) {
        long id=RecruitmentRepository.number(data.one("SELECT id FROM students WHERE account_id=?",account),"id");
        return media(portfolio.download(id,StudentPortfolio.PHOTO).content,"image/png",null);
    }
    @PutMapping("/accounts/{id}") AccountView access(Principal actor,@PathVariable long id,@Valid @RequestBody Access body) {
        return admin.account(actor.getName(),id,body.enabled(),body.reason(),body.password());
    }
    @PutMapping("/jobs/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void job(Principal actor,@PathVariable long id,@Valid @RequestBody Moderation body){admin.moderateJob(actor.getName(),id,body.decision(),body.reason());}
    @PostMapping("/jobs/{id}/close") @ResponseStatus(HttpStatus.NO_CONTENT)
    void close(Principal actor,@PathVariable long id,@Valid @RequestBody Review body){admin.close(actor.getName(),id,body.reason());}
    @PutMapping("/announcements/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void announcement(Principal actor,@PathVariable long id,@Valid @RequestBody Moderation body){admin.announcement(actor.getName(),id,body.decision(),body.reason());}
    @PostMapping("/announcements/{id}/archive") @ResponseStatus(HttpStatus.NO_CONTENT)
    void archive(Principal actor,@PathVariable long id,@Valid @RequestBody Review body){admin.archive(actor.getName(),id,body.reason());}

    @GetMapping("/verification/{id}") Map<String,Object> verification(@PathVariable long id){return verification.detail(null,id);}
    @PutMapping("/verification/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void verification(Principal actor,@PathVariable long id,@Valid @RequestBody CaseReview body){verification.review(actor.getName(),id,body);}
    @PutMapping("/verification/{id}/checks/{key}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void check(Principal actor,@PathVariable long id,@PathVariable Check key,@Valid @RequestBody CheckEdit body){
        verification.check(actor.getName(),id,key,body);
    }
    @GetMapping("/verification/{id}/files/{file}")
    ResponseEntity<byte[]> file(@PathVariable long id,@PathVariable long file,@RequestParam(defaultValue="false") boolean preview) {
        var record=verification.file(null,id,file);
        return media(record.bytes(),record.type(),preview || "video/webm".equals(record.type())?null:"verification-file"+suffix(record.type()));
    }
    @PutMapping("/verification/{id}/files/{file}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void file(Principal actor,@PathVariable long id,@PathVariable long file,@Valid @RequestBody DocumentEdit body){
        verification.fileReview(actor.getName(),id,file,body);
    }
    @PostMapping("/verification/{id}/appointments") @ResponseStatus(HttpStatus.NO_CONTENT)
    void appointment(Principal actor,@PathVariable long id,@Valid @RequestBody Appointment body){verification.appointment(actor.getName(),id,body);}
    @PutMapping("/verification/{id}/appointments/{slot}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void appointment(Principal actor,@PathVariable long id,@PathVariable long slot,@Valid @RequestBody AppointmentReply body){
        verification.appointmentReply(actor.getName(),true,id,slot,body);
    }
    @PutMapping("/payments/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void payment(Principal actor,@PathVariable long id,@Valid @RequestBody PaymentReview body){verification.payment(actor.getName(),id,body);}
    @GetMapping("/payments/{id}/receipt") ResponseEntity<byte[]> receipt(@PathVariable long id) {
        var row=admin.table("payments").stream().filter(item->RecruitmentRepository.number(item,"id")==id)
            .filter(item->item.get("reference")!=null).findFirst().orElseThrow(()->missing("Demo receipt not found."));
        String receipt="CareerConnect demo receipt — no money transferred\nCompany: "+row.get("company_name")+
            "\nReference: "+row.get("reference")+"\nAmount (INR paise): "+row.get("amount_minor")+"\nStatus: "+row.get("payment_state")+"\n";
        return media(receipt.getBytes(StandardCharsets.UTF_8),"text/plain","demo-receipt-"+id+".txt");
    }
    @GetMapping("/complaints/{id}/evidence") ResponseEntity<byte[]> evidence(@PathVariable long id) {
        var file=admin.evidence(id);
        return media(file.bytes(),file.type(),"complaint-evidence"+suffix(file.type()));
    }
    @PutMapping("/complaints/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void complaint(Principal actor,@PathVariable long id,@Valid @RequestBody Resolve body){admin.resolve(actor.getName(),id,body);}

    @GetMapping("/notifications") List<Notice> notices(Principal actor){return admin.notices(actor.getName());}
    @PostMapping("/notifications/read") @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(Principal actor,@RequestParam(required=false) String key){admin.read(actor.getName(),key);}
    @GetMapping("/preferences") Map<String,Object> preferences(Principal actor){return admin.preferences(actor.getName());}
    @PutMapping("/preferences") @ResponseStatus(HttpStatus.NO_CONTENT)
    void preferences(Principal actor,@Valid @RequestBody Preference body){admin.preferences(actor.getName(),body);}
    @GetMapping("/photo") ResponseEntity<byte[]> photo(Principal actor){return media(admin.photo(actor.getName()),"image/png",null);}
    @PostMapping("/photo") @ResponseStatus(HttpStatus.NO_CONTENT)
    void photo(Principal actor,@RequestParam MultipartFile file){admin.photo(actor.getName(),file);}
    @GetMapping("/platform") Map<String,Object> platform(){return admin.platform();}
    @PutMapping("/platform") @ResponseStatus(HttpStatus.NO_CONTENT)
    void platform(Principal actor,@Valid @RequestBody Platform body){admin.platform(actor.getName(),body);}
    @PostMapping("/platform/purge-video") Map<String,Integer> purge(Principal actor,@Valid @RequestBody Review body){
        return Map.of("removed",admin.purgeVideo(actor.getName(),body.password()));
    }
    @PostMapping("/email/otp") Map<String,String> email(@Valid @RequestBody EmailAddress body,HttpServletRequest request){
        return otp.issue(request,EmailVerification.Purpose.ADMIN_EMAIL_CHANGE,body.email());
    }
    @PutMapping("/email") @ResponseStatus(HttpStatus.NO_CONTENT)
    void email(Principal actor,@Valid @RequestBody EmailChange body,HttpServletRequest request){
        otp.verify(request,EmailVerification.Purpose.ADMIN_EMAIL_CHANGE,body.email(),body.code());
        accounts.changeEmail(actor.getName(),body.email(),body.currentPassword());
        request.getSession().invalidate();
    }

    @GetMapping("/export/{format}") ResponseEntity<byte[]> export(@PathVariable String format,
        @RequestParam(defaultValue="analytics") String section,@RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to) throws IOException {
        List<String> lines=new ArrayList<>();
        if("payments".equals(section)) {
            lines.add("ID,Company,Demo reference,Status,Amount (paise),Paid");
            for(var row:admin.table("payments")) {
                lines.add(row.get("id")+","+csv(row.get("company_name"))+","+csv(row.get("reference"))+","+
                    csv(row.get("payment_state"))+","+row.get("amount_minor")+","+csv(row.get("paid_at")));
            }
        } else {
            lines.add("Metric,Category,Value");
            admin.analytics(from,to).forEach((key,value)->{
                if(value instanceof List<?> rows){
                    for(Object object:rows) if(object instanceof Map<?,?> row) {
                        var category=row.entrySet().stream().filter(item->!Set.of("count","amount_minor").contains(item.getKey()))
                            .map(item->Objects.toString(item.getValue(),"")).toList();
                        Object count=row.containsKey("count")?row.get("count"):row.get("amount_minor");
                        lines.add(csv(key)+","+csv(String.join(" / ",category))+","+csv(count));
                    }
                } else if(value instanceof Map<?,?> rows) rows.forEach((label,count)->lines.add(csv(key)+","+csv(label)+","+csv(count)));
            });
        }
        if("csv".equals(format)) return media(String.join("\r\n",lines).getBytes(StandardCharsets.UTF_8),"text/csv","careerconnect-"+section+".csv");
        if(!"pdf".equals(format)) throw bad("Choose CSV or PDF.");
        try(var pdf=new PDDocument();var bytes=new ByteArrayOutputStream()){
            for(int offset=0;offset<lines.size();offset+=44){
                var page=new PDPage();pdf.addPage(page);
                try(var text=new PDPageContentStream(pdf,page)){
                    text.beginText();text.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA),9);
                    text.newLineAtOffset(40,750);text.setLeading(15);
                    text.showText("CareerConnect | "+("payments".equals(section)?"Demo transactions":"Platform analytics"));text.newLine();
                    for(String line:lines.subList(offset,Math.min(offset+44,lines.size()))){
                        String readable=line.replaceAll("[^ -~]","?");
                        text.showText(readable.substring(0,Math.min(110,readable.length())));text.newLine();
                    }
                    text.endText();
                }
            }
            pdf.save(bytes);return media(bytes.toByteArray(),"application/pdf","careerconnect-"+section+".pdf");
        }
    }

    private static String csv(Object value){
        String input=Objects.toString(value,"");
        if(input.stripLeading().matches("(?s)^[=+@-].*"))input="'"+input;
        return "\"" + input.replace("\"","\"\"") + "\"";
    }

    static String suffix(String type){return "application/pdf".equals(type)?".pdf":".png";}
    static ResponseEntity<byte[]> media(byte[] bytes,String type,String filename){
        var response=ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType(type));
        if(filename!=null)response.header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(filename).build().toString());
        return response.body(bytes);
    }
}

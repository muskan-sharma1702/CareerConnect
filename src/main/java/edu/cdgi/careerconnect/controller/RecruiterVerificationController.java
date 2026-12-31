package edu.cdgi.careerconnect.controller;

import edu.cdgi.careerconnect.dto.AdminApi.*;
import edu.cdgi.careerconnect.dto.StudentApi.EmailAddress;
import edu.cdgi.careerconnect.service.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.security.Principal;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/recruiter/verification-center")
public class RecruiterVerificationController {
    public record Code(@NotBlank @Email @Size(max=254) String email,@NotBlank @Pattern(regexp="[0-9]{6}") String code){}
    private final VerificationWorkspace service;
    private final EmailVerification otp;
    public RecruiterVerificationController(VerificationWorkspace service,EmailVerification otp){this.service=service;this.otp=otp;}
    @GetMapping List<Map<String,Object>> queue(Principal actor){return service.queue(actor.getName());}
    @GetMapping("/{id}") Map<String,Object> detail(Principal actor,@PathVariable long id){return service.detail(actor.getName(),id);}
    @PutMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void save(Principal actor,@PathVariable long id,@Valid @RequestBody CaseData body){service.save(actor.getName(),id,body);}
    @PostMapping("/{id}/otp") Map<String,String> otp(Principal actor,@PathVariable long id,@Valid @RequestBody EmailAddress body,HttpServletRequest request){
        service.detail(actor.getName(),id);
        return otp.issue(request,EmailVerification.Purpose.COMPANY_CONTACT,body.email());
    }
    @PutMapping("/{id}/otp") @ResponseStatus(HttpStatus.NO_CONTENT)
    void contact(Principal actor,@PathVariable long id,@Valid @RequestBody Code body,HttpServletRequest request){
        otp.verify(request,EmailVerification.Purpose.COMPANY_CONTACT,body.email(),body.code());
        service.contact(actor.getName(),id,body.email());
    }
    @PostMapping("/{id}/files") @ResponseStatus(HttpStatus.NO_CONTENT)
    void file(Principal actor,@PathVariable long id,@RequestParam String label,@RequestParam MultipartFile file,
              @RequestParam(defaultValue="false") boolean consent){service.upload(actor.getName(),id,label,file,consent);}
    @PutMapping("/{id}/appointments/{slot}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void appointment(Principal actor,@PathVariable long id,@PathVariable long slot,@Valid @RequestBody AppointmentReply body){
        service.appointmentReply(actor.getName(),false,id,slot,body);
    }
}

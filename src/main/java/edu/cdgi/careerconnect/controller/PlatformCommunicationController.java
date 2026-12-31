package edu.cdgi.careerconnect.controller;

import edu.cdgi.careerconnect.dto.AdminApi.*;
import edu.cdgi.careerconnect.service.AdminWorkspace;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/platform")
public class PlatformCommunicationController {
    private final AdminWorkspace service;
    public PlatformCommunicationController(AdminWorkspace service){this.service=service;}
    @GetMapping("/config") Map<String,Object> config(){
        var stored=service.platform();
        var result=new LinkedHashMap<String,Object>();
        result.put("fee_minor",stored.get("fee_minor"));
        result.put("support_email",stored.get("support_email"));
        return result;
    }
    @GetMapping("/messages") List<Map<String,Object>> messages(Principal actor){return service.messages(actor.getName());}
    @GetMapping("/contacts") List<Map<String,Object>> contacts(){return service.administrators();}
    @PostMapping("/messages") @ResponseStatus(HttpStatus.NO_CONTENT)
    void send(Principal actor,@Valid @ModelAttribute Message body){service.message(actor.getName(),body);}
    @PostMapping("/messages/{id}/read") @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(Principal actor,@PathVariable long id){service.messageRead(actor.getName(),id);}
    @GetMapping("/messages/{id}/attachment")
    ResponseEntity<byte[]> file(Principal actor,@PathVariable long id){
        var file=service.attachment(actor.getName(),id);
        return AdministrationController.media(file.bytes(),file.type(),"administrative-attachment"+AdministrationController.suffix(file.type()));
    }
    @PostMapping("/complaints") @ResponseStatus(HttpStatus.NO_CONTENT)
    void complaint(Principal actor,@Valid @ModelAttribute Report body){service.submitReport(actor.getName(),body);}
}

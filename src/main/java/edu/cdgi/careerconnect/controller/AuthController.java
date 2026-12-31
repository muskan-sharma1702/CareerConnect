package edu.cdgi.careerconnect.controller;

import edu.cdgi.careerconnect.dto.Api.*;
import edu.cdgi.careerconnect.entity.Types.Role;
import edu.cdgi.careerconnect.service.Accounts;
import edu.cdgi.careerconnect.service.EmailVerification;
import edu.cdgi.careerconnect.dto.StudentApi.*;
import java.util.Map;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final Accounts accounts;
    private final EmailVerification verification;

    public AuthController(Accounts accounts, EmailVerification verification) {
        this.accounts = accounts;
        this.verification = verification;
    }

    @GetMapping("/csrf")
    CsrfToken csrf(CsrfToken token) {
        return token;
    }

    @PostMapping("/register/student")
    @ResponseStatus(HttpStatus.CREATED)
    AccountView student(@Valid @RequestBody Signup body, HttpServletRequest request) {
        verification.verify(request, EmailVerification.Purpose.SIGNUP, body.email(), body.code());
        return accounts.registerStudent(body);
    }

    @PostMapping("/register/student/otp")
    Map<String, String> signupOtp(@Valid @RequestBody EmailAddress body, HttpServletRequest request) {
        return verification.issue(request, EmailVerification.Purpose.SIGNUP, body.email());
    }

    @PostMapping("/register/recruiter")
    @ResponseStatus(HttpStatus.CREATED)
    AccountView recruiter(@Valid @RequestBody Registration request) {
        return accounts.register(Role.RECRUITER, request);
    }

    @GetMapping("/me")
    AccountView me(Principal principal) {
        return accounts.current(principal.getName());
    }

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void password(Principal principal, @Valid @RequestBody PasswordChange body, HttpServletRequest request) {
        accounts.changePassword(principal.getName(), body);
        var session = request.getSession(false);
        if (session != null) session.invalidate();
    }
}

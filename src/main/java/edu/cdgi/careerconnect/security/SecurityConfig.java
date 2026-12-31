package edu.cdgi.careerconnect.security;

import edu.cdgi.careerconnect.repository.AccountRepository;
import edu.cdgi.careerconnect.entity.Account;
import edu.cdgi.careerconnect.service.Accounts;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService users(AccountRepository accounts) {
        return username -> accounts.findByEmail(Accounts.emailKey(username)).map(SessionUser::new)
            .orElseThrow(() -> new UsernameNotFoundException("Account unavailable"));
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, AccountRepository accounts) {
        http.authorizeHttpRequests(rules -> rules
                .requestMatchers("/", "/index.html", "/assets/**", "/about.html", "/support.html", "/login.html",
                    "/register.html", "/error", "/error/**", "/favicon.ico").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/auth/csrf", "/api/jobs", "/api/jobs/*",
                    "/api/jobs/*/company", "/api/public/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/register/student",
                    "/api/auth/register/student/otp", "/api/auth/register/recruiter").permitAll()
                .requestMatchers("/api/student/**").hasRole("STUDENT")
                .requestMatchers("/api/recruiter/**").hasRole("RECRUITER")
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/platform/**").authenticated()
                .requestMatchers("/dashboard.html", "/api/auth/me", "/api/auth/password").authenticated()
                .requestMatchers("/api/**").denyAll()
                .requestMatchers(HttpMethod.GET, "/**").permitAll()
                .anyRequest().denyAll())
            .requestCache(cache -> cache.disable())
            .headers(headers -> headers.contentSecurityPolicy(csp ->
                csp.policyDirectives("default-src 'self'; media-src 'self' blob:; base-uri 'self'; frame-ancestors 'none'; form-action 'self'; object-src 'none'")))
            .formLogin(login -> login.loginProcessingUrl("/api/auth/login").usernameParameter("email")
                .successHandler((request, response, authentication) -> response.setStatus(204))
                .failureHandler((request, response, error) -> message(response, 401, "Check your email and password.")))
            .logout(logout -> logout.logoutUrl("/api/auth/logout").deleteCookies("JSESSIONID")
                .logoutSuccessHandler((request, response, authentication) -> response.setStatus(204)))
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint((request, response, error) -> {
                    if (request.getRequestURI().equals("/dashboard.html")) response.sendRedirect("/login.html");
                    else message(response, 401, "Sign in to continue.");
                })
                .accessDeniedHandler((request, response, error) ->
                    message(response, 403, "Access denied. Refresh or sign in again if your session expired.")))
            .addFilterAfter(new EnabledAccountFilter(accounts), AnonymousAuthenticationFilter.class);
        return http.build();
    }

    private static void message(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write("{\"message\":\"" + message + "\"}");
    }

    private static final class SessionUser extends User {
        final long accountId;

        SessionUser(Account account) {
            super(account.email, account.passwordHash, account.enabled, true, true, true,
                AuthorityUtils.createAuthorityList("ROLE_" + account.role.name()));
            accountId = account.id;
        }
    }

    // Recheck active sessions so account suspension takes effect on the next protected request.
    private static final class EnabledAccountFilter extends OncePerRequestFilter {
        private final AccountRepository accounts;

        EnabledAccountFilter(AccountRepository accounts) {
            this.accounts = accounts;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && !(auth instanceof AnonymousAuthenticationToken) &&
                (!(auth.getPrincipal() instanceof SessionUser user) ||
                    accounts.findByEmail(auth.getName()).filter(account -> account.enabled && account.id == user.accountId).isEmpty())) {
                var session = request.getSession(false);
                if (session != null) session.invalidate();
                SecurityContextHolder.clearContext();
            }
            chain.doFilter(request, response);
        }
    }
}

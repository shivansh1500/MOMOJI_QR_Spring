package com.momoji.backend.controller;

import com.momoji.backend.config.AppProperties;
import com.momoji.backend.model.Admin;
import com.momoji.backend.repository.AdminRepository;
import com.momoji.backend.security.AdminPrincipal;
import com.momoji.backend.security.JwtService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AdminRepository adminRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AppProperties appProperties;

    public AuthController(
            AdminRepository adminRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AppProperties appProperties
    ) {
        this.adminRepository = adminRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.appProperties = appProperties;
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(
            @RequestBody(required = false) Map<String, String> body,
            HttpServletResponse response
    ) {
        String email = body != null ? body.get("email") : null;
        String password = body != null ? body.get("password") : null;

        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            return error(HttpStatus.BAD_REQUEST, "Email and password are required");
        }

        Admin admin = adminRepository.findByEmail(email).orElse(null);
        if (admin == null || !passwordEncoder.matches(password, admin.getPasswordHash())) {
            return error(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        String token = jwtService.generateToken(admin.getId(), admin.getEmail(), admin.getRole());
        addTokenCookie(response, token, jwtService.getExpiresIn());

        Map<String, Object> adminDto = new LinkedHashMap<>();
        adminDto.put("id", admin.getId());
        adminDto.put("name", admin.getName());
        adminDto.put("email", admin.getEmail());
        adminDto.put("role", admin.getRole());

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("admin", adminDto);
        return ResponseEntity.ok(res);
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout(HttpServletResponse response) {
        addTokenCookie(response, "", Duration.ZERO);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("message", "Logged out successfully");
        return ResponseEntity.ok(res);
    }

    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof AdminPrincipal principal)) {
            return error(HttpStatus.UNAUTHORIZED, "Not authenticated");
        }

        Admin admin = adminRepository.findById(principal.id()).orElse(null);
        if (admin == null) {
            return error(HttpStatus.NOT_FOUND, "Admin not found");
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("admin", admin);
        return ResponseEntity.ok(res);
    }

    @PostMapping("/create-admin")
    public ResponseEntity<Map<String, Object>> createAdmin(@RequestBody(required = false) Map<String, String> body) {
        String name = body != null ? body.get("name") : null;
        String email = body != null ? body.get("email") : null;
        String password = body != null ? body.get("password") : null;

        if (name == null || name.isBlank() || email == null || email.isBlank() || password == null || password.isBlank()) {
            return error(HttpStatus.BAD_REQUEST, "All fields (name, email, password) are required");
        }

        if (adminRepository.findByEmail(email).isPresent()) {
            return error(HttpStatus.BAD_REQUEST, "Admin with this email already exists");
        }

        String passwordHash = passwordEncoder.encode(password);
        Admin newAdmin = adminRepository.save(new Admin(name, email, passwordHash, "admin"));

        Map<String, Object> adminDto = new LinkedHashMap<>();
        adminDto.put("id", newAdmin.getId());
        adminDto.put("name", newAdmin.getName());
        adminDto.put("email", newAdmin.getEmail());
        adminDto.put("role", newAdmin.getRole());

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("admin", adminDto);
        return ResponseEntity.status(HttpStatus.CREATED).body(res);
    }

    private void addTokenCookie(HttpServletResponse response, String value, Duration maxAge) {
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from("token", value)
                .httpOnly(true)
                .secure(appProperties.isProduction())
                .sameSite("Strict")
                .path("/")
                .maxAge(maxAge);

        String cookieDomain = appProperties.getCookieDomain();
        if (cookieDomain != null && !cookieDomain.isBlank() && !"localhost".equalsIgnoreCase(cookieDomain)) {
            builder.domain(cookieDomain);
        }
        response.addHeader(HttpHeaders.SET_COOKIE, builder.build().toString());
    }

    private ResponseEntity<Map<String, Object>> error(HttpStatus status, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("error", message);
        return ResponseEntity.status(status).body(body);
    }
}

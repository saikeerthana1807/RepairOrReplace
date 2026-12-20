package home;

import jakarta.servlet.http.*;
import java.security.Principal;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.mail.*;
import org.springframework.mail.javamail.*;
import org.springframework.security.crypto.bcrypt.*;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
@Transactional
class Auth {

  final Accounts users;
  final BCryptPasswordEncoder bcrypt;
  final ObjectProvider<JavaMailSender> sender;

  @Value("${APP_URL:http://localhost:8080}")
  String url;

  @Value("${MAIL_FROM:}")
  String from;

  Auth(Accounts users, BCryptPasswordEncoder bcrypt, ObjectProvider<JavaMailSender> sender) {
    this.users = users;
    this.bcrypt = bcrypt;
    this.sender = sender;
  }

  public boolean matches(String raw, String hash) {
    return bcrypt.matches(raw, hash);
  }

  static void check(boolean ok, String reason) {
    if (!ok) throw new IllegalArgumentException(reason);
  }

  Account me(Principal p) {
    return users
      .findByEmail(p.getName())
      .filter(a -> a.enabled)
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
  }

  @GetMapping("/public/token")
  Map<?, ?> token(CsrfToken t) {
    return Map.of("token", t.getToken(), "mail", sender.getIfAvailable() != null && !from.isBlank());
  }

  void password(Account u, Map<String, String> f) {
    String s = f.get("password");
    check(
      s != null &&
        s.length() >= 8 &&
        s.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 72 &&
        s.matches(".*[a-zA-Z].*") &&
        s.matches(".*[0-9].*"),
      "Use 8–72 bytes including a letter and number."
    );
    check(s.equals(f.get("confirm")), "Passwords must match.");
    u.hash = bcrypt.encode(s);
    u.resetCode = null;
  }

  void identity(Account u, Map<String, String> f) {
    String email = f.get("email").strip().toLowerCase();
    check(
      email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+") && email.length() < 240,
      "Check your email address."
    );
    check(
      users
        .findByEmail(email)
        .filter(x -> !x.id.equals(u.id))
        .isEmpty(),
      "Email already registered."
    );
    u.email = email;
    u.fullName = f.get("fullName").strip();
    u.mobile = f.getOrDefault("mobile", "");
    check(
      !u.fullName.isEmpty() && u.fullName.length() < 100 && u.mobile.matches("[+0-9 ()-]{0,22}"),
      "Check your name and phone number."
    );
  }

  @PostMapping("/public/register")
  void register(@RequestBody Map<String, String> f) {
    Account u = new Account();
    identity(u, f);
    password(u, f);
    users.save(u);
  }

  @PostMapping("/public/forgot")
  void forgot(@RequestBody Map<String, String> f) {
    check(
      sender.getIfAvailable() != null && !from.isBlank(),
      "Password recovery requires email configuration."
    );
    users.findByEmail(f.get("email").strip().toLowerCase()).ifPresent(u -> {
      u.resetCode = UUID.randomUUID().toString();
      u.expires = Instant.now().plusSeconds(900);
      var mail = new SimpleMailMessage();
      mail.setFrom(from);
      mail.setTo(u.email);
      mail.setSubject("Reset your RepairOrReplace password");
      mail.setText("Use this link within 15 minutes: " + url + "/#reset/" + u.resetCode);
      sender.getObject().send(mail);
    });
  }

  @PostMapping("/public/reset")
  void reset(@RequestBody Map<String, String> f) {
    String code = f.get("code");
    check(code != null && !code.isBlank(), "Missing reset link.");
    Account u = users
      .findByResetCode(code)
      .filter(x -> x.expires.isAfter(Instant.now()))
      .orElseThrow(() -> new IllegalArgumentException("Invalid or expired link."));
    password(u, f);
  }

  @PutMapping("/profile")
  void profile(Principal p, @RequestBody Map<String, String> f, HttpServletRequest request) {
    Account u = me(p);
    check(bcrypt.matches(f.get("current"), u.hash), "Check your current password.");
    identity(u, f);
    if (!f.getOrDefault("password", "").isBlank()) password(u, f);
    u.resetCode = null;
    request.getSession().invalidate();
  }

  @PutMapping("/settings")
  void settings(Principal p, @RequestBody Map<String, String> f) {
    var opts = me(p).settings.options;
    check(Set.of("INR", "USD", "EUR", "GBP", "AED").contains(f.get("currency")), "Select a currency.");
    for (String key : List.of("years", "tariff", "lead")) {
      Rules.numeric(f, key);
      if (!key.equals("tariff")) check(
        Integer.parseInt(f.get(key)) >= 1 && Integer.parseInt(f.get(key)) <= 365,
        "Enter 1–365."
      );
    }
    for (String k : List.copyOf(opts.keySet()))
      if (f.containsKey(k) && f.get(k).length() < 30) opts.put(k, f.get(k));
  }
}

@RestControllerAdvice
class Errors {

  @ExceptionHandler(Exception.class)
  ResponseEntity<?> error(Exception e) {
    int code =
      e instanceof ResponseStatusException x
        ? x.getStatusCode().value()
        : e instanceof org.springframework.dao.DataAccessException
          ? 409
          : e instanceof org.springframework.web.multipart.MaxUploadSizeExceededException
            ? 413
            : 400;
    String message = e.getClass() == IllegalArgumentException.class ? e.getMessage() : null;
    if (message == null) message = switch (code) {
      case 409 -> "Unable to save. Refresh and check for duplicate or linked records.";
      case 413 -> "File exceeds 5 MB.";
      case 401 -> "Please sign in again.";
      case 404 -> "Record not found.";
      default -> "Please check the submitted fields and try again.";
    };
    return ResponseEntity.status(code).body(Map.of("message", message));
  }
}

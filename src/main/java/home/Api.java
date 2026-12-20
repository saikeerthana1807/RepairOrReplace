package home;

import static home.Auth.check;
import static home.Rules.*;

import java.security.Principal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.http.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api")
@Transactional
class Api {

  final Auth auth;
  final Records service;
  final Store store;

  Api(Auth a, Records s, Store t) {
    auth = a;
    service = s;
    store = t;
  }

  @PostMapping("/photo")
  void photo(Principal p, @RequestParam MultipartFile photo) throws Exception {
    Account u = auth.me(p);
    byte[] b = photo.getBytes();
    check(b.length >= 8 && b.length <= 5242880, "Choose an image up to 5 MB.");
    String h = HexFormat.of().formatHex(b, 0, 8);
    check(h.startsWith("ffd8ff") || h.equals("89504e470d0a1a0a"), "Choose a JPEG or PNG.");
    u.photo = b;
    u.photoType = h.startsWith("ffd8") ? "image/jpeg" : "image/png";
  }

  @GetMapping("/photo")
  ResponseEntity<byte[]> photo(Principal p) {
    Account u = auth.me(p);
    return ResponseEntity.ok().contentType(MediaType.parseMediaType(u.photoType)).body(u.photo);
  }

  @GetMapping("/state")
  Map<?, ?> state(Principal p) {
    return service.snapshot(auth.me(p));
  }

  @GetMapping("/{type}")
  Object all(Principal p, @PathVariable String type) {
    return state(p).get(type);
  }

  @GetMapping("/{type}/{id}")
  Object detail(Principal p, @PathVariable String type, @PathVariable long id) {
    return store.one(Records.types.get(type), id, auth.me(p)).dto();
  }

  @PutMapping("/{type}/{id}")
  Map<?, ?> update(
    Principal p,
    @PathVariable String type,
    @PathVariable long id,
    @RequestBody Map<String, String> f
  ) {
    return service.save(auth.me(p), type, id, f).dto();
  }

  @DeleteMapping("/{type}/{id}")
  void remove(Principal p, @PathVariable String type, @PathVariable long id) {
    service.delete(auth.me(p), type, id);
  }

  @DeleteMapping("/profile")
  void erase(
    Principal p,
    @RequestBody Map<String, String> f,
    jakarta.servlet.http.HttpServletRequest req
  ) {
    Account u = auth.me(p);
    check(auth.matches(f.get("current"), u.hash), "Incorrect password.");
    service.erase(u);
    req.getSession().invalidate();
  }

  @PatchMapping("/notifications/{id}")
  void read(Principal p, @PathVariable long id) {
    for (Notice n : store.list(Notice.class, auth.me(p)))
      if ((id == 0 || n.id == id) && n.status.equals("Unread")) n.status = "Read";
  }
}

@RestController
@RequestMapping("/api/documents")
@Transactional
class FilesApi {

  final Store store;
  final Auth auth;

  FilesApi(Store s, Auth a) {
    store = s;
    auth = a;
  }

  @PostMapping
  Map<?, ?> upload(
    Principal p,
    @RequestParam long applianceId,
    @RequestParam String kind,
    @RequestParam String title,
    @RequestParam MultipartFile file
  ) throws Exception {
    var u = auth.me(p);
    Document d = new Document();
    d.owner = u;
    d.appliance = store.one(Appliance.class, applianceId, u);
    byte[] data = file.getBytes();
    check(data.length >= 8 && data.length <= 5242880, "Choose a nonempty file up to 5 MB.");
    String prefix = HexFormat.of().formatHex(data, 0, 8);
    String name = Objects.toString(file.getOriginalFilename(), "").toLowerCase();
    d.mime =
      prefix.startsWith("255044462d") && name.endsWith(".pdf")
        ? "application/pdf"
        : prefix.startsWith("ffd8ff") && name.matches(".*\\.jpe?g")
          ? "image/jpeg"
          : prefix.equals("89504e470d0a1a0a") && name.endsWith(".png")
            ? "image/png"
            : "";
    check(
      !d.mime.isEmpty() && (!kind.equals("Photo") || d.mime.startsWith("image/")),
      "Select a valid JPEG, PNG or PDF. Photos must be images."
    );
    d.content = data;
    d.eventDate = now();
    put(d, "mime", d.mime);
    put(d, "date", now());
    put(d, "applianceId", applianceId);
    rename(d, title, kind);
    store.em().persist(d);
    return d.dto();
  }

  void rename(Document d, String title, String kind) {
    check(
      !title.isBlank() && title.length() < 220 && kind.length() < 80,
      "Check document name and type."
    );
    d.title = title;
    put(d, "title", title);
    put(d, "kind", kind);
  }

  @PutMapping("/{id}")
  void change(Principal p, @PathVariable long id, @RequestBody Map<String, String> f) {
    rename(store.one(Document.class, id, auth.me(p)), f.get("title"), f.get("kind"));
  }

  @GetMapping("/{id}/file")
  ResponseEntity<byte[]> view(
    Principal p,
    @PathVariable long id,
    @RequestParam(defaultValue = "false") boolean download
  ) {
    Document d = store.one(Document.class, id, auth.me(p));
    return ResponseEntity.ok()
      .contentType(MediaType.parseMediaType(d.mime))
      .header("Content-Security-Policy", "default-src 'none'; sandbox")
      .header(
        "Content-Disposition",
        (download ? ContentDisposition.attachment() : ContentDisposition.inline())
          .filename(d.title.replaceAll("[^a-zA-Z0-9._ -]", "_") + "." + d.mime.split("/")[1])
          .build()
          .toString()
      )
      .body(d.content);
  }
}

@RestController
@RequestMapping("/api/admin")
@Transactional
class Admin {

  final Store adminStore;
  final Accounts accounts;
  final Auth auth;

  Admin(Store s, Accounts u, Auth a) {
    adminStore = s;
    accounts = u;
    auth = a;
  }

  void guard(Principal p) {
    check("ADMIN".equals(auth.me(p).role), "Admin required.");
  }

  @GetMapping("/stats")
  Object stats(Principal p) {
    guard(p);
    var db = adminStore.em();
    return Map.of(
      "accounts",
      accounts
        .findAll()
        .stream()
        .map(a -> Map.of("id", a.id, "email", a.email, "enabled", a.enabled, "role", a.role))
        .toList(),
      "categories",
      db
        .createQuery("select a.category.title,count(a) from Appliance a group by a.category.title")
        .getResultList(),
      "analyses",
      db.createQuery("select count(d) from Decision d").getSingleResult(),
      "issues",
      db
        .createQuery("from Issue", Issue.class)
        .getResultList()
        .stream()
        .map(x -> Map.of("id", x.id, "title", x.title, "notes", x.get("notes"), "status", x.status))
        .toList()
    );
  }

  @PatchMapping("/accounts/{id}")
  void toggle(Principal p, @PathVariable long id) {
    guard(p);
    Account u = accounts.findById(id).orElseThrow();
    check(u.role.equals("USER"), "Cannot change admins.");
    u.enabled = !u.enabled;
  }

  @PatchMapping("/issues/{id}")
  void resolve(Principal p, @PathVariable long id) {
    guard(p);
    adminStore.em().find(Issue.class, id).status = "Resolved";
  }

  @PutMapping("/config")
  void config(Principal p, @RequestBody Map<String, String> f) {
    guard(p);
    Config c = new Config();
    for (String k : c.options.keySet())
      check(f.containsKey(k) && f.get(k).length() < 3000, "Check " + k);
    numeric(f, "threshold");
    check(
      Integer.parseInt(f.get("life")) > 0 && Integer.parseInt(f.get("life")) <= 365,
      "Check lifespan."
    );
    c.options = f;
    adminStore.em().merge(c);
  }
}

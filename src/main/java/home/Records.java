package home;

import static home.Auth.check;
import static home.Rules.*;
import static java.math.BigDecimal.*;

import jakarta.persistence.*;
import java.math.*;
import java.time.*;
import java.time.temporal.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Repository
class Store {

  @PersistenceContext
  EntityManager db;

  public EntityManager em() {
    return db;
  }

  <T extends Entry> List<T> list(Class<T> type, Account u) {
    return db
      .createQuery("from " + type.getSimpleName() + " e where e.owner=:u order by e.id desc", type)
      .setParameter("u", u)
      .getResultList();
  }

  <T extends Entry> T one(Class<T> type, long id, Account u) {
    T e = db.find(type, id);
    if (e == null || !e.owner.id.equals(u.id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return e;
  }
}

@Service
@Transactional
class Records {

  final Store store;
  final Accounts users;
  final Analytics analytics;

  Records(Store s, Accounts u, Analytics a) {
    store = s;
    users = u;
    analytics = a;
  }

  static final Map<String, Class<? extends Entry>> types = Map.ofEntries(
    Map.entry("appliances", Appliance.class),
    Map.entry("repairs", Repair.class),
    Map.entry("maintenance", Maintenance.class),
    Map.entry("warranties", Warranty.class),
    Map.entry("energy", Energy.class),
    Map.entry("decision", Decision.class),
    Map.entry("goals", Goal.class),
    Map.entry("contributions", Contribution.class),
    Map.entry("recycling", Disposal.class),
    Map.entry("documents", Document.class),
    Map.entry("notifications", Notice.class),
    Map.entry("issues", Issue.class)
  );
  static final Map<String, String> schema = Map.ofEntries(
    Map.entry(
      "appliances",
      "title category brand model serial date price seller lifespan condition watts hours location notes status efficiency days tariff"
    ),
    Map.entry(
      "repairs",
      "applianceId date title fault technician centre phone parts labour transport extra coverage status notes"
    ),
    Map.entry("warranties", "applianceId title start date duration components centre notes kind"),
    Map.entry("maintenance", "applianceId title date repeat interval cost notes status"),
    Map.entry("energy", "applianceId date watts hours days tariff newWatts"),
    Map.entry(
      "decision",
      "applianceId quote cover coverage danger future life price oldAnnual newAnnual exchange install years oldService newService"
    ),
    Map.entry("goals", "applianceId price saved exchange date preferred"),
    Map.entry("contributions", "applianceId goalId date cost"),
    Map.entry("recycling", "applianceId date status cost organization notes"),
    Map.entry("documents", "applianceId title kind date"),
    Map.entry("issues", "title notes")
  );
  static final Set<String> numbers = Set.of(
    "price lifespan watts hours days tariff parts labour transport extra coverage duration interval cost newWatts quote future life oldAnnual newAnnual exchange install years oldService newService saved preferred".split(
      " "
    )
  );
  static final Map<String, String> choices = Map.ofEntries(
    Map.entry(
      "appliances",
      "Working|Needs Maintenance|Under Repair|Not Working|Replaced|Sold|Donated|Recycled|Exchanged|Retired"
    ),
    Map.entry("maintenance", "Pending|Completed|Rescheduled|Cancelled|Overdue"),
    Map.entry("repairs", "Quotation Received|Pending|In Progress|Completed|Cancelled"),
    Map.entry("recycling", "Replaced|Sold|Donated|Recycled|Exchanged|Retired"),
    Map.entry("condition", "Excellent|Good|Fair|Poor|Critical"),
    Map.entry("repeat", "Once|Weekly|Monthly|Quarterly|Half-yearly|Yearly|Custom"),
    Map.entry("danger", "Yes|No"),
    Map.entry("cover", "None|Partial|Full"),
    Map.entry("efficiency", "High|Average|Low|Unknown")
  );

  static void validate(String type, Entry e, Map<String, String> input) {
    Map<String, String> f = new HashMap<>();
    for (String k : schema.get(type).split(" ")) {
      String v = input.getOrDefault(k, "").strip();
      check(v.length() <= (k.equals("notes") ? 3000 : 220), "Shorten " + k);
      if (numbers.contains(k) && !v.isBlank()) numeric(input, k);
      if (choices.containsKey(k) || k.equals("status")) check(
        Arrays.asList(choices.get(k.equals("status") ? type : k).split("\\|")).contains(v),
        "Choose " + k
      );
      if (
        Set.of(
          "title",
          "category",
          "date",
          "price",
          "lifespan",
          "years",
          "life",
          "quote",
          "oldAnnual",
          "newAnnual",
          "cost",
          "fault"
        ).contains(k) ||
        (type.equals("energy") && Set.of("watts", "hours", "days", "tariff").contains(k))
      ) check(!v.isEmpty(), "Enter " + k);
      f.put(k, v);
    }
    e.fields = f;
    for (String k : List.of("years", "life", "lifespan"))
      if (f.containsKey(k)) check(e.n(k).signum() > 0 && e.n(k).doubleValue() <= 365, "Check " + k);
    check(
      e.n("hours").doubleValue() <= 24 &&
        e.n("days").doubleValue() <= 31 &&
        e.n("watts").doubleValue() <= 10000000 &&
        e.n("tariff").doubleValue() <= 100000,
      "Check power, hours, usage days and tariff."
    );
    e.title = e.get("title");
    e.status = e.get("status");
    e.eventDate = LocalDate.parse(f.getOrDefault("date", now().toString()));
    put(e, "date", e.eventDate);
    if (Set.of("appliances", "repairs", "recycling", "contributions", "energy").contains(type)) check(
      !e.eventDate.isAfter(now()),
      "Date cannot be in the future."
    );
    if (e instanceof Item i && !(i instanceof Goal || i instanceof Document)) check(
      !e.eventDate.isBefore(i.appliance.eventDate),
      "Date precedes purchase."
    );
    e.amount = amount(e.n("cost"));
  }

  Category category(Account u, String name) {
    return store
      .list(Category.class, u)
      .stream()
      .filter(c -> name.equalsIgnoreCase(c.title))
      .findFirst()
      .orElseGet(() -> {
        Category c = new Category();
        c.owner = u;
        c.title = name;
        store.em().persist(c);
        return c;
      });
  }

  Entry save(Account u, String type, Long id, Map<String, String> f) {
    check(schema.containsKey(type) && !type.equals("documents"), "Unknown record.");
    check(
      id == null || !Set.of("decision", "recycling", "issues").contains(type),
      "Cannot edit this record."
    );
    Entry e;
    try {
      e =
        id == null
          ? types.get(type).getDeclaredConstructor().newInstance()
          : store.one(types.get(type), id, u);
    } catch (ReflectiveOperationException x) {
      throw new IllegalStateException(x);
    }
    boolean wasDone = done(e);
    String completed = e.get("completed");
    e.owner = u;
    if (id == null) e.currency = u.settings.options.get("currency");
    if (e instanceof Item i) {
      Appliance a = store.one(Appliance.class, Long.parseLong(f.get("applianceId")), u);
      check(id == null || i.appliance == a, "Cannot move a record.");
      i.appliance = a;
      f.put("applianceId", a.id.toString());
    }
    validate(type, e, f);
    switch (e) {
      case Appliance a -> {
        a.brand = a.get("brand");
        a.model = a.get("model");
        a.lifespan = a.n("lifespan").intValueExact();
        a.category = category(u, a.get("category"));
        a.amount = amount(a.n("price"));
        put(a, "archived", archived(a));
      }
      case Repair r -> r.amount = repair(r);
      case Warranty w -> check(
        !LocalDate.parse(w.get("start")).isAfter(w.eventDate),
        "Warranty expiry must follow its start."
      );
      case Maintenance m -> {
        if (m.get("repeat").equals("Custom")) check(
          m.n("interval").intValueExact() > 0 && m.n("interval").intValue() < 36500,
          "Enter a valid interval."
        );
        if (done(m)) {
          put(m, "completed", wasDone ? completed : now());
          if (!wasDone && next(m) != null) {
            var copy = new HashMap<>(m.fields);
            copy.put("status", "Pending");
            copy.put("date", next(m).toString());
            Maintenance next = (Maintenance) save(u, type, null, copy);
            next.currency = m.currency;
          }
        }
      }
      case Energy v -> energy(v);
      case Decision d -> {
        snapshot(u);
        put(d, "age", d.appliance.get("age"));
        put(d, "condition", d.appliance.get("condition"));
        put(d, "warranty", d.appliance.get("warranty"));
        put(d, "purchasePrice", d.appliance.amount);
        put(d, "purchaseCurrency", d.appliance.currency);
        put(d, "lastRepair", d.appliance.get("lastRepair"));
        put(d, "factors", d.appliance.get("factors"));
        decide(d, d.appliance, active(u, d.appliance));
      }
      case Goal g -> {
        g.amount = g.n("price");
        progress(g, List.of());
      }
      case Contribution c -> {
        c.goal = store.one(Goal.class, Long.parseLong(c.get("goalId")), u);
        check(
          c.goal.appliance == c.appliance && c.n("cost").signum() > 0,
          "Check goal and contribution."
        );
        c.currency = c.goal.currency;
      }
      case Disposal d -> {
        check(!archived(d.appliance), "Already archived.");
        d.appliance.status = d.status;
        put(d.appliance, "status", d.status);
        put(d.appliance, "archived", true);
      }
      case Issue x -> x.status = "Open";
      default -> throw new IllegalArgumentException();
    }
    if (id == null) store.em().persist(e);
    return e;
  }

  boolean archived(Appliance a) {
    return Set.of("Sold", "Replaced", "Donated", "Recycled", "Exchanged", "Retired").contains(a.status);
  }

  boolean active(Account u, Appliance a) {
    return store
      .list(Warranty.class, u)
      .stream()
      .anyMatch(w -> w.appliance == a && Set.of("Active", "Expiring soon").contains(warranty(w)));
  }

  void delete(Account u, String type, long id) {
    check(types.containsKey(type), "Unknown type.");
    Entry e = store.one(types.get(type), id, u);
    if (e instanceof Notice n) {
      n.status = "Deleted";
      return;
    }
    if (e instanceof Disposal d) {
      d.appliance.status = "Not Working";
      put(d.appliance, "status", "Not Working");
      put(d.appliance, "archived", false);
    }
    if (e instanceof Goal g) store
      .em()
      .createQuery("delete from Contribution where goal=:g")
      .setParameter("g", g)
      .executeUpdate();
    if (e instanceof Appliance a) {
      for (String k : List.of(
        "contributions",
        "goals",
        "documents",
        "maintenance",
        "energy",
        "repairs",
        "warranties",
        "decision",
        "recycling"
      ))
        store
          .em()
          .createQuery("delete from " + types.get(k).getSimpleName() + " where appliance=:a")
          .setParameter("a", a)
          .executeUpdate();
      for (Notice n : store.list(Notice.class, u))
        if (n.get("applianceId").equals(a.id.toString())) store.em().remove(n);
    }
    store.em().remove(e);
  }

  void erase(Account u) {
    for (Appliance a : store.list(Appliance.class, u)) delete(u, "appliances", a.id);
    for (Class<? extends Entry> t : List.of(Notice.class, Issue.class, Category.class))
      for (Entry e : store.list(t, u)) store.em().remove(e);
    users.delete(u);
  }

  void alert(Account u, Set<String> seen, Appliance a, String key, String page, String msg) {
    if (archived(a) || !"On".equals(u.settings.options.get("alerts")) || !seen.add(key)) return;
    Notice n = new Notice();
    n.owner = u;
    n.eventDate = now();
    n.title = a.title + " · " + msg;
    n.status = "Unread";
    n.dedup = key;
    put(n, "date", now());
    put(n, "title", n.title);
    put(n, "page", page);
    put(n, "applianceId", a.id);
    store.em().persist(n);
  }

  @Scheduled(fixedDelay = 3600000, initialDelay = 60000)
  public void schedule() {
    for (Account u : users.findAll()) if (u.enabled) snapshot(u);
  }

  Map<String, Object> snapshot(Account u) {
    var result = new HashMap<String, Object>();
    var seen = new HashSet<String>();
    for (Notice n : store.list(Notice.class, u)) seen.add(n.dedup);
    var reps = store.list(Repair.class, u);
    var jobs = store.list(Maintenance.class, u);
    var docs = store.list(Warranty.class, u);
    var pay = store.list(Contribution.class, u);
    var config = config();
    result.put("config", config);
    for (Warranty w : docs) {
      long days = ChronoUnit.DAYS.between(now(), w.eventDate);
      put(w, "daysLeft", days);
      put(w, "status", warranty(w));
      if (days >= 0 && days <= 30) alert(
        u,
        seen,
        w.appliance,
        "w" + w.id + w.eventDate + (days <= 7 ? "week" : days <= 15 ? "half" : "month"),
        "warranties",
        "Warranty expires " + w.eventDate
      );
    }
    for (Maintenance m : jobs)
      if (pending(m)) {
        long days = ChronoUnit.DAYS.between(now(), m.eventDate);
        put(m, "status", days < 0 ? "Overdue" : m.status);
        if (days <= Integer.parseInt(u.settings.options.get("lead"))) alert(
          u,
          seen,
          m.appliance,
          "m" + m.id + m.eventDate + (days < 0),
          "maintenance",
          m.title + (days < 0 ? " overdue since " : " due ") + m.eventDate
        );
      }
    for (Goal g : store.list(Goal.class, u)) {
      progress(
        g,
        pay
          .stream()
          .filter(c -> c.goal == g)
          .toList()
      );
      if (g.n("balance").signum() == 0) alert(
        u,
        seen,
        g.appliance,
        "g" + g.id,
        "goals",
        "Savings target reached"
      );
    }
    var devices = store.list(Appliance.class, u);
    var energyHistory = store.list(Energy.class, u);
    for (Appliance a : devices) {
      var history = reps
        .stream()
        .filter(r -> r.appliance == a && done(r))
        .sorted(Comparator.comparing((Repair r) -> r.eventDate).reversed())
        .toList();
      health(
        a,
        history,
        jobs
          .stream()
          .filter(m -> m.appliance == a)
          .toList()
      );
      put(a, "lastRepair", history.isEmpty() ? "None" : history.getFirst().eventDate);
      put(
        a,
        "warranty",
        docs
          .stream()
          .filter(w -> w.appliance == a)
          .map(Rules::warranty)
          .min(
            Comparator.comparingInt(List.of("Expiring soon", "Active", "Upcoming", "Expired")::indexOf)
          )
          .orElse("None")
      );
      for (String currency : List.of("INR", "USD", "EUR", "GBP", "AED")) {
        var local = history
          .stream()
          .filter(r -> currency.equals(r.currency))
          .toList();
        BigDecimal sum = local
          .stream()
          .map(r -> r.amount)
          .reduce(ZERO, BigDecimal::add);
        put(a, "spent" + currency, sum);
        put(
          a,
          "average" + currency,
          sum.divide(valueOf(Math.max(1, local.size())), 2, RoundingMode.HALF_UP)
        );
        if (
          currency.equals(a.currency) &&
          a.amount.signum() > 0 &&
          sum.compareTo(a.amount.multiply(new BigDecimal(config.get("threshold"))).movePointLeft(2)) >= 0
        ) alert(
          u,
          seen,
          a,
          "budget" + a.id,
          "decision",
          "Repair spending reached " + config.get("threshold") + "% of purchase price or more"
        );
      }
      if (a.n("health").intValue() < 45) alert(
        u,
        seen,
        a,
        "h" + a.id,
        "health",
        "Low health score. Consider an inspection."
      );
      var faults = new HashSet<String>();
      for (Repair r : history)
        if (r.eventDate.isAfter(now().minusYears(1)) && !faults.add(r.get("fault").toLowerCase())) alert(
          u,
          seen,
          a,
          "f" + a.id + "-" + history.getFirst().id,
          "repairs",
          "Repeated fault within a year. Consider inspection."
        );
      for (Repair r : reps)
        if (r.appliance == a && pending(r)) alert(
          u,
          seen,
          a,
          "q" + r.id,
          "repairs",
          "Open repair · " + r.title
        );
      var latest = energyHistory
        .stream()
        .filter(v -> v.appliance == a)
        .findFirst();
      put(a, "monthlyCost", latest.map(v -> v.amount).orElseGet(() -> monthly(a, "watts")));
      put(a, "energyCurrency", latest.map(v -> v.currency).orElse(a.currency));
    }
    result.put("report", analytics.create(devices, reps, jobs, store.list(Decision.class, u)));
    types.forEach((key, t) ->
      result.put(
        key,
        store
          .list(t, u)
          .stream()
          .filter(e -> !"Deleted".equals(e.status))
          .map(e -> {
            var m = e.dto();
            if (e instanceof Notice || e instanceof Issue) m.put("status", e.status);
            return m;
          })
          .toList()
      )
    );
    result.put(
      "profile",
      Map.of(
        "fullName",
        u.fullName,
        "email",
        u.email,
        "mobile",
        Objects.toString(u.mobile, ""),
        "photo",
        u.photo != null,
        "role",
        u.role
      )
    );
    result.put("settings", u.settings.options);
    return result;
  }

  Map<String, String> config() {
    Config c = store.em().find(Config.class, 1L);
    return c == null ? new Config().options : c.options;
  }
}

@Entity
class Config {

  @Id
  Long id = 1L;

  @Convert(converter = JsonFields.class)
  @Column(columnDefinition = "LONGTEXT")
  Map<String, String> options = new HashMap<>(
    Map.of(
      "threshold",
      "50",
      "categories",
      "Kitchen appliances, Home appliances, Entertainment, Personal electronics, Office equipment, Other",
      "life",
      "10",
      "service",
      "Check your manufacturer's recommended service intervals.",
      "eco",
      "Ask your manufacturer about take-back and exchange programmes. Donate working equipment or use an authorized electronics recycler.",
      "centres",
      ""
    )
  );
}

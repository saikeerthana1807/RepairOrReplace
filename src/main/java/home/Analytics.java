package home;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

record Expense(
  Long applianceId,
  String type,
  String title,
  LocalDate date,
  String currency,
  BigDecimal amount
) {}

record Totals(
  BigDecimal actual,
  BigDecimal repairs,
  BigDecimal openRepairs,
  BigDecimal monthlyPower,
  BigDecimal savings
) {}

record Report(List<Expense> expenses, Map<String, Totals> totals) {}

@Service
class Analytics {

  private static BigDecimal total(List<? extends Entry> rows, String currency) {
    return rows
      .stream()
      .filter(x -> currency.equals(x.currency))
      .map(x -> x.amount)
      .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  Report create(
    List<Appliance> appliances,
    List<Repair> repairs,
    List<Maintenance> jobs,
    List<Decision> decisions
  ) {
    List<Expense> expenses = new ArrayList<>();
    Map<Long, Decision> latest = new HashMap<>();
    for (Decision d : decisions)
      if (!"true".equals(d.appliance.get("archived"))) latest.putIfAbsent(d.appliance.id, d);
    for (Appliance a : appliances)
      expenses.add(new Expense(a.id, "Purchase", a.title, a.eventDate, a.currency, a.amount));
    for (Repair r : repairs)
      if (Rules.done(r)) expenses.add(
        new Expense(r.appliance.id, "Repair", r.title, r.eventDate, r.currency, r.amount)
      );
    for (Maintenance m : jobs)
      if (Rules.done(m)) expenses.add(
        new Expense(
          m.appliance.id,
          "Maintenance",
          m.title,
          LocalDate.parse(m.get("completed")),
          m.currency,
          m.amount
        )
      );
    expenses.sort(Comparator.comparing(Expense::date).reversed());
    Map<String, Totals> totals = new LinkedHashMap<>();
    for (String c : List.of("INR", "USD", "EUR", "GBP", "AED")) {
      BigDecimal actual = expenses
        .stream()
        .filter(e -> c.equals(e.currency()))
        .map(Expense::amount)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
      BigDecimal energy = appliances
        .stream()
        .filter(a -> !"true".equals(a.get("archived")) && c.equals(a.get("energyCurrency")))
        .map(a -> a.n("monthlyCost"))
        .reduce(BigDecimal.ZERO, BigDecimal::add);
      totals.put(
        c,
        new Totals(
          actual,
          total(repairs.stream().filter(Rules::done).toList(), c),
          total(repairs.stream().filter(Rules::pending).toList(), c),
          energy,
          total(new ArrayList<>(latest.values()), c)
        )
      );
    }
    return new Report(expenses, totals);
  }
}

@RestController
@Transactional
class AnalyticsController {

  final Records service;
  final Auth auth;

  AnalyticsController(Records service, Auth auth) {
    this.service = service;
    this.auth = auth;
  }

  @GetMapping("/api/analytics")
  Report report(Principal p) {
    return (Report) service.snapshot(auth.me(p)).get("report");
  }
}

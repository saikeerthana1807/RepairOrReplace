package home;

import static home.Auth.check;
import static java.math.BigDecimal.*;

import java.math.*;
import java.time.*;
import java.time.temporal.*;
import java.util.*;

class Rules {

  static LocalDate now() {
    return LocalDate.now();
  }

  static void numeric(Map<String, String> f, String k) {
    check(
      f.getOrDefault(k, "").matches("[0-9]{1,10}(\\.[0-9]{1,4})?"),
      "Check the amount for " + k + ". Use non-negative numbers."
    );
  }

  static BigDecimal amount(BigDecimal n) {
    return n.setScale(2, RoundingMode.HALF_UP);
  }

  static void put(Entry e, String k, Object v) {
    e.fields.put(k, v instanceof BigDecimal b ? amount(b).toPlainString() : v.toString());
  }

  static boolean done(Entry e) {
    return "Completed".equals(e.status);
  }

  static boolean pending(Entry e) {
    return !done(e) && !"Cancelled".equals(e.status);
  }

  static LocalDate next(Maintenance m) {
    LocalDate d = m.eventDate;
    return switch (m.get("repeat")) {
      case "Weekly" -> d.plusWeeks(1);
      case "Monthly" -> d.plusMonths(1);
      case "Quarterly" -> d.plusMonths(3);
      case "Half-yearly" -> d.plusMonths(6);
      case "Yearly" -> d.plusYears(1);
      case "Custom" -> d.plusDays(m.n("interval").intValueExact());
      default -> null;
    };
  }

  static String warranty(Warranty w) {
    long days = ChronoUnit.DAYS.between(now(), w.eventDate);
    return days < 0
      ? "Expired"
      : LocalDate.parse(w.get("start")).isAfter(now())
        ? "Upcoming"
        : days <= 30
          ? "Expiring soon"
          : "Active";
  }

  static BigDecimal repair(Repair r) {
    return amount(
      r
        .n("parts")
        .add(r.n("labour"))
        .add(r.n("transport"))
        .add(r.n("extra"))
        .subtract(r.n("coverage"))
        .max(ZERO)
    );
  }

  static BigDecimal monthly(Entry e, String watts) {
    return e
      .n(watts)
      .multiply(e.n("hours"))
      .multiply(e.n("days"))
      .multiply(e.n("tariff"))
      .movePointLeft(3);
  }

  static void energy(Energy e) {
    BigDecimal daily = e.n("watts").multiply(e.n("hours")).movePointLeft(3),
      units = daily.multiply(e.n("days"));
    e.amount = amount(monthly(e, "watts"));
    put(e, "daily", daily);
    put(e, "dailyCost", daily.multiply(e.n("tariff")));
    put(e, "units", units);
    put(e, "annualUnits", units.multiply(valueOf(12)));
    put(e, "annual", monthly(e, "watts").multiply(valueOf(12)));
    if (!e.get("newWatts").isEmpty()) {
      put(e, "newCost", monthly(e, "newWatts"));
      put(e, "saved", e.amount.subtract(e.n("newCost")));
      put(e, "yearSaved", e.n("saved").multiply(valueOf(12)));
    }
  }

  static void health(Appliance a, List<Repair> repairs, List<Maintenance> jobs) {
    double age = ChronoUnit.DAYS.between(a.eventDate, now()) / 365.2425;
    int recent = (int) repairs
      .stream()
      .filter(r -> r.eventDate.isAfter(now().minusYears(1)))
      .count();
    long late = jobs
      .stream()
      .filter(m -> pending(m) && m.eventDate.isBefore(now()))
      .count();
    int condition = switch (a.get("condition")) {
      case "Excellent" -> 25;
      case "Good" -> 21;
      case "Fair" -> 13;
      case "Poor" -> 5;
      default -> 0;
    };
    int efficiency = switch (a.get("efficiency")) {
      case "High" -> 15;
      case "Low" -> 3;
      default -> 10;
    };
    int life = (int) Math.round(25 * Math.max(0, 1 - age / a.lifespan)),
      reliability = Math.max(0, 20 - recent * 5 - Math.max(0, repairs.size() - recent)),
      service = (int) Math.max(0, (jobs.stream().anyMatch(Rules::done) ? 15 : 10) - late * 5);
    int score = life + condition + efficiency + reliability + service;
    put(a, "health", score);
    put(
      a,
      "grade",
      score >= 85
        ? "Excellent"
        : score >= 70
          ? "Good"
          : score >= 45
            ? "Needs attention"
            : score >= 25
              ? "Poor"
              : "Critical"
    );
    put(
      a,
      "factors",
      "Age " +
        life +
        "/25 · Condition " +
        condition +
        "/25 · Reliability " +
        reliability +
        "/20 · Maintenance " +
        service +
        "/15 · Efficiency " +
        efficiency +
        "/15"
    );
    put(a, "age", valueOf(age));
    put(a, "remaining", valueOf(Math.max(0, a.lifespan - age)));
    put(a, "recent", recent);
    put(a, "repairs", repairs.size());
  }

  static void decide(Decision d, Appliance a, boolean active) {
    BigDecimal years = d.n("years"),
      quote = d.n("quote"),
      discount = switch (d.get("cover")) {
        case "Full" -> quote;
        case "Partial" -> d.n("coverage");
        default -> ZERO;
      };
    check(
      active || d.get("cover").equals("None"),
      "Record an active warranty before applying coverage."
    );
    check(
      !d.get("cover").equals("Partial") || (discount.signum() > 0 && discount.compareTo(quote) < 0),
      "Enter coverage between zero and the quote."
    );
    BigDecimal net = quote.subtract(discount),
      oldPower = years.multiply(d.n("oldAnnual")),
      newPower = years.multiply(d.n("newAnnual"));
    BigDecimal repair = amount(net.add(d.n("future")).add(d.n("oldService")).add(oldPower)),
      replace = amount(
        d.n("price").add(d.n("install")).add(newPower).add(d.n("newService")).subtract(d.n("exchange"))
      );
    check(
      d.n("exchange").compareTo(d.n("price").add(d.n("install"))) <= 0,
      "Exchange exceeds purchase and installation."
    );
    BigDecimal diff = repair.subtract(replace).abs();
    put(d, "net", net);
    put(d, "oldPower", oldPower);
    put(d, "newPower", newPower);
    put(d, "repair", repair);
    put(d, "replace", replace);
    put(d, "difference", diff);
    String result, why;
    if ("Yes".equals(d.get("danger"))) {
      result = "Further technical inspection required";
      why =
        "A potential hazard was reported. Do not use the appliance. Seek professional inspection before considering costs.";
    } else if ("Full".equals(d.get("cover"))) {
      result = "Warranty service recommended";
      why =
        "You confirmed full coverage. The current repair costs you nothing. Confirm future costs with the provider.";
    } else if (a.get("condition").equals("Critical") || d.n("life").compareTo(years) < 0) {
      result = "Further technical inspection required";
      why =
        "The condition or projected life may prevent use for the full period. The totals assume both options last throughout.";
    } else if (diff.compareTo(repair.max(replace).multiply(new BigDecimal("0.05"))) <= 0) {
      result = "Both options are comparable";
      why = "The estimates are within 5%. Consider reliability and the new warranty.";
    } else if (repair.compareTo(replace) > 0) {
      result = "Replacement recommended";
      why = "Buying new costs less after exchange, installation, service and electricity.";
    } else if (a.n("recent").intValue() >= 3 || a.n("health").intValue() < 30) {
      result = "Further technical inspection required";
      why = "Repair costs less, but recurring failures or poor health call for inspection.";
    } else {
      result = "Repair recommended";
      why = "Repair has the lower projected cost and the expected life covers this period.";
    }
    d.title = result;
    put(d, "title", result);
    put(
      d,
      "why",
      why +
        " Health " +
        a.get("health") +
        "/100. " +
        a.get("recent") +
        " completed repairs in the past year. Previous spending is excluded."
    );
    d.amount = result.startsWith("Replacement") || result.startsWith("Repair ") ? diff : ZERO;
  }

  static void progress(Goal g, List<Contribution> entries) {
    BigDecimal total = g.n("saved").add(
        entries
          .stream()
          .map(c -> c.amount)
          .reduce(ZERO, BigDecimal::add)
      ),
      target = g.n("price").subtract(g.n("exchange"));
    check(target.signum() > 0, "Price must exceed exchange value.");
    BigDecimal left = target.subtract(total).max(ZERO);
    long months = Math.max(1, ChronoUnit.MONTHS.between(YearMonth.now(), YearMonth.from(g.eventDate)));
    put(g, "balance", left);
    put(g, "total", total);
    put(
      g,
      "percent",
      total.multiply(valueOf(100)).divide(target, 0, RoundingMode.DOWN).min(valueOf(100))
    );
    put(g, "monthly", left.divide(valueOf(months), 2, RoundingMode.UP));
    put(
      g,
      "finish",
      left.signum() == 0
        ? "Complete"
        : g.n("preferred").signum() == 0
          ? "Set a monthly amount"
          : now()
              .plusMonths(left.divide(g.n("preferred"), 0, RoundingMode.UP).longValue())
              .toString()
    );
  }
}

package home;

import static home.Rules.*;
import static org.junit.jupiter.api.Assertions.*;

import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;

class RulesTest {

  Appliance a = new Appliance();
  Decision d = new Decision();

  @BeforeEach
  void setup() {
    a.fields.putAll(Map.of("health", "65", "recent", "2", "condition", "Fair", "spentINR", "8000"));
    d.fields.putAll(
      Map.of(
        "price",
        "18000",
        "quote",
        "5000",
        "future",
        "6000",
        "exchange",
        "2000",
        "oldAnnual",
        "4000",
        "newAnnual",
        "1500",
        "years",
        "3",
        "life",
        "3",
        "cover",
        "None",
        "danger",
        "No"
      )
    );
  }

  @Test
  void example() {
    decide(d, a, false);
    assertEquals("23000.00", d.get("repair"));
    assertEquals("20500.00", d.get("replace"));
    assertEquals("2500.00", d.amount.toPlainString());
    assertEquals("Replacement recommended", d.title);
  }

  @Test
  void safetyAndWarranty() {
    put(d, "cover", "Full");
    assertThrows(IllegalArgumentException.class, () -> decide(d, a, false));
    decide(d, a, true);
    assertEquals("0.00", d.get("net"));
    put(d, "danger", "Yes");
    decide(d, a, true);
    assertTrue(d.title.startsWith("Further"));
  }

  @Test
  void partial() {
    put(d, "cover", "Partial");
    put(d, "coverage", 2500);
    decide(d, a, true);
    assertEquals("Both options are comparable", d.title);
    put(d, "price", 40000);
    decide(d, a, true);
    assertEquals("Repair recommended", d.title);
  }

  @Test
  void electricity() {
    Energy e = new Energy();
    e.fields.putAll(
      Map.of("watts", "1500", "hours", "5", "days", "30", "tariff", "8", "newWatts", "900")
    );
    energy(e);
    assertEquals("225.00", e.get("units"));
    assertEquals("720.00", e.get("saved"));
    assertEquals("8640.00", e.get("yearSaved"));
  }

  @Test
  void recurrence() {
    Maintenance m = new Maintenance();
    m.eventDate = LocalDate.of(2028, 1, 31);
    put(m, "repeat", "Monthly");
    assertEquals(LocalDate.of(2028, 2, 29), next(m));
  }

  @Test
  void totals() {
    Repair r = new Repair();
    r.fields.putAll(Map.of("labour", "3000", "coverage", "500", "transport", "50"));
    assertEquals("2550.00", repair(r).toPlainString());
  }
}

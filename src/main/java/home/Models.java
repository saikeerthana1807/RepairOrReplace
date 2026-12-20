package home;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

@Entity
@Table(name = "users")
class Account {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  @Column(unique = true, nullable = false)
  String email;

  @Lob
  @Column(columnDefinition = "LONGBLOB")
  byte[] photo;

  String photoType;
  String fullName,
    mobile,
    hash,
    role = "USER",
    resetCode;
  Instant created = Instant.now(),
    expires;
  boolean enabled = true;

  @OneToOne(cascade = CascadeType.ALL)
  Preferences settings = new Preferences();
}

interface Accounts extends JpaRepository<Account, Long> {
  Optional<Account> findByEmail(String email);
  Optional<Account> findByResetCode(String code);
}

@Entity
@Table(name = "user_settings")
class Preferences {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  @Convert(converter = JsonFields.class)
  @Column(columnDefinition = "LONGTEXT")
  Map<String, String> options = new HashMap<>(
    Map.of(
      "currency",
      "INR",
      "tariff",
      "8",
      "years",
      "3",
      "lead",
      "7",
      "theme",
      "Light",
      "alerts",
      "On",
      "dashboard",
      "Detailed"
    )
  );
}

@Converter
class JsonFields implements AttributeConverter<Map<String, String>, String> {

  static final ObjectMapper json = new ObjectMapper();

  public String convertToDatabaseColumn(Map<String, String> x) {
    try {
      return json.writeValueAsString(x);
    } catch (Exception e) {
      throw new IllegalArgumentException();
    }
  }

  public Map<String, String> convertToEntityAttribute(String x) {
    try {
      return json.readValue(x, new TypeReference<>() {});
    } catch (Exception e) {
      throw new IllegalArgumentException();
    }
  }
}

@MappedSuperclass
abstract class Entry {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  @ManyToOne(optional = false)
  Account owner;

  @Column(length = 600)
  String title;

  String status, currency;
  LocalDate eventDate;

  @Column(precision = 19, scale = 2)
  BigDecimal amount;

  @Convert(converter = JsonFields.class)
  @Column(columnDefinition = "LONGTEXT")
  Map<String, String> fields = new HashMap<>();

  @Version
  long revision;

  String get(String k) {
    return fields.getOrDefault(k, "");
  }

  BigDecimal n(String k) {
    return new BigDecimal(get(k).isBlank() ? "0" : get(k));
  }

  Map<String, Object> dto() {
    var m = new HashMap<String, Object>(fields);
    m.put("id", id);
    m.put("currency", currency);
    m.put("amount", amount);
    return m;
  }
}

@Entity
@Table(name = "categories")
class Category extends Entry {}

@Entity
@Table(name = "appliances")
class Appliance extends Entry {

  @ManyToOne
  Category category;

  String brand, model;
  int lifespan;
}

@MappedSuperclass
abstract class Item extends Entry {

  @ManyToOne(optional = false)
  Appliance appliance;
}

@Entity
@Table(name = "repair_records")
class Repair extends Item {}

@Entity
@Table(name = "maintenance_schedules")
class Maintenance extends Item {}

@Entity
@Table(name = "warranties")
class Warranty extends Item {}

@Entity
@Table(name = "energy_records")
class Energy extends Item {}

@Entity
@Table(name = "recommendations")
class Decision extends Item {}

@Entity
@Table(name = "savings_goals")
class Goal extends Item {}

@Entity
@Table(name = "savings_contributions")
class Contribution extends Item {

  @ManyToOne(optional = false)
  Goal goal;
}

@Entity
@Table(name = "disposal_records")
class Disposal extends Item {}

@Entity
@Table(name = "documents")
class Document extends Item {

  String mime;

  @Basic(fetch = FetchType.LAZY)
  @Lob
  @Column(columnDefinition = "LONGBLOB")
  byte[] content;
}

@Entity
@Table(
  name = "notifications",
  uniqueConstraints = @UniqueConstraint(columnNames = { "owner_id", "dedup" })
)
class Notice extends Entry {

  String dedup;
}

@Entity
class Issue extends Entry {}

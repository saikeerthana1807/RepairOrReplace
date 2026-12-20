package home;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.*;
import org.springframework.test.web.servlet.*;

@SpringBootTest(
  properties = {
    "spring.datasource.url=jdbc:h2:mem:test;MODE=MySQL;DATABASE_TO_LOWER=TRUE",
    "spring.datasource.username=sa",
    "spring.jpa.hibernate.ddl-auto=create-drop",
  }
)
@AutoConfigureMockMvc
class ApiTest {

  @Autowired
  MockMvc mvc;

  @Autowired
  ObjectMapper json;

  MockHttpSession session;
  String csrf;

  void token() throws Exception {
    var r = mvc.perform(get("/api/public/token").session(session)).andReturn();
    csrf = json.readTree(r.getResponse().getContentAsString()).get("token").asText();
  }

  void register(String email) throws Exception {
    session = new MockHttpSession();
    token();
    String pw = "Sample123";
    var f = Map.of("fullName", "Test Name", "email", email, "password", pw, "confirm", pw);
    send("public/register", f, 200);
    send("public/register", f, 400);
    mvc
      .perform(
        post("/api/login")
          .session(session)
          .header("X-CSRF-TOKEN", csrf)
          .param("username", email)
          .param("password", "wrong")
      )
      .andExpect(status().isUnauthorized());
    mvc
      .perform(
        post("/api/login")
          .session(session)
          .header("X-CSRF-TOKEN", csrf)
          .param("username", email)
          .param("password", pw)
      )
      .andExpect(status().isNoContent());
    token();
  }

  JsonNode send(String path, Object f, int code) throws Exception {
    var res = mvc
      .perform(
        post("/api/" + path)
          .session(session)
          .header("X-CSRF-TOKEN", csrf)
          .contentType("application/json")
          .content(json.writeValueAsBytes(f))
      )
      .andExpect(status().is(code))
      .andReturn();
    return json.readTree(res.getResponse().getContentAsString());
  }

  JsonNode state() throws Exception {
    return json.readTree(
      mvc
        .perform(get("/api/state").session(session))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString()
    );
  }

  @Test
  void lifecycle() throws Exception {
    mvc.perform(get("/api/state")).andExpect(status().isUnauthorized());
    register("first@example.test");
    assertEquals(0, state().get("appliances").size());
    var a = Map.of(
      "title",
      "Washer",
      "category",
      "Home",
      "date",
      "2020-01-01",
      "lifespan",
      "10",
      "status",
      "Working",
      "condition",
      "Good",
      "efficiency",
      "Average",
      "price",
      "20000"
    );
    String id = send("appliances", a, 200).get("id").asText();
    send(
      "repairs",
      Map.of(
        "applianceId",
        id,
        "date",
        "2022-01-01",
        "status",
        "Completed",
        "title",
        "Leak",
        "fault",
        "Seal",
        "labour",
        "100"
      ),
      200
    );
    send(
      "repairs",
      Map.of(
        "applianceId",
        id,
        "date",
        "2022-02-01",
        "status",
        "Pending",
        "title",
        "Leak",
        "fault",
        "Seal",
        "labour",
        "500"
      ),
      200
    );
    send(
      "warranties",
      Map.of(
        "applianceId",
        id,
        "start",
        "2020-01-01",
        "title",
        "Plan",
        "date",
        LocalDate.now().plusDays(7).toString()
      ),
      200
    );
    send(
      "maintenance",
      Map.of(
        "applianceId",
        id,
        "date",
        LocalDate.now().toString(),
        "title",
        "Filter",
        "repeat",
        "Monthly",
        "status",
        "Completed",
        "cost",
        "200"
      ),
      200
    );
    var d = new HashMap<>(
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
    d.put("applianceId", id);
    assertEquals("23000.00", send("decision/analyze", d, 200).get("repair").asText());
    d.put("quote", "-1");
    send("decision/analyze", d, 400);
    d.remove("quote");
    send("decision/analyze", d, 400);
    var goal = send(
      "goals",
      Map.of(
        "applianceId",
        id,
        "price",
        "30000",
        "saved",
        "6000",
        "date",
        LocalDate.now().plusMonths(6).toString()
      ),
      200
    );
    send(
      "contributions",
      Map.of(
        "applianceId",
        id,
        "goalId",
        goal.get("id").asText(),
        "date",
        LocalDate.now().toString(),
        "cost",
        "24000"
      ),
      200
    );
    var s = state();
    assertEquals("100.00", s.at("/appliances/0/spentINR").asText());
    assertEquals(2, s.get("maintenance").size());
    assertEquals("100.00", s.at("/goals/0/percent").asText());
    assertEquals(3, s.get("notifications").size());
    assertEquals(3, state().get("notifications").size());
    var doc = mvc
      .perform(
        multipart("/api/documents")
          .file(new MockMultipartFile("file", "invoice.pdf", "application/pdf", "%PDF-1.4".getBytes()))
          .param("applianceId", id)
          .param("kind", "Manual")
          .param("title", "Test")
          .session(session)
          .header("X-CSRF-TOKEN", csrf)
      )
      .andExpect(status().isOk())
      .andReturn();
    String file =
      "/api/documents/" +
      json.readTree(doc.getResponse().getContentAsString()).get("id").asText() +
      "/file";
    mvc.perform(get(file).session(session)).andExpect(status().isOk());
    var original = session;
    var originalToken = csrf;
    register("second@example.test");
    assertEquals(0, state().get("appliances").size());
    mvc.perform(get(file).session(session)).andExpect(status().isNotFound());
    mvc.perform(get("/api/appliances/" + id).session(session)).andExpect(status().isNotFound());
    mvc.perform(get("/api/admin/stats").session(session)).andExpect(status().isForbidden());
    mvc
      .perform(
        delete("/api/appliances/" + id)
          .session(original)
          .header("X-CSRF-TOKEN", originalToken)
      )
      .andExpect(status().isOk());
    mvc
      .perform(post("/api/logout").session(session).header("X-CSRF-TOKEN", csrf))
      .andExpect(status().isNoContent());
  }
}

package home;

import java.security.Principal;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

abstract class CreateController {

  final Auth auth;
  final Records service;
  final String type;

  CreateController(Auth auth, Records service, String type) {
    this.auth = auth;
    this.service = service;
    this.type = type;
  }

  @PostMapping
  @Transactional
  public Map<String, Object> add(Principal principal, @RequestBody Map<String, String> fields) {
    return service.save(auth.me(principal), type, null, fields).dto();
  }
}

@RestController
@RequestMapping("/api/appliances")
class ApplianceController extends CreateController {

  ApplianceController(Auth a, Records r) {
    super(a, r, "appliances");
  }
}

@RestController
@RequestMapping("/api/repairs")
class RepairController extends CreateController {

  RepairController(Auth a, Records r) {
    super(a, r, "repairs");
  }
}

@RestController
@RequestMapping("/api/warranties")
class WarrantyController extends CreateController {

  WarrantyController(Auth a, Records r) {
    super(a, r, "warranties");
  }
}

@RestController
@RequestMapping("/api/maintenance")
class MaintenanceController extends CreateController {

  MaintenanceController(Auth a, Records r) {
    super(a, r, "maintenance");
  }
}

@RestController
@RequestMapping("/api/energy")
class EnergyController extends CreateController {

  EnergyController(Auth a, Records r) {
    super(a, r, "energy");
  }
}

@RestController
@RequestMapping({ "/api/decision", "/api/decision/analyze" })
class DecisionController extends CreateController {

  DecisionController(Auth a, Records r) {
    super(a, r, "decision");
  }
}

@RestController
@RequestMapping("/api/goals")
class GoalController extends CreateController {

  GoalController(Auth a, Records r) {
    super(a, r, "goals");
  }
}

@RestController
@RequestMapping("/api/contributions")
class ContributionController extends CreateController {

  ContributionController(Auth a, Records r) {
    super(a, r, "contributions");
  }
}

@RestController
@RequestMapping("/api/recycling")
class DisposalController extends CreateController {

  DisposalController(Auth a, Records r) {
    super(a, r, "recycling");
  }
}

@RestController
@RequestMapping("/api/issues")
class IssueController extends CreateController {

  IssueController(Auth a, Records r) {
    super(a, r, "issues");
  }
}

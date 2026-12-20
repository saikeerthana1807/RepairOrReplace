const $ = (s) => document.querySelector(s),
  $$ = (s) => [...document.querySelectorAll(s)],
  ico = (n) => '<i data-lucide="' + n + '"></i>',
  icons = () => lucide.createIcons(),
  esc = (v) => String(v ?? "").replace(/[&<>"']/g, (x) => "&#" + x.charCodeAt(0) + ";");
const cards = [
  [
    "scale",
    "Smart Repair Analysis",
    "Compare the cost of repairing an appliance with buying a new one.",
  ],
  [
    "heart-pulse",
    "Appliance Health Score",
    "See how age, repairs and maintenance affect each appliance’s condition.",
  ],
  [
    "shield-check",
    "Warranty Tracking",
    "Keep coverage details handy and get reminders before warranties expire.",
  ],
  [
    "calendar-check",
    "Maintenance Reminders",
    "Plan recurring service visits and track completed tasks.",
  ],
  ["zap", "Electricity Costs", "Estimate electricity use and compare more efficient alternatives."],
  [
    "chart-no-axes-combined",
    "Expense Reports",
    "See where your money goes across purchases, repairs and servicing.",
  ],
  ["piggy-bank", "Savings Planner", "Set a replacement budget and track monthly contributions."],
  ["files", "Digital Documents", "Store invoices, service receipts and warranty certificates together."],
  [
    "recycle",
    "Responsible Recycling",
    "Record donations, trade-ins and recycling without losing your history.",
  ],
];
$("#cards").innerHTML = cards
  .map(
    ([i, t, p]) =>
      '<article><span class="tile">' + ico(i) + "</span><h3>" + t + "</h3><p>" + p + "</p></article>",
  )
  .join("");
const modal = $("#modal"),
  landing = $("#landing"),
  work = $("#workspace"),
  brand = $(".brand").outerHTML;
let data,
  csrf,
  mail,
  route = "",
  charts = [],
  timer,
  focusId = "",
  filter = {},
  month = new Date(),
  admin;
const today = () =>
  new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 10);
function toast(msg) {
  clearTimeout(timer);
  $("#toast").hidden = false;
  $("#toast").textContent = msg;
  timer = setTimeout(() => ($("#toast").hidden = true), 4000);
}
function fail(e) {
  let err = $("dialog[open] .error");
  if (err) {
    err.textContent = e.message;
    err.scrollIntoView({ block: "nearest" });
  } else toast(e.message);
}
async function api(path, method = "GET", f) {
  $("#loading").hidden = false;
  try {
    let headers = {},
      body = f;
    if (method != "GET") {
      if (!csrf) await token();
      headers["X-CSRF-TOKEN"] = csrf;
    }
    if (f && !(f instanceof FormData || f instanceof URLSearchParams)) {
      body = JSON.stringify(f);
      headers["Content-Type"] = "application/json";
    }
    let r = await fetch("/api/" + path, { method, headers, body }),
      txt = await r.text(),
      res;
    try {
      res = JSON.parse(txt);
    } catch {}
    if (!r.ok) {
      if ([401, 403].includes(r.status)) {
        csrf = null;
        if (path !== "login") {
          data = null;
          modal.close();
          location.hash = "login";
        }
      }
      throw Error(
        res?.message ||
          (path === "login"
            ? "Incorrect email or password."
            : r.status === 403
              ? "Session expired. Please try again."
              : "Please sign in again."),
      );
    }
    return res;
  } finally {
    $("#loading").hidden = true;
  }
}
async function token() {
  let obj = await api("public/token");
  csrf = obj.token;
  mail = obj.mail;
}
const button = (doit, title, icon = "", cls = "btn secondary") =>
  '<button type="button" data-do="' +
  esc(doit) +
  '" class="' +
  cls +
  '" title="' +
  esc(title) +
  '">' +
  (icon ? ico(icon) : "") +
  (cls === "icon" ? "" : esc(title)) +
  "</button>";
function popup(title, html, wide = false) {
  modal.className = wide ? "wide" : "";
  modal.innerHTML =
    '<div class="row"><h2>' +
    esc(title) +
    "</h2>" +
    button("close", "Close", "x", "icon") +
    "</div>" +
    html;
  if (!modal.open) modal.showModal();
  icons();
  modal.scrollTop = 0;
}
modal.onclose = () => {
  if (!modal.open && /^(login|register|forgot|reset)/.test(location.hash.slice(1)))
    history.replaceState(null, "", location.pathname);
};
function form(title, fields, submit, save, wide = false, info = "", bottom = "") {
  popup(
    title,
    info +
      '<form><div class="fields">' +
      fields +
      '</div><div class="error" role="alert"></div><button class="btn" type="submit">' +
      submit +
      "</button>" +
      bottom +
      "</form>",
    wide,
  );
  $("dialog form").onsubmit = async (ev) => {
    ev.preventDefault();
    let b = $("dialog [type=submit]");
    b.disabled = true;
    let fd = new FormData(ev.target);
    try {
      await save(Object.fromEntries(fd), fd);
    } catch (e) {
      fail(e);
    } finally {
      b.disabled = false;
    }
  };
}
function input(k, label, val = "", type = "text", attrs = "", full = false) {
  let opt = Array.isArray(type),
    pw = type === "password",
    tag = 'name="' + k + '" ' + attrs,
    html = opt
      ? "<select " +
        tag +
        ">" +
        type
          .map((v) => {
            let [id, t] = Array.isArray(v) ? v : [v, v];
            return (
              '<option value="' +
              esc(id) +
              '" ' +
              (id == val ? "selected" : "") +
              ">" +
              esc(t) +
              "</option>"
            );
          })
          .join("") +
        "</select>"
      : type === "textarea"
        ? "<textarea " + tag + ">" + esc(val) + "</textarea>"
        : "<input " + tag + ' type="' + type + '" value="' + esc(val) + '">';
  return (
    '<label class="' +
    (full ? "full" : "") +
    '">' +
    esc(label) +
    (pw
      ? '<div class="password">' +
        html +
        button("eye", "Show or hide password", "eye", "icon") +
        "</div>"
      : html) +
    "</label>"
  );
}
const userFields = (u = {}) =>
  input("fullName", "Full name", u.fullName, "text", 'required maxlength="99"', true) +
  input("email", "Email address", u.email, "email", "required", true) +
  input("mobile", "Mobile number (optional)", u.mobile, "tel", "", true);
const password = (k, l, req = true) => input(k, l, "", "password", req ? "required" : "", true);
const newPass = (req = true) =>
  password("password", "Password (8+ characters with a letter and number)", req) +
  password("confirm", "Confirm password", req);
async function authPage(page) {
  await token();
  let reg = page === "register",
    login = page === "login",
    forgot = page === "forgot";
  if (forgot && !mail)
    return popup(
      "Forgot password",
      '<p>Email recovery isn’t configured on this server. Contact the server administrator for help.</p><br><a href="#login" class="link">Back to login</a>',
    );
  let email = input("email", "Email address", "", "email", "required", true);
  form(
    reg ? "Create account" : login ? "Welcome back" : forgot ? "Forgot password" : "Reset password",
    reg
      ? userFields() + newPass()
      : login
        ? email +
          password("password", "Password") +
          '<div class="row full"><label class="flex"><input type="checkbox" name="remember-me">Remember me</label><a class="link" href="#forgot">Forgot password?</a></div>'
        : forgot
          ? email
          : newPass(),
    reg ? "Create Account" : login ? "Login" : forgot ? "Send reset link" : "Save password",
    async (f) => {
      if (f.confirm !== undefined && f.password !== f.confirm) throw Error("Passwords must match.");
      if (reg) await api("public/register", "POST", f);
      if (login || reg) {
        await api(
          "login",
          "POST",
          new URLSearchParams({
            username: f.email,
            password: f.password,
            ...(f["remember-me"] ? { "remember-me": "on" } : {}),
          }),
        );
        csrf = null;
        await token();
        modal.close();
        location.hash = "dashboard";
      } else {
        await api("public/" + page, "POST", { ...f, code: location.hash.split("/")[1] });
        location.hash = "login";
        toast(forgot ? "If registered, check your email." : "Password changed.");
      }
    },
    false,
    "",
    '<a class="link" href="#' +
      (login ? "register" : "login") +
      '">' +
      (login ? "New here? Create an account" : "Back to login") +
      "</a>",
  );
}
const pages = {
  dashboard: ["Dashboard", "layout-dashboard"],
  appliances: ["My Appliances", "washing-machine", "Add appliance"],
  repairs: ["Repair History", "wrench", "Add repair record"],
  decision: ["Smart Decision", "scale", "Compare options"],
  health: ["Health Score", "heart-pulse"],
  warranties: ["Warranty Tracker", "shield-check", "Add warranty"],
  maintenance: ["Maintenance Calendar", "calendar-days", "Schedule maintenance"],
  energy: ["Energy Calculator", "zap", "Calculate electricity"],
  analytics: ["Expense Analytics", "chart-column"],
  goals: ["Savings Planner", "piggy-bank", "Create goal"],
  documents: ["Documents", "files", "Upload document"],
  notifications: ["Notifications", "bell"],
  recycling: ["Recycling", "recycle", "Retire appliance"],
  profile: ["Profile", "user-round"],
  settings: ["Settings", "settings"],
  admin: ["Administration", "shield"],
  contributions: ["Contributions", "coins", "Record contribution"],
  issues: ["Support", "message-square", "Report an issue"],
};
const names = {
  title: "Name",
  category: "Category",
  brand: "Brand",
  model: "Model number",
  serial: "Serial number",
  date: "Date",
  price: "Purchase price",
  seller: "Seller",
  lifespan: "Expected lifespan (years)",
  condition: "Physical condition",
  watts: "Power (W)",
  hours: "Daily hours",
  days: "Usage days per month",
  tariff: "Tariff per kWh",
  location: "Location",
  notes: "Notes",
  status: "Status",
  efficiency: "Energy efficiency",
  fault: "Fault category",
  technician: "Technician",
  centre: "Service centre",
  phone: "Contact number",
  parts: "Spare parts",
  labour: "Labour",
  transport: "Transportation",
  extra: "Other charges",
  coverage: "Coverage or discount",
  start: "Warranty start",
  duration: "Duration (months)",
  components: "Covered components",
  kind: "Document type",
  repeat: "Frequency",
  interval: "Custom interval (days)",
  cost: "Cost",
  newWatts: "Replacement power (W)",
  quote: "Current repair quote",
  cover: "Confirmed fault coverage",
  danger: "Sparking, smoke, overheating or gas leak?",
  future: "Future repairs over period",
  life: "Years of life after repair",
  oldAnnual: "Current annual electricity cost",
  newAnnual: "New annual electricity cost",
  exchange: "Exchange value",
  install: "Installation",
  years: "Comparison years",
  oldService: "Total service (existing)",
  newService: "Total service (new)",
  saved: "Already saved",
  preferred: "Preferred monthly saving",
  organization: "Organization",
  currency: "Currency",
  lead: "Reminder lead time (days)",
  theme: "Theme",
  alerts: "Notifications",
  dashboard: "Dashboard",
  threshold: "Repair alert (% of price)",
  categories: "Categories (comma-separated)",
  service: "Maintenance guidance",
  eco: "Recycling guidance",
  centres: "Verified collection centres",
};
const status = [
  "Working",
  "Needs Maintenance",
  "Under Repair",
  "Not Working",
  "Replaced",
  "Sold",
  "Donated",
  "Recycled",
  "Exchanged",
  "Retired",
];
const choices = {
  condition: ["Excellent", "Good", "Fair", "Poor", "Critical"],
  efficiency: ["Unknown", "High", "Average", "Low"],
  repeat: ["Once", "Weekly", "Monthly", "Quarterly", "Half-yearly", "Yearly", "Custom"],
  cover: ["None", "Partial", "Full"],
  danger: [["", "Choose Yes or No"], "No", "Yes"],
  currency: ["INR", "USD", "EUR", "GBP", "AED"],
  theme: ["Light", "Dark"],
  alerts: ["On", "Off"],
  dashboard: ["Detailed", "Compact"],
  kind: [
    "Purchase invoice",
    "Warranty certificate",
    "Repair receipt",
    "Service agreement",
    "Manual",
    "Insurance",
    "Maintenance record",
    "Photo",
    "Other",
  ],
};
const schema = {
  appliances:
    "title! category! brand model serial date! price! seller lifespan! status condition efficiency location watts hours days tariff notes",
  repairs:
    "date! title! fault! status technician centre phone parts labour transport extra coverage notes",
  warranties: "title! kind start! duration date! components centre notes",
  maintenance: "title! date! repeat interval cost! status notes",
  energy: "date! watts! hours! days! tariff! newWatts",
  decision:
    "danger! years! quote! cover coverage future life! oldAnnual! oldService price! exchange install newAnnual! newService",
  goals: "price! saved exchange date! preferred",
  contributions: "date! cost!",
  documents: "title! kind",
  recycling: "status date! cost! organization notes",
  issues: "title! notes!",
  settings: "currency tariff! years! lead! alerts theme dashboard",
  config: "categories! life! threshold! service eco centres",
};
const captions = {
  appliances: { title: "Appliance name", date: "Purchase date" },
  repairs: { date: "Repair date", title: "Problem description", notes: "Technician recommendations" },
  maintenance: {
    title: "Activity",
    date: "Scheduled date",
    cost: "Service cost",
    notes: "Instructions",
  },
  warranties: {
    title: "Warranty provider",
    date: "Expiry date",
    kind: "Warranty type",
    notes: "Coverage conditions",
  },
  decision: { price: "Replacement price", coverage: "Covered amount (partial)" },
  goals: { date: "Target purchase date", price: "Replacement price" },
  recycling: { date: "Disposal date", status: "Disposal method", cost: "Amount received" },
  contributions: { cost: "Contribution" },
  issues: { title: "Subject", notes: "Description" },
  config: { life: "Default lifespan (years)" },
};
const currency = () => data.settings.currency,
  money = (n, c = currency()) =>
    new Intl.NumberFormat(c === "INR" ? "en-IN" : "en-US", {
      style: "currency",
      currency: c,
      maximumFractionDigits: 2,
      minimumFractionDigits: 0,
    }).format(+n || 0),
  find = (type, id) => data[type].find((x) => x.id == id),
  ap = (id) => find("appliances", id),
  active = () => data.appliances.filter((a) => a.archived !== "true"),
  linked = (type, id) => data[type].filter((x) => x.applianceId == id),
  sum = (arr, key = "amount") =>
    arr.reduce((t, x) => t + Math.round(100 * Number(x[key] || 0)), 0) / 100,
  options = (arr) => arr.map((a) => [a.id, a.title + " · " + (a.brand || "#" + a.id)]);
function fields(t, v) {
  let special = {
    status: {
      appliances: status,
      repairs: ["Completed", "Quotation Received", "Pending", "In Progress", "Cancelled"],
      maintenance: ["Pending", "Completed", "Rescheduled", "Cancelled", "Overdue"],
      recycling: status.slice(4),
    }[t],
    kind: t === "warranties" ? ["Manufacturer", "Extended", "Service agreement"] : choices.kind,
  };
  return (
    schema[t]
      .split(" ")
      .map((item) => {
        let k = item.replace("!", ""),
          num =
            "price lifespan watts hours days tariff parts labour transport extra coverage duration interval cost newWatts quote future life oldAnnual newAnnual exchange install years oldService newService saved preferred lead threshold"
              .split(" ")
              .includes(k);
        let type =
          special[k] ||
          choices[k] ||
          (num
            ? "number"
            : ["date", "start"].includes(k)
              ? "date"
              : ["notes", "service", "eco", "centres", "categories"].includes(k)
                ? "textarea"
                : "text");
        let attrs = item.endsWith("!") ? "required " : "";
        if (num)
          attrs +=
            ' min="' +
            (["years", "life", "lifespan", "lead", "interval"].includes(k) ? 1 : 0) +
            '" step="' +
            (["lifespan", "lead", "years", "interval", "duration", "days"].includes(k)
              ? 1
              : k === "tariff"
                ? 0.0001
                : 0.01) +
            '" ' +
            (k === "hours" ? 'max="24"' : k === "days" ? 'max="31"' : "");
        if (
          k === "date" &&
          ["appliances", "repairs", "energy", "contributions", "recycling"].includes(t)
        )
          attrs += ' max="' + today() + '"';
        if (k === "category") attrs += ' list="cats"';
        return input(
          k,
          (captions[t]?.[k] || names[k]) + (attrs.includes("required") ? " *" : ""),
          v[k],
          type,
          attrs,
          type === "textarea" || k === "danger",
        );
      })
      .join("") +
    '<datalist id="cats">' +
    data.config.categories
      .split(",")
      .map((x) => '<option value="' + esc(x.trim()) + '">')
      .join("") +
    "</datalist>"
  );
}
const fileField = (k, label, req = false) =>
  input(
    k,
    label,
    "",
    "file",
    'accept="' +
      (k === "photo" ? "image/jpeg,image/png" : "application/pdf,image/jpeg,image/png") +
      '" ' +
      (req ? "required" : ""),
    true,
  );
async function upload(id, file, kind, title = file.name) {
  let fd = new FormData();
  for (let [k, v] of Object.entries({ applianceId: id, file, kind, title })) fd.append(k, v);
  await api("documents", "POST", fd);
}
function editor(t, id, aid, seed = {}) {
  let old = id ? find(t, id) : null,
    needs = !["appliances", "issues", "config", "settings"].includes(t),
    list = old || aid ? data.appliances : active();
  if (needs && !list.length)
    return popup(
      "Add your first appliance",
      "<p>Register an appliance to get started.</p><br>" +
        button("add appliances", "Add appliance", "plus", "btn"),
    );
  let a = ap(old?.applianceId || aid) || list[0],
    s = data.settings,
    c = old?.currency || seed.currency || currency();
  let defaults = {
    date: today(),
    start: a?.date || today(),
    days: 30,
    tariff: s.tariff,
    years: s.years,
    lifespan: data.config.life,
    cost: 0,
    condition: "Good",
  };
  if (t === "energy")
    Object.assign(defaults, {
      watts: a.watts,
      hours: a.hours,
      days: a.days || 30,
      tariff: a.currency === currency() ? a.tariff || s.tariff : s.tariff,
    });
  if (t === "decision")
    Object.assign(defaults, {
      oldAnnual: a.energyCurrency === c && +a.monthlyCost ? (12 * a.monthlyCost).toFixed(2) : "",
      life: Math.max(1, Math.floor(a.remaining)),
    });
  if (["goals", "warranties"].includes(t)) defaults.date = "";
  let v = { ...defaults, ...seed, ...old };
  let selector = needs ? input("applianceId", "Appliance", a.id, options(list), "required", true) : "";
  if (needs && (old || aid))
    selector =
      '<div class="full"><b>' +
      esc(a.title) +
      '</b><input type="hidden" name="applianceId" value="' +
      a.id +
      '"></div>';
  let extra = "";
  if (t === "appliances" && !id)
    extra =
      '<h3 class="full">Warranty (optional)</h3>' +
      input("provider", "Provider") +
      input("months", "Warranty months", "", "number", 'min="0" step="1"') +
      input("expiry", "Warranty expiry", "", "date") +
      fileField("photo", "Appliance photo") +
      fileField("receipt", "Purchase receipt");
  if (["repairs", "warranties", "documents"].includes(t) && !old)
    extra = fileField("file", "PDF, JPEG or PNG · 5 MB limit", t === "documents");
  let info =
    t === "decision"
      ? '<div id="context" class="hint">' + context(a) + "</div>"
      : t === "maintenance"
        ? '<p class="hint">' + esc(data.config.service) + "</p>"
        : "";
  if (needs || t === "appliances") info += '<p class="hint">Amounts in ' + c + " · * Required</p>";
  form(
    old ? "Edit " + pages[t][0] : pages[t][2],
    selector + fields(t, v) + extra,
    t === "decision" ? "Compare costs" : t === "energy" ? "Calculate and save" : "Save",
    async (f) => {
      if (t === "contributions") f.goalId = seed.goalId;
      if (f.months && !f.expiry) throw Error("Enter the warranty expiry date.");
      if (
        t === "decision" &&
        f.danger === "Yes" &&
        !confirm(
          "Potential hazard. Do not use the appliance. Arrange a professional inspection. Save the estimates for reference?",
        )
      )
        return;
      if (t === "maintenance" && f.repeat === "Custom" && !f.interval)
        throw Error("Enter a custom interval in days.");
      if (f.expiry && f.expiry < f.date) throw Error("Expiry must follow purchase.");
      let attachments = ["file", "receipt", "photo"].filter((k) => f[k]?.size);
      if (attachments.some((k) => f[k].size > 5242880)) throw Error("Each file must be 5 MB or less.");
      if (t === "documents" && !id) {
        await upload(f.applianceId, f.file, f.kind, f.title);
        return refresh("Document uploaded");
      }
      let payload = { ...f };
      for (let k of ["file", "receipt", "photo", "months", "provider", "expiry"]) delete payload[k];
      let saved = await api(
        t + (id ? "/" + id : t === "decision" ? "/analyze" : ""),
        id ? "PUT" : "POST",
        payload,
      );
      try {
        if (t === "appliances" && f.expiry)
          await api("warranties", "POST", {
            applianceId: saved.id,
            title: f.provider || f.brand || "Manufacturer",
            date: f.expiry,
            start: f.date,
            duration: f.months,
            kind: "Manufacturer",
          });
        for (let k of attachments)
          await upload(
            saved.applianceId || saved.id,
            f[k],
            k === "photo"
              ? "Photo"
              : k === "receipt"
                ? "Purchase invoice"
                : t === "repairs"
                  ? "Repair receipt"
                  : "Warranty certificate",
          );
      } catch (e) {
        return refresh("Record saved. Check warranty and documents. " + e.message);
      }
      await refresh("Saved");
      if (["decision", "energy"].includes(t)) details(t, saved.id);
    },
    true,
    info,
  );
  let el = $("dialog form").elements;
  if (needs && el.applianceId.tagName === "SELECT")
    el.applianceId.onchange = () => {
      let x = ap(el.applianceId.value);
      if (t === "decision") {
        $("#context").innerHTML = context(x);
        el.oldAnnual.value =
          x.energyCurrency === c && +x.monthlyCost ? (12 * x.monthlyCost).toFixed(2) : "";
        el.life.value = Math.max(1, Math.floor(x.remaining));
      }
      if (t === "energy") {
        el.watts.value = x.watts;
        el.hours.value = x.hours;
        el.days.value = x.days || 30;
        el.tariff.value = (x.currency === c && x.tariff) || s.tariff;
      }
      if (t === "warranties") el.start.value = x.date;
    };
  if (t === "decision")
    el.danger.onchange = () => {
      if (el.danger.value === "Yes")
        $("#context").innerHTML =
          '<strong class="danger">Do not use the appliance. Arrange a professional inspection.</strong>';
      else $("#context").textContent = context(ap(el.applianceId.value));
    };
  let duration = el.months || el.duration;
  if (duration) {
    let start = el.start || el.date;
    duration.oninput = start.onchange = () => {
      if (!duration.value || !start.value) return;
      let d = new Date(start.value),
        day = d.getUTCDate();
      d.setUTCDate(1);
      d.setUTCMonth(d.getUTCMonth() + Number(duration.value) + 1);
      d.setUTCDate(0);
      d.setUTCDate(Math.min(day, d.getUTCDate()));
      (el.expiry || el.date).value = d.toISOString().slice(0, 10);
    };
  }
}
function context(a) {
  return esc(
    a.age +
      " years old · " +
      a.condition +
      " · " +
      a.health +
      "/100 · Warranty: " +
      a.warranty +
      " · " +
      a.repairs +
      " completed repairs. Confirm coverage for this fault with the provider. Use annual electricity costs or calculate them in Energy Calculator.",
  );
}
async function refresh(msg) {
  data = await api("state");
  modal.close();
  await render();
  if (msg) toast(msg);
}
const meter = (n) =>
    '<div class="meter"><b style="width:' + Math.max(0, Math.min(100, +n)) + '%"></b></div>',
  badge = (t) =>
    '<span class="badge ' +
    (/Expired|Overdue|Poor|Critical|repair|soon/i.test(t) ? "warn" : "") +
    '">' +
    esc(t) +
    "</span>",
  panel = (h) => '<article class="panel">' + h + "</article>",
  row = (l, r) => '<div class="row">' + l + r + "</div>",
  stats = (pairs) =>
    '<div class="stats">' +
    pairs.map(([k, v]) => panel("<p>" + esc(k) + "</p><strong>" + esc(v) + "</strong>")).join("") +
    "</div>",
  detailsList = (pairs) =>
    '<div class="details">' +
    pairs
      .filter(([k, v]) => v !== "" && v != null)
      .map(([k, v]) => "<div><span>" + esc(k) + "</span>" + esc(v) + "</div>")
      .join("") +
    "</div>";
const add = (t, id = "") => button("add " + t + " " + id, pages[t][2], "plus", "btn"),
  openBtn = (t, id, title = "View details") => button("view " + t + " " + id, title, "", "link"),
  empty = (msg = "No matching records") => '<p class="empty">' + esc(msg) + "</p>",
  quick = (id) =>
    '<div class="actions">' +
    ["repairs", "decision", "maintenance", "warranties", "energy", "documents", "goals", "recycling"]
      .map((t) => button("add " + t + " " + id, pages[t][2], pages[t][1]))
      .join("") +
    "</div>";
const actions = (t, x) =>
  '<div class="flex">' +
  (!["decision", "recycling", "notifications", "issues"].includes(t)
    ? button("edit " + t + " " + x.id, "Edit", "pencil", "icon")
    : "") +
  button("delete " + t + " " + x.id, "Delete", "trash-2", "icon") +
  "</div>";
function details(t, id) {
  let x = find(t, id),
    a = t === "appliances" ? x : ap(x.applianceId),
    m = (n) => money(n, x.currency),
    html = "",
    end = "";
  let pairs = (schema[t] || "")
    .replaceAll("!", "")
    .split(" ")
    .map((k) => [captions[t]?.[k] || names[k], x[k]]);
  if (t === "decision") {
    pairs.push(
      ["Age at comparison", x.age + " years"],
      ["Condition", x.condition],
      ["Warranty", x.warranty],
      ["Original price", money(x.purchasePrice, x.purchaseCurrency)],
      ["Last repair", x.lastRepair],
      ["Health factors", x.factors],
    );
    html =
      "<h3>" +
      esc(x.title) +
      "</h3><p>" +
      esc(x.why) +
      "</p><br>" +
      stats([
        ["Repair · " + x.years + " yr", m(x.repair)],
        ["Replace · " + x.years + " yr", m(x.replace)],
        ["Potential savings", m(x.amount)],
      ]) +
      '<div class="scroll"><table><tr><th>Cost</th><th>Repair</th><th>Replace</th></tr>' +
      [
        ["Repair after coverage", x.net, 0],
        ["Purchase", 0, x.price],
        ["Future repairs", x.future, 0],
        ["Service", x.oldService, x.newService],
        ["Electricity", x.oldPower, x.newPower],
        ["Installation", 0, x.install],
        ["Exchange", 0, -x.exchange],
        ["Total", x.repair, x.replace],
      ]
        .map(([k, l, r]) => "<tr><td>" + k + "</td><td>" + m(l) + "</td><td>" + m(r) + "</td></tr>")
        .join("") +
      "</table></div>";
    end =
      '<div class="actions">' +
      (x.danger === "Yes"
        ? ""
        : x.currency !== currency()
          ? "<p>Switch to " + x.currency + " before using this quote.</p>"
          : button("plan " + id, "Create savings goal", "piggy-bank", "btn") +
            button("record " + id, "Record repair", "wrench")) +
      add("decision", a.id) +
      "</div>";
  }
  if (t === "energy")
    html =
      stats([
        ["Daily use", x.daily + " kWh"],
        ["Monthly use", x.units + " kWh"],
        ["Annual use", x.annualUnits + " kWh"],
        ["Daily estimate", m(x.dailyCost)],
        ["Monthly estimate", m(x.amount)],
        ["Annual estimate", m(x.annual)],
        ...(x.newCost
          ? [
              ["Replacement / month", m(x.newCost)],
              ["Monthly savings", m(x.saved)],
              ["Annual savings", m(x.yearSaved)],
            ]
          : []),
      ]) + "<p>Estimates assume the same usage each month. Actual bills can vary.</p>";
  if (t === "appliances") {
    html = "<p>" + context(x) + "</p>" + meter(x.health) + '<p class="hint">' + esc(x.factors) + "</p>";
    pairs.push(
      ["Remaining life", x.remaining + " years"],
      ["Last repair", x.lastRepair],
      ["Repairs in past year", x.recent],
      ["Currency", x.currency],
    );
    for (let c of choices.currency)
      if (+x["spent" + c])
        pairs.push(
          ["Completed repairs", money(x["spent" + c], c)],
          ["Average repair", money(x["average" + c], c)],
        );
    end =
      quick(id) +
      ["repairs", "maintenance", "warranties", "documents", "decision", "energy", "goals", "recycling"]
        .map((k) => {
          let arr = linked(k, id);
          return arr.length
            ? "<h3>" +
                pages[k][0] +
                "</h3>" +
                arr
                  .map((r) => row(esc(r.title || r.status || r.date), openBtn(k, r.id, r.date)))
                  .join("")
            : "";
        })
        .join("");
  }
  if (t === "repairs") pairs.push(["Total after coverage", m(x.amount)]);
  if (t === "goals")
    end =
      button("pay " + id, "Record contribution", "plus", "btn") +
      linked("contributions", a.id)
        .filter((c) => c.goalId == id)
        .map((c) =>
          row(
            c.date + " · " + m(c.amount),
            button("delete contributions " + c.id, "Remove", "trash-2", "icon"),
          ),
        )
        .join("");
  if (t === "documents") end = docLinks(x);
  if (t === "maintenance" && pending(x))
    end = button("complete " + id, "Mark completed", "check", "btn");
  popup(
    a.title + " · " + (x.currency || pages[t][0]),
    '<div class="stack">' + html + detailsList(pairs) + end + actions(t, x) + "</div>",
    true,
  );
}
const pending = (x) => !["Completed", "Cancelled"].includes(x.status),
  docLinks = (x) =>
    '<div class="actions"><a class="link" target="_blank" href="/api/documents/' +
    x.id +
    '/file">Open file</a><a class="link" href="/api/documents/' +
    x.id +
    '/file?download=true">Download</a></div>';
function applianceCard(a) {
  let photo = linked("documents", a.id).find((x) => x.kind === "Photo" && x.mime.startsWith("image/"));
  return panel(
    '<div class="stack">' +
      row(
        '<div class="flex">' +
          (photo
            ? '<img class="thumb" alt="" src="/api/documents/' + photo.id + '/file">'
            : '<span class="tile">' + ico("washing-machine") + "</span>") +
          "<div><h3>" +
          esc(a.title) +
          "</h3><p>" +
          esc([a.brand, a.category].filter(Boolean).join(" · ")) +
          "</p></div></div>",
        badge(a.status),
      ) +
      row(a.age + " years old", badge("Warranty · " + a.warranty)) +
      "<div>" +
      row("Health · " + a.grade, "<b>" + a.health + "/100</b>") +
      meter(a.health) +
      "</div><p>Repairs · " +
      (choices.currency
        .filter((c) => +a["spent" + c])
        .map((c) => money(a["spent" + c], c))
        .join(", ") || money(0, a.currency)) +
      "</p>" +
      row(openBtn("appliances", a.id), actions("appliances", a)) +
      "</div>",
  );
}
function card(t, x) {
  let a = ap(x.applianceId),
    m = (n) => money(n, x.currency);
  if (t === "appliances") return applianceCard(x);
  if (t === "health")
    return panel(
      "<h3>" +
        esc(x.title) +
        "</h3>" +
        badge(x.health + "/100 · " + x.grade) +
        meter(x.health) +
        "<p>" +
        esc(x.factors) +
        "</p><br>" +
        openBtn("appliances", x.id),
    );
  if (t === "notifications")
    return panel(
      row("<b>" + esc(x.title) + "</b>", badge(x.status)) +
        row(
          x.date,
          '<div class="flex">' +
            button("read " + x.id, "Open", "arrow-right", "link") +
            actions(t, x) +
            "</div>",
        ),
    );
  let msg = {
    repairs: x.fault + " · " + m(x.amount),
    warranties: x.kind + " · " + (x.daysLeft >= 0 ? x.daysLeft + " days left" : "Expired"),
    energy: x.units + " kWh · " + m(x.amount) + "/month",
    maintenance: x.repeat + " · " + m(x.amount),
    decision: x.years + " years · " + m(x.amount) + " potential savings",
    goals: m(x.balance) + " remaining · " + m(x.monthly) + "/month · " + x.percent + "% saved",
    recycling: m(x.amount) + " received",
    documents: x.kind,
  }[t];
  let extra =
    t === "goals"
      ? meter(x.percent) +
        "<p>At your preferred rate · " +
        esc(x.finish) +
        "</p>" +
        button("pay " + x.id, "Record contribution", "plus", "link")
      : t === "documents"
        ? docLinks(x)
        : t === "maintenance" && pending(x)
          ? button("complete " + x.id, "Mark completed", "check", "link")
          : "";
  return panel(
    '<div class="stack">' +
      row("<h3>" + esc(a.title) + "</h3>", x.status ? badge(x.status) : "") +
      "<p>" +
      esc(x.date + " · " + (x.title ? x.title + " · " : "") + msg) +
      "</p>" +
      extra +
      row(openBtn(t, x.id), actions(t, x)) +
      "</div>",
  );
}
function picker(k, text, arr) {
  return (
    '<select aria-label="' +
    text +
    '" data-filter="' +
    k +
    '"><option value="">' +
    text +
    "</option>" +
    arr
      .map((item) => {
        let [v, label] = Array.isArray(item) ? item : [item, item];
        return (
          '<option value="' +
          esc(v) +
          '" ' +
          (filter[k] == v ? "selected" : "") +
          ">" +
          esc(label) +
          "</option>"
        );
      })
      .join("") +
    "</select>"
  );
}
const unique = (k) => [...new Set(data.appliances.map((a) => a[k]).filter(Boolean))];
function tools(t) {
  let html =
    '<input aria-label="Search records" id="query" placeholder="Search records…" value="' +
    esc(filter.q) +
    '">';
  if (t === "appliances")
    html +=
      picker("archived", "Current appliances", [["true", "Archived"]]) +
      picker("status", "All statuses", status) +
      picker("category", "All categories", unique("category")) +
      picker("brand", "All brands", unique("brand")) +
      picker("warranty", "All warranties", unique("warranty")) +
      picker("grade", "All health scores", unique("grade")) +
      picker("sort", "Recently added", ["Name", "Oldest", "Newest", "Health"]);
  else html += picker("applianceId", "All appliances", options(data.appliances));
  if (t === "appliances")
    html += picker("ageGroup", "All ages", ["Under 1 year", "1–5 years", "Over 5 years"]);
  if (t === "documents") html += picker("kind", "All document types", choices.kind);
  return '<div class="tools">' + html + "</div>";
}
function calendar(arr) {
  let d = new Date(month.getFullYear(), month.getMonth(), 1),
    out =
      '<div class="calendar">' +
      "Sun Mon Tue Wed Thu Fri Sat"
        .split(" ")
        .map((n) => "<b>" + n + "</b>")
        .join("") +
      "<span></span>".repeat(d.getDay());
  for (; d.getMonth() === month.getMonth(); d.setDate(d.getDate() + 1)) {
    let date = [
      d.getFullYear(),
      String(d.getMonth() + 1).padStart(2, "0"),
      String(d.getDate()).padStart(2, "0"),
    ].join("-");
    out +=
      "<div>" +
      d.getDate() +
      arr
        .filter((m) => m.date === date)
        .map((m) => button("view maintenance " + m.id, m.title))
        .join("") +
      "</div>";
  }
  return panel(
    row(
      button("prev", "Previous month", "chevron-left", "icon"),
      "<b>" + month.toLocaleString("en", { month: "long", year: "numeric" }) + "</b>",
      button("next", "Next month", "chevron-right", "icon"),
    ) +
      out +
      "</div>",
  );
}
function collection(t) {
  let arr = [...data[t === "health" ? "appliances" : t]];
  if (t === "appliances") arr = arr.filter((x) => x.archived === (filter.archived || "false"));
  arr = arr.filter((x) =>
    Object.entries(filter).every(
      ([k, v]) =>
        !v ||
        k === "sort" ||
        (k === "ageGroup"
          ? (+x.age < 1 ? "Under 1 year" : +x.age <= 5 ? "1–5 years" : "Over 5 years") === v
          : k === "q"
            ? [...Object.values(x), ap(x.applianceId)?.title]
                .join(" ")
                .toLowerCase()
                .includes(v.toLowerCase())
            : x[k] == v),
    ),
  );
  if (filter.sort)
    arr.sort((a, b) =>
      filter.sort === "Name"
        ? a.title.localeCompare(b.title)
        : filter.sort === "Health"
          ? b.health - a.health
          : (filter.sort === "Oldest" ? 1 : -1) * a.date.localeCompare(b.date),
    );
  else if (t !== "appliances")
    arr.sort(
      (a, b) => (["maintenance", "warranties"].includes(t) ? 1 : -1) * a.date.localeCompare(b.date),
    );
  let info = {
    health: "Indicative scores based on your records. These are not technical diagnoses.",
    goals: "Track savings here. No money is transferred.",
    energy: "Estimated usage and expenses. Your actual bill may vary.",
    decision: "Compare a repair quote with the cost of replacement over the same period.",
    recycling: data.config.eco + " " + data.config.centres,
  }[t];
  let head = info ? "<p>" + esc(info) + "</p>" : "";
  if (t === "maintenance") head += calendar(arr);
  if (t === "repairs")
    head += stats([
      ["Completed repairs", arr.filter((r) => r.status === "Completed").length],
      [
        "Actual spending",
        money(sum(arr.filter((r) => r.status === "Completed" && r.currency === currency()))),
      ],
      ["Open estimates", money(sum(arr.filter((r) => pending(r) && r.currency === currency())))],
    ]);
  return (
    head +
    (arr.length
      ? '<div class="' +
        (["repairs", "notifications", "maintenance"].includes(t) ? "stack" : "grid") +
        '">' +
        arr.map((x) => card(t, x)).join("") +
        "</div>"
      : empty(
          "No " +
            (filter.q ? "matching records" : t === "decision" ? "comparisons yet" : "records to show"),
        ))
  );
}
let plots = [],
  reportRows = [];
function plot(title, arr, key, val, type = "bar") {
  let obj = new Map();
  for (let x of arr) {
    let k = key(x);
    obj.set(k, (obj.get(k) || 0) + Number(val(x)));
  }
  let id = "plot" + plots.length;
  if (!obj.size) return panel("<h3>" + title + "</h3><p>No records for this chart yet.</p>");
  plots.push(() => {
    let keys = [...obj.keys()].sort();
    charts.push(
      new Chart($("#" + id), {
        type,
        data: {
          labels: keys,
          datasets: [
            {
              label: title,
              data: keys.map((k) => +obj.get(k).toFixed(2)),
              backgroundColor:
                type === "doughnut"
                  ? ["#00a877", "#508adc", "#efac44", "#9f73db", "#dc625a"]
                  : "#0eb481",
              borderColor: type === "line" ? "#0eb481" : "transparent",
              borderRadius: 5,
            },
          ],
        },
        options: {
          maintainAspectRatio: false,
          plugins: { legend: { display: type === "doughnut" } },
          scales: type === "doughnut" ? {} : { y: { beginAtZero: true } },
        },
      }),
    );
  });
  return panel("<h3>" + title + '</h3><div class="plot"><canvas id="' + id + '"></canvas></div>');
}
function expenses() {
  return data.report.expenses;
}
function table(rows) {
  return (
    '<div class="scroll"><table>' +
    rows
      .map(
        (r, i) =>
          "<tr>" +
          r.map((v) => (i ? "<td>" + esc(v) + "</td>" : "<th>" + esc(v) + "</th>")).join("") +
          "</tr>",
      )
      .join("") +
    "</table></div>"
  );
}
const energyTotal = (arr, c) =>
  sum(
    arr.filter((x) => x.energyCurrency === c && x.archived !== "true"),
    "monthlyCost",
  );
function reports() {
  let c = filter.currency || currency(),
    items = data.appliances.filter(
      (a) =>
        (!filter.category || a.category === filter.category) &&
        (!filter.location || a.location === filter.location) &&
        (!filter.applianceId || a.id == filter.applianceId),
    );
  let arr = expenses().filter(
    (x) =>
      items.includes(ap(x.applianceId)) &&
      x.currency === c &&
      (!filter.type || x.type === filter.type) &&
      (!filter.from || x.date >= filter.from) &&
      (!filter.to || x.date <= filter.to),
  );
  reportRows = [
    [
      "Date",
      "Appliance",
      "Category",
      "Location",
      "Type",
      "Description",
      "Currency",
      "Amount",
      "Health",
      "Warranty",
    ],
    ...arr.map((x) => {
      let a = ap(x.applianceId);
      return [
        x.date,
        a.title,
        a.category,
        a.location,
        x.type,
        x.title,
        c,
        x.amount,
        a.health,
        a.warranty,
      ];
    }),
  ];
  let group = (x) =>
    filter.period === "Quarterly"
      ? x.date.slice(0, 4) + " Q" + Math.ceil(+x.date.slice(5, 7) / 3)
      : x.date.slice(0, filter.period === "Yearly" ? 4 : filter.period === "Daily" ? 10 : 7);
  return (
    '<div class="tools">' +
    picker("applianceId", "All appliances", options(data.appliances)) +
    picker("category", "All categories", unique("category")) +
    picker("location", "All locations", unique("location")) +
    picker("type", "All expenses", ["Purchase", "Repair", "Maintenance"]) +
    picker(
      "currency",
      currency(),
      choices.currency.filter((k) => k !== currency()),
    ) +
    picker("period", "Monthly", ["Daily", "Quarterly", "Yearly"]) +
    ["from", "to"]
      .map(
        (k) =>
          "<label>" +
          k.toUpperCase() +
          '<input type="date" data-filter="' +
          k +
          '" value="' +
          esc(filter[k]) +
          '"></label>',
      )
      .join("") +
    "</div>" +
    stats([
      ["Recorded expenses", money(sum(arr), c)],
      ["Monthly electricity estimate (current)", money(energyTotal(items, c), c)],
    ]) +
    '<div class="grid">' +
    plot("Spending by period", arr, group, (x) => x.amount, "line") +
    plot(
      "Expense breakdown",
      arr,
      (x) => x.type,
      (x) => x.amount,
      "doughnut",
    ) +
    plot(
      "Spending by appliance",
      arr,
      (x) => ap(x.applianceId).title + " #" + x.applianceId,
      (x) => x.amount,
    ) +
    plot(
      "Completed repairs",
      arr.filter((x) => x.type === "Repair"),
      (x) => ap(x.applianceId).title,
      () => 1,
    ) +
    "</div>" +
    panel(
      row(
        "<h3>Recorded expenses</h3>",
        '<div class="actions">' +
          button("csv", "CSV", "download") +
          button("print", "Print / PDF", "printer") +
          "</div>",
      ) + table(reportRows),
    )
  );
}
function dashboard() {
  let aa = active(),
    c = currency(),
    local = (x) => x.currency === c,
    rr = data.repairs.filter((x) => x.status === "Completed" && local(x)),
    mm = data.maintenance.filter(pending).sort((a, b) => a.date.localeCompare(b.date)),
    ww = data.warranties;
  let totals = data.report.totals[c];
  let group = (title, arr, t) =>
    panel(
      "<h3>" +
        title +
        "</h3>" +
        (arr.length
          ? arr
              .slice(0, 4)
              .map(
                (x) =>
                  '<div class="line">' +
                  row(
                    openBtn(t, x.id, x.title || x.status),
                    esc([ap(x.applianceId)?.title, x.date].filter(Boolean).join(" · ")),
                  ) +
                  "</div>",
              )
              .join("")
          : "<p>No records yet.</p>"),
    );
  return (
    stats([
      ["Current appliances", aa.length],
      ["Working", aa.filter((x) => x.status === "Working").length],
      ["Need repair", aa.filter((x) => ["Under Repair", "Not Working"].includes(x.status)).length],
      ["Completed repairs", money(totals.repairs)],
      ["Active warranties", ww.filter((x) => ["Active", "Expiring soon"].includes(x.status)).length],
      ["Expired warranties", ww.filter((x) => x.status === "Expired").length],
      ["Service tasks", mm.length],
      ["Repeated failures", aa.filter((a) => +a.recent >= 2).length],
      ["Electricity / month (est.)", money(totals.monthlyPower)],
      ["Potential savings¹", money(totals.savings)],
    ]) +
    '<p class="hint">¹ Latest comparison for each current appliance, when recorded in ' +
    c +
    '. Comparison periods can differ.</p><div class="actions">' +
    ["repairs", "decision", "energy"].map((t) => button("add " + t, pages[t][2], pages[t][1])).join("") +
    '<a class="btn secondary" href="#analytics">View reports</a></div><div class="grid">' +
    group("Recent appliances", data.appliances, "appliances") +
    group("Maintenance reminders", mm, "maintenance") +
    group("Recent repairs", data.repairs, "repairs") +
    panel(
      "<h3>Notifications</h3>" +
        data.notifications
          .slice(0, 3)
          .map((n) => '<p class="line">' + esc(n.title) + "</p>")
          .join("") +
        '<a class="link" href="#notifications">View notifications</a>',
    ) +
    (data.settings.dashboard === "Compact"
      ? ""
      : plot(
          "Monthly repairs",
          rr,
          (x) => x.date.slice(0, 7),
          (x) => x.amount,
          "line",
        ) +
        plot(
          "Yearly maintenance",
          data.maintenance.filter((x) => local(x) && x.status === "Completed"),
          (x) => x.completed?.slice(0, 4),
          (x) => x.amount,
        ) +
        plot(
          "Appliance spending",
          expenses().filter(local),
          (x) => ap(x.applianceId).title,
          (x) => x.amount,
        ) +
        plot(
          "Health distribution",
          aa,
          (x) => x.grade,
          () => 1,
          "doughnut",
        ) +
        plot(
          "Warranty coverage",
          ww,
          (x) => x.status,
          () => 1,
          "doughnut",
        )) +
    "</div>"
  );
}
function profile() {
  return (
    panel(
      detailsList([
        ["Full name", data.profile.fullName],
        ["Email", data.profile.email],
        ["Mobile", data.profile.mobile],
      ]) +
        '<br><div class="actions">' +
        button("profile", "Update profile or password", "user") +
        button("avatar", "Profile photo", "camera") +
        button("export", "Export my data", "download") +
        button("logout", "Logout", "log-out") +
        button("erase", "Delete account", "", "danger") +
        "</div>",
    ) +
    panel(
      row("<h3>Technical support</h3>", add("issues")) +
        data.issues.map((x) => row(esc(x.title), badge(x.status))).join(""),
    )
  );
}
function administration() {
  return (
    stats([
      ["Users", admin.accounts.length],
      ["Appliances", admin.categories.reduce((n, x) => n + x[1], 0)],
      ["Comparisons", admin.analyses],
    ]) +
    panel(
      table([["Category", "Registrations"], ...admin.categories]) +
        button("config", "Manage defaults", "settings"),
    ) +
    panel(
      "<h3>Accounts</h3>" +
        admin.accounts
          .map((u) =>
            row(
              esc(u.email),
              u.role === "ADMIN"
                ? badge("Admin")
                : button("accounts " + u.id, u.enabled ? "Deactivate" : "Reactivate"),
            ),
          )
          .join(""),
    ) +
    panel(
      "<h3>Issues</h3>" +
        admin.issues
          .map((x) =>
            row(
              esc(x.title + " · " + x.notes),
              x.status === "Open" ? button("issues " + x.id, "Resolve") : badge("Resolved"),
            ),
          )
          .join(""),
    )
  );
}
function content() {
  let t = route;
  if (t === "admin") return administration();
  if (t === "profile") return profile();
  if (t === "settings")
    return panel(
      detailsList(Object.entries(data.settings).map(([k, v]) => [names[k], v])) +
        "<br>" +
        button("settings", "Change preferences", "settings", "btn") +
        "<p>Changing currency affects new entries. Previous amounts keep their original currency.</p>",
    );
  if (t === "notifications") return button("read 0", "Mark all as read", "check-check") + collection(t);
  if (!data.appliances.length)
    return panel(
      '<div class="empty"><span class="tile">' +
        ico("house-plus") +
        "</span><h2>Welcome, " +
        esc(data.profile.fullName.split(" ")[0]) +
        "!</h2><p>Add your first appliance to track its warranty, costs and health.</p>" +
        add("appliances") +
        "</div>",
    );
  if (t === "dashboard") return dashboard();
  if (t === "analytics") return reports();
  return tools(t) + '<div id="list" class="stack">' + collection(t) + "</div>";
}
async function render() {
  if (route === "admin") {
    if (data.profile.role !== "ADMIN") {
      location.hash = "dashboard";
      return;
    }
    admin = await api("admin/stats");
  }
  document.body.classList.toggle("dark", data.settings.theme === "Dark");
  charts.forEach((x) => x.destroy());
  charts = [];
  plots = [];
  let count = data.notifications.filter((x) => x.status === "Unread").length;
  work.innerHTML =
    "<aside>" +
    brand +
    Object.entries(pages)
      .filter(
        ([k]) =>
          !["contributions", "issues"].includes(k) && (k !== "admin" || data.profile.role === "ADMIN"),
      )
      .map(
        ([k, [title, ic]]) =>
          '<a href="#' +
          k +
          '" class="' +
          (k === route ? "active" : "") +
          '">' +
          ico(ic) +
          title +
          "</a>",
      )
      .join("") +
    '</aside><div class="appmain"><div class="top flex">' +
    button("sidebar", "Toggle sidebar", "panel-left", "icon") +
    '<input id="global" type="search" placeholder="Search appliances…" aria-label="Search appliances"><div class="spacer"></div>' +
    button("theme", "Change theme", data.settings.theme === "Dark" ? "sun" : "moon", "icon") +
    '<a href="#notifications" aria-label="Notifications" class="icon">' +
    ico("bell") +
    (count ? "<sup>" + count + "</sup>" : "") +
    '</a><button class="avatar" aria-label="Profile menu" data-do="user">' +
    (data.profile.photo
      ? '<img src="/api/photo" alt="Profile">'
      : esc(data.profile.fullName[0].toUpperCase())) +
    '</button></div><div class="content stack">' +
    row(
      "<h2>" + pages[route][0] + "</h2>",
      pages[route][2] && data.appliances.length ? add(route) : "",
    ) +
    content() +
    "</div></div>";
  icons();
  plots.forEach((f) => f());
  $("#global").onkeydown = (e) => {
    if (e.key === "Enter") {
      let q = e.target.value;
      route = "appliances";
      filter = { q };
      history.pushState(null, "", "#appliances");
      render().catch(fail);
    }
  };
  if ($("#query"))
    $("#query").oninput = (e) => {
      filter.q = e.target.value;
      $("#list").innerHTML = collection(route);
      icons();
    };
  $$("[data-filter]").forEach(
    (x) =>
      (x.onchange = () => {
        filter[x.dataset.filter] = x.value;
        render().catch(fail);
      }),
  );
}
async function navigate() {
  let page = location.hash.slice(1).split("/")[0] || "home";
  if (!Object.hasOwn(pages, page) || ["contributions", "issues"].includes(page)) {
    landing.hidden = false;
    work.hidden = true;
    document.body.classList.remove("dark");
    $("nav").classList.remove("show");
    $$("nav a").forEach((x) => x.classList.toggle("active", x.hash === "#" + page));
    icons();
    if (["login", "register", "forgot", "reset"].includes(page)) return authPage(page);
    modal.close();
    if (document.getElementById(page)) document.getElementById(page).scrollIntoView();
    return;
  }
  if (!data || work.hidden) data = await api("state");
  modal.close();
  landing.hidden = true;
  work.hidden = false;
  work.classList.remove("collapsed");
  route = page;
  filter = {};
  await render();
  window.scrollTo(0, 0);
}
function download(name, body, type) {
  let a = document.createElement("a");
  a.href = URL.createObjectURL(new Blob([body], { type }));
  a.download = name;
  a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 5000);
}
async function logout() {
  await api("logout", "POST");
  data = null;
  csrf = null;
  modal.close();
  work.innerHTML = "";
  location.hash = "home";
}
async function action(el) {
  let [op, t, id] = el.dataset.do.split(" ");
  switch (op) {
    case "menu":
      $("nav").classList.toggle("show");
      break;
    case "sidebar":
      work.classList.toggle("collapsed");
      break;
    case "close":
      modal.close();
      break;
    case "eye": {
      let pw = el.previousElementSibling;
      pw.type = pw.type === "password" ? "text" : "password";
      break;
    }
    case "add":
      editor(t, null, id);
      break;
    case "edit":
      editor(t, id);
      break;
    case "view":
      details(t, id);
      break;
    case "delete":
      if (
        confirm(
          t === "appliances"
            ? "Permanently delete this appliance, documents and all linked history?"
            : "Permanently delete this record" + (t === "goals" ? " and its contributions" : "") + "?",
        )
      ) {
        await api(t + "/" + id, "DELETE");
        await refresh("Deleted");
      }
      break;
    case "pay": {
      let g = find("goals", t);
      editor("contributions", null, g.applianceId, { goalId: t, currency: g.currency });
      break;
    }
    case "plan":
    case "record": {
      let d = find("decision", t);
      if (op === "plan") editor("goals", null, d.applianceId, { price: d.price, exchange: d.exchange });
      else
        editor("repairs", null, d.applianceId, {
          labour: d.quote,
          coverage: (d.quote - d.net).toFixed(2),
        });
      break;
    }
    case "complete": {
      let m = find("maintenance", t);
      await api("maintenance/" + t, "PUT", { ...m, status: "Completed" });
      await refresh("Maintenance completed");
      break;
    }
    case "read": {
      let n = find("notifications", t);
      await api("notifications/" + t, "PATCH");
      await refresh();
      if (n) location.hash = n.page;
      break;
    }
    case "prev":
    case "next":
      month = new Date(month.getFullYear(), month.getMonth() + (op === "next" ? 1 : -1), 1);
      await render();
      break;
    case "theme":
      await api("settings", "PUT", {
        ...data.settings,
        theme: data.settings.theme === "Light" ? "Dark" : "Light",
      });
      await refresh();
      break;
    case "user":
      popup(
        data.profile.fullName,
        '<div class="stack"><p>' +
          esc(data.profile.email) +
          '</p><a class="link" href="#profile">My profile</a><a class="link" href="#settings">Settings</a>' +
          button("logout", "Logout", "log-out") +
          "</div>",
      );
      break;
    case "logout":
      await logout();
      break;
    case "settings":
    case "config":
      form(
        op === "settings" ? "Preferences" : "Application defaults",
        fields(op, data[op]),
        "Save changes",
        async (f) => {
          await api(op === "settings" ? op : "admin/config", "PUT", f);
          await refresh("Preferences saved");
        },
        true,
      );
      break;
    case "profile":
      form(
        "Update profile",
        userFields(data.profile) +
          password("current", "Current password") +
          '<p class="hint full">Leave both fields below blank to keep your password. Sign in again after saving.</p>' +
          newPass(false),
        "Save and sign out",
        async (f) => {
          await api("profile", "PUT", f);
          data = null;
          csrf = null;
          location.hash = "login";
        },
      );
      break;
    case "avatar":
      form(
        "Profile photo",
        fileField("photo", "JPEG or PNG up to 5 MB", true),
        "Upload",
        async (f, fd) => {
          await api("photo", "POST", fd);
          await refresh("Photo saved");
        },
      );
      break;
    case "erase":
      form(
        "Delete account",
        password("current", "Current password"),
        "Permanently delete all data",
        async (f) => {
          if (confirm("This erases all records and documents. Continue?")) {
            await api("profile", "DELETE", f);
            data = null;
            csrf = null;
            modal.close();
            location.hash = "home";
          }
        },
      );
      break;
    case "accounts":
    case "issues":
      if (op === "issues" || confirm("Change account access?")) {
        await api("admin/" + op + "/" + t, "PATCH");
        await render();
      }
      break;
    case "export":
      download("RepairOrReplace.json", JSON.stringify(data, null, 2), "application/json");
      break;
    case "csv":
      download(
        "expenses.csv",
        "\uFEFF" +
          reportRows
            .map((r) =>
              r
                .map(
                  (v) =>
                    '"' +
                    String(v ?? "")
                      .replace(/^[=+@\-\t\r]/, "'$&")
                      .replaceAll('"', '""') +
                    '"',
                )
                .join(","),
            )
            .join("\r\n"),
        "text/csv",
      );
      break;
    case "print":
      window.print();
      break;
  }
}
document.addEventListener("click", (e) => {
  let el = e.target.closest("[data-do]");
  if (el) action(el).catch(fail);
  if (e.target.closest("a")) {
    if (!e.target.closest("a").hash?.match(/^#(login|register|forgot|reset)/)) modal.close();
    $("nav").classList.remove("show");
  }
  if (innerWidth <= 940 && !e.target.closest('aside,[data-do="sidebar"]'))
    work.classList.remove("collapsed");
});
window.addEventListener("hashchange", () => navigate().catch(fail));
navigate().catch(fail);

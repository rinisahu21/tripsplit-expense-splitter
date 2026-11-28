package com.tripsplit;

import java.util.*;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
@SuppressWarnings("unchecked")
public class Api {
  final JdbcTemplate db;
  Api(JdbcTemplate db) { this.db = db; }

  // ---- helpers ----
  static final String[][] KEYS = {
    {"Food","swiggy","zomato","restaurant","cafe","dhaba","food","kitchen","bakery"},
    {"Travel","uber","olacabs","irctc","rapido","petrol","fuel","redbus","cab","flight","metro","toll"},
    {"Stay","oyo","hotel","resort","airbnb","hostel","stay","booking"},
    {"Shopping","mall","store","mart","amazon","flipkart","shop"}};
  static String cat(String t) {
    String s = t.toLowerCase();
    for (String[] k : KEYS) for (int i = 1; i < k.length; i++) if (s.contains(k[i])) return k[0];
    return "Other";
  }
  static double num(Object o) { return o == null || o.toString().isBlank() ? 0 : Double.parseDouble(o.toString()); }
  static long l(Object o) { return (long) num(o); }
  static double r2(double v) { return Math.round(v * 100) / 100.0; }
  double spent(long id) { return db.queryForObject("select coalesce(sum(amount),0) from expenses where trip=?", Double.class, id); }
  void notify(long trip, String msg, long except) {
    for (var m : db.queryForList("select usr from members where trip=?", trip)) {
      long u = ((Number) m.get("usr")).longValue();
      if (u != except) db.update("insert into notifications(usr,trip,msg) values(?,?,?)", u, trip, msg);
    }
  }

  // ---- users, trips, invite ----
  @PostMapping("/login")
  Map<String,Object> login(@RequestBody Map<String,String> b) {
    String n = b.get("name").trim();
    var u = db.queryForList("select * from users where lower(name)=lower(?)", n);
    if (u.isEmpty()) { db.update("insert into users(name) values(?)", n); u = db.queryForList("select * from users where lower(name)=lower(?)", n); }
    return u.get(0);
  }

  @GetMapping("/trips")
  List<Map<String,Object>> trips(@RequestParam long user) {
    return db.queryForList("select t.* from trips t join members m on m.trip=t.id where m.usr=? order by t.id desc", user);
  }

  @PostMapping("/trips")
  Map<String,Object> newTrip(@RequestBody Map<String,Object> b) {
    String code = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    db.update("insert into trips(name,days,budget,code) values(?,?,?,?)", b.get("name").toString(), Math.max(1, (int) num(b.get("days"))), num(b.get("budget")), code);
    long id = db.queryForObject("select id from trips where code=?", Long.class, code);
    db.update("insert into members values(?,?)", id, l(b.get("user")));
    return Map.of("id", id, "code", code);
  }

  @PostMapping("/join")
  Map<String,Object> join(@RequestBody Map<String,Object> b) {
    var t = db.queryForList("select id from trips where code=?", b.get("code").toString().trim().toUpperCase());
    if (t.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Invalid code");
    long id = ((Number) t.get(0).get("id")).longValue(), u = l(b.get("user"));
    if (db.queryForObject("select count(*) from members where trip=? and usr=?", Integer.class, id, u) == 0) {
      db.update("insert into members values(?,?)", id, u);
      notify(id, db.queryForObject("select name from users where id=?", String.class, u) + " joined the trip", u);
    }
    return Map.of("id", id);
  }

  // ---- trip details: balances, simplified settlements, prediction ----
  double perPersonDay(long except) {
    double s = 0; int n = 0;
    for (var t : db.queryForList("select id,days from trips where id<>? and days>0", except)) {
      long tid = ((Number) t.get("id")).longValue();
      double sp = spent(tid);
      int m = Math.max(1, db.queryForObject("select count(*) from members where trip=?", Integer.class, tid));
      if (sp > 0) { s += sp / m / ((Number) t.get("days")).doubleValue(); n++; }
    }
    return n == 0 ? 0 : s / n;
  }

  @GetMapping("/trips/{id}")
  Map<String,Object> trip(@PathVariable long id) {
    Map<String,Object> t = new LinkedHashMap<>(db.queryForMap("select * from trips where id=?", id));
    var ms = db.queryForList("select u.id,u.name from users u join members m on m.usr=u.id where m.trip=? order by u.id", id);
    var ex = db.queryForList("select e.*,u.name payer from expenses e join users u on u.id=e.paid_by where e.trip=? order by e.id desc", id);
    var st = db.queryForList("select * from settlements where trip=? order by id desc", id);
    Map<Long,Double> bal = new LinkedHashMap<>();
    ms.forEach(m -> bal.put(((Number) m.get("id")).longValue(), 0.0));
    Map<String,Double> cats = new LinkedHashMap<>();
    double spent = 0;
    for (var e : ex) {
      double a = ((Number) e.get("amount")).doubleValue(); spent += a;
      cats.merge((String) e.get("category"), r2(a), Double::sum);
      String[] s = ((String) e.get("split")).split(",");
      bal.merge(((Number) e.get("paid_by")).longValue(), a, Double::sum);
      for (String x : s) bal.merge(Long.parseLong(x.trim()), -a / s.length, Double::sum);
    }
    for (var s : st) {
      double a = ((Number) s.get("amount")).doubleValue();
      bal.merge(((Number) s.get("frm")).longValue(), a, Double::sum);
      bal.merge(((Number) s.get("tto")).longValue(), -a, Double::sum);
    }
    bal.replaceAll((k, v) -> r2(v));
    // min-cash-flow: largest debtor pays largest creditor
    List<double[]> cr = new ArrayList<>(), de = new ArrayList<>();
    bal.forEach((k, v) -> { if (v > 0.01) cr.add(new double[]{k, v}); else if (v < -0.01) de.add(new double[]{k, -v}); });
    cr.sort((x, y) -> Double.compare(y[1], x[1])); de.sort((x, y) -> Double.compare(y[1], x[1]));
    List<Map<String,Object>> plan = new ArrayList<>();
    int i = 0, j = 0;
    while (i < cr.size() && j < de.size()) {
      double m = Math.min(cr.get(i)[1], de.get(j)[1]);
      plan.add(Map.of("from", (long) de.get(j)[0], "to", (long) cr.get(i)[0], "amount", r2(m)));
      cr.get(i)[1] -= m; de.get(j)[1] -= m;
      if (cr.get(i)[1] < 0.01) i++;
      if (de.get(j)[1] < 0.01) j++;
    }
    double h = perPersonDay(id), days = Math.max(1, ((Number) t.get("days")).doubleValue());
    double rate = h > 0 ? h : 1500;
    t.put("members", ms); t.put("expenses", ex); t.put("settlements", st);
    t.put("bal", bal); t.put("plan", plan); t.put("spent", r2(spent)); t.put("cats", cats);
    t.put("predicted", r2(rate * ms.size() * days));
    t.put("basis", h > 0 ? "Based on the average spending of your past trips (₹" + Math.round(h) + " per person per day)" : "No past trips yet, so using ₹1,500 per person per day");
    return t;
  }

  // ---- expenses (idempotent via cuid so offline sync never duplicates) ----
  @PostMapping("/trips/{id}/expenses")
  Map<String,Object> add(@PathVariable long id, @RequestBody Map<String,Object> b) {
    String cuid = String.valueOf(b.get("uuid"));
    if (!db.queryForList("select 1 from expenses where cuid=?", cuid).isEmpty()) return Map.of("dup", true);
    String title = b.get("title").toString();
    String c = b.get("category") == null || b.get("category").toString().isBlank() ? cat(title) : b.get("category").toString();
    String split = ((List<?>) b.get("split")).stream().map(Object::toString).collect(Collectors.joining(","));
    long payer = l(b.get("paidBy"));
    double a = num(b.get("amount")), before = spent(id), after = before + a;
    db.update("insert into expenses(trip,paid_by,title,amount,category,split,dt,cuid) values(?,?,?,?,?,?,?,?)", id, payer, title, a, c, split, String.valueOf(b.getOrDefault("date", "")), cuid);
    notify(id, db.queryForObject("select name from users where id=?", String.class, payer) + " added ₹" + a + " for " + title, payer);
    double bud = db.queryForObject("select budget from trips where id=?", Double.class, id);
    for (int th : new int[]{50, 80, 100}) if (bud > 0 && before < bud * th / 100 && after >= bud * th / 100) notify(id, "⚠️ " + th + "% of the trip budget is used", -1);
    return Map.of("ok", true);
  }

  @PostMapping("/trips/{id}/settle")
  Map<String,Object> settle(@PathVariable long id, @RequestBody Map<String,Object> b) {
    db.update("insert into settlements(trip,frm,tto,amount) values(?,?,?,?)", id, l(b.get("from")), l(b.get("to")), num(b.get("amount")));
    db.update("insert into notifications(usr,trip,msg) values(?,?,?)", l(b.get("to")), id, "You received ₹" + num(b.get("amount")) + " in settlement");
    return Map.of("ok", true);
  }

  // ---- reminders (tone based messages) ----
  @PostMapping("/trips/{id}/remind")
  Map<String,Object> remind(@PathVariable long id, @RequestBody Map<String,String> b) {
    var t = trip(id);
    Map<Long,String> nm = new HashMap<>();
    for (var m : (List<Map<String,Object>>) t.get("members")) nm.put(((Number) m.get("id")).longValue(), (String) m.get("name"));
    String tone = b.getOrDefault("tone", "polite");
    List<String> out = new ArrayList<>();
    for (var p : (List<Map<String,Object>>) t.get("plan")) {
      String from = nm.get((Long) p.get("from")), to = nm.get((Long) p.get("to")), a = String.format("%.2f", (double) p.get("amount"));
      String msg = tone.equals("funny") ? "Hey " + from + " 👀 your wallet is too heavy! " + to + " is waiting for ₹" + a + ". Lighten it up 😄"
        : tone.equals("formal") ? "Dear " + from + ", ₹" + a + " is pending to " + to + " for " + t.get("name") + ". Kindly settle at the earliest."
        : "Hi " + from + ", a gentle reminder: you owe " + to + " ₹" + a + " for " + t.get("name") + ". Thanks!";
      db.update("insert into notifications(usr,trip,msg) values(?,?,?)", p.get("from"), id, msg);
      out.add(msg);
    }
    return Map.of("messages", out);
  }

  // ---- chatbot (rule based, reads the trip data) ----
  @PostMapping("/trips/{id}/chat")
  Map<String,String> chat(@PathVariable long id, @RequestBody Map<String,String> b) {
    String q = b.get("q").toLowerCase();
    var t = trip(id);
    var ms = (List<Map<String,Object>>) t.get("members");
    var ex = (List<Map<String,Object>>) t.get("expenses");
    var plan = (List<Map<String,Object>>) t.get("plan");
    double spent = (double) t.get("spent"), bud = ((Number) t.get("budget")).doubleValue();
    String cat = Arrays.asList("food", "travel", "stay", "shopping", "other").stream().filter(q::contains).findFirst().orElse(null);
    var who = ms.stream().filter(m -> q.contains(((String) m.get("name")).toLowerCase())).findFirst().orElse(null);
    String a;
    if (q.contains("owe") || q.contains("settle")) {
      Map<Long,String> nm = ms.stream().collect(Collectors.toMap(m -> ((Number) m.get("id")).longValue(), m -> (String) m.get("name")));
      a = plan.isEmpty() ? "Everyone is settled 🎉" : plan.stream().map(p -> nm.get((Long) p.get("from")) + " pays " + nm.get((Long) p.get("to")) + " ₹" + p.get("amount")).collect(Collectors.joining("\n"));
    } else if (q.contains("predict") || q.contains("estimate")) {
      a = "Predicted total: ₹" + t.get("predicted") + ". " + t.get("basis");
    } else if (q.contains("left") || q.contains("budget") || q.contains("limit")) {
      a = bud > 0 ? "Budget ₹" + bud + ", spent ₹" + spent + ", left ₹" + r2(bud - spent) : "No budget limit is set for this trip.";
    } else if (who != null || cat != null || q.contains("spen") || q.contains("total")) {
      final String c = cat;
      double s = ex.stream().filter(e -> who == null || e.get("paid_by").equals(who.get("id"))).filter(e -> c == null || ((String) e.get("category")).equalsIgnoreCase(c)).mapToDouble(e -> ((Number) e.get("amount")).doubleValue()).sum();
      a = (who != null ? who.get("name") + " paid " : "The group spent ") + "₹" + r2(s) + (cat != null ? " on " + cat : "") + ".";
    } else a = "Try: \"Who owes whom?\", \"How much did we spend on food?\", \"Budget left?\" or \"Predict budget\".";
    return Map.of("a", a);
  }

  // ---- UPI statement import (CSV: date,merchant,amount) ----
  @PostMapping(value = "/trips/{id}/upi", consumes = "text/plain")
  List<Map<String,Object>> upi(@PathVariable long id, @RequestParam String from, @RequestParam String to, @RequestBody String csv) {
    List<Map<String,Object>> out = new ArrayList<>();
    for (String line : csv.split("\\r?\\n")) {
      String[] c = line.split(",");
      if (c.length < 3) continue;
      String d = c[0].trim();
      if (d.compareTo(from) < 0 || d.compareTo(to) > 0) continue;
      double a;
      try { a = Double.parseDouble(c[2].trim()); } catch (Exception e) { continue; }
      String m = c[1].trim(), k = cat(m);
      out.add(Map.of("date", d, "title", m, "amount", a, "category", k, "group", Set.of("Food", "Travel", "Stay").contains(k) || a >= 500));
    }
    return out;
  }

  @GetMapping("/notifications")
  List<Map<String,Object>> notifs(@RequestParam long user) {
    return db.queryForList("select * from notifications where usr=? order by id desc limit 30", user);
  }
}

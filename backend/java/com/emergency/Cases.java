package com.emergency;

import java.sql.SQLException;
import java.util.*;
import static com.emergency.Accounts.*;
import static com.emergency.Database.check;

final class Cases {
    private final Database db;
    private final Accounts user;
    private final Scheduler scheduler;

    Cases(Database db, Accounts user, Scheduler scheduler) {
        this.db = db;
        this.user = user;
        this.scheduler = scheduler;
    }

    record Request(String caller, String phone, String patient, Integer age, boolean other,
                   String category, String description, String location, String landmark,
                   long node, Long hospital, boolean unresponsive, boolean worsening,
                   boolean multiple, boolean distinct, String flag) {}

    // Fictional classroom scoring only. No priority number is accepted from the public form.
    static int score(Request r) {
        int points = switch (r.category()) {
            case "CARDIAC", "RESPIRATORY", "STROKE_NEURO" -> 3;
            case "TRAUMA_ACCIDENT", "BURN", "MATERNITY", "PEDIATRIC" -> 2;
            case "GENERAL_MEDICAL" -> 1;
            default -> throw new IllegalArgumentException("Choose a category.");
        };
        if (r.unresponsive()) points += 2;
        if (r.worsening()) points++;
        if (r.multiple()) points++;
        return Math.min(5, points);
    }

    void submit(Request r) throws SQLException {
        db.write(() -> {
            user.require(PUBLIC, OPERATOR);
            boolean app = user.is(PUBLIC);
            long actor = user.id();
            String mobile = phone(r.phone());
            if (app) {
                check(!db.exists("""
                        SELECT 1 FROM emergency_cases WHERE requester_user_id=?
                        AND case_status NOT IN ('CANCELLED','COMPLETED')
                        """, actor), "You already have an active request. Open My requests.");
                check(!db.exists("SELECT 1 FROM account_risk WHERE user_id=? AND risk_level='SUSPENDED'", actor),
                        "App requests are suspended. Contact the call operator.");
            } else if (!r.distinct()) {
                check(!db.exists("""
                        SELECT 1 FROM emergency_cases WHERE caller_phone=? AND created_at >= NOW()-INTERVAL 2 HOUR
                        AND case_status NOT IN ('CANCELLED','COMPLETED')
                        """, mobile), "Possible duplicate. Check the queue and confirm a separate incident.");
            }
            if (r.hospital() != null) {
                check(db.exists("SELECT 1 FROM hospitals WHERE hospital_id=? AND active_status=1", r.hospital()),
                        "Selected hospital unavailable.");
            }
            check(r.age() == null || r.age() >= 0 && r.age() <= 130, "Age must be between 0 and 130.");
            String zone = db.one("SELECT operational_zone FROM road_nodes WHERE node_id=?", r.node())
                    .text("operational_zone");
            boolean flagged = !app && !r.flag().isBlank();
            String code = "ERS-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();
            long id = db.execute("""
                    INSERT INTO emergency_cases(case_code,requester_user_id,operator_user_id,source_type,
                        caller_name,caller_phone,patient_name,patient_age,requested_for_other,emergency_category,
                        condition_description,severity_level,operational_zone,location,landmark,nearest_node_id,
                        destination_hospital_id,suspicious_flagged,suspicious_flag_reason)
                    VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                    """, code, app ? actor : null, app ? null : actor, app ? "APP" : "PHONE",
                    required(r.caller(),120), mobile, required(r.patient(),120), r.age(), r.other(), r.category(),
                    required(r.description(),1000), score(r), zone, required(r.location(),255),
                    required(r.landmark(),255), r.node(), r.hospital(), flagged, flagged ? required(r.flag(),500) : null);
            String answers = "Simulation score " + score(r) + " • Unresponsive: " + r.unresponsive()
                    + " • Worsening: " + r.worsening() + " • Multiple people: " + r.multiple();
            scheduler.changeCase(actor, id, null, "SUBMITTED", answers);
            scheduler.process();
        });
    }

    void verify(long id, int severity, String note) throws SQLException {
        db.write(() -> {
            user.require(OPERATOR);
            check(severity >= 1 && severity <= 5, "Choose a valid priority.");
            var row = db.one("SELECT * FROM emergency_cases WHERE case_id=? AND case_status IN "
                    + Scheduler.WAITING, id);
            db.execute("UPDATE emergency_cases SET severity_level=?,case_status='UNDER_REVIEW' WHERE case_id=?",
                    severity, id);
            db.execute("""
                    INSERT INTO case_status_history(case_id,from_status,to_status,from_severity,to_severity,
                        changed_by_user_id,change_note) VALUES(?,?,'UNDER_REVIEW',?,?,?,?)
                    """, id, row.text("case_status"), row.id("severity_level"), severity, user.id(), required(note,500));
            db.audit(user.id(), "VERIFY", "CASE", id, note);
            scheduler.process();
        });
    }

    void cancel(long id, String reason) throws SQLException {
        db.write(() -> {
            user.require(PUBLIC, OPERATOR);
            String owner = user.is(PUBLIC) ? "requester_user_id" : "operator_user_id";
            var row = db.one("SELECT * FROM emergency_cases WHERE case_id=? AND " + owner + "=?", id, user.id());
            String status = row.text("case_status");
            check(List.of("SUBMITTED","UNDER_REVIEW","UNAVAILABLE","AMBULANCE_ASSIGNED").contains(status),
                    "This case cannot be cancelled at its current stage.");
            if (status.equals("AMBULANCE_ASSIGNED")) {
                release(db.one("SELECT * FROM ambulance_assignments WHERE active_case_id=?", id),
                        "CANCELLED", "AVAILABLE", reason);
            }
            db.execute("UPDATE emergency_cases SET cancellation_reason=? WHERE case_id=?", required(reason,500), id);
            scheduler.changeCase(user.id(), id, status, "CANCELLED", reason);
            scheduler.process();
        });
    }

    private void release(Database.Row mission, String state, String vehicle, String note) throws SQLException {
        long assignment = mission.id("assignment_id");
        db.execute("""
                UPDATE ambulance_assignments SET released_at=NOW(),assignment_status=?,release_reason=?
                WHERE assignment_id=?
                """, state, note, assignment);
        db.execute("UPDATE ambulances SET operational_status=? WHERE ambulance_id=?", vehicle, mission.id("ambulance_id"));
        scheduler.changeAssignment(user.id(), assignment, mission.text("assignment_status"), state, note);
    }

    private Database.Row mission(long id) throws SQLException {
        user.require(CREW);
        return db.one("""
                SELECT a.*, c.case_status FROM ambulance_assignments a
                JOIN ambulance_personnel p USING(personnel_id) JOIN emergency_cases c USING(case_id)
                WHERE p.user_id=? AND a.active_case_id=?
                """, user.id(), id);
    }

    static final List<String> STAGES = List.of("ASSIGNED", "ACKNOWLEDGED", "EN_ROUTE", "ARRIVED",
            "PATIENT_PICKED_UP", "HOSPITAL_ARRIVAL", "COMPLETED");

    void advance(long id, String expected, String note) throws SQLException {
        db.write(() -> {
            var job = mission(id);
            String from = job.text("assignment_status");
            check(from.equals(expected), "Mission changed. Refresh first.");
            int index = STAGES.indexOf(from);
            check(index >= 0 && index < STAGES.size()-1, "Mission already closed.");
            String next = STAGES.get(index + 1);
            long assignment = job.id("assignment_id");
            if (next.equals("COMPLETED")) {
                release(job, next, "AVAILABLE", note);
            } else {
                db.execute("""
                        UPDATE ambulance_assignments SET assignment_status=?,
                            acknowledged_at=IF(?='ACKNOWLEDGED',NOW(),acknowledged_at) WHERE assignment_id=?
                        """, next, next, assignment);
                scheduler.changeAssignment(user.id(), assignment, from, next, note);
                String vehicle = switch (next) {
                    case "ACKNOWLEDGED" -> "ASSIGNED";
                    case "EN_ROUTE" -> "EN_ROUTE";
                    case "ARRIVED" -> "AT_SCENE";
                    default -> "TRANSPORTING_PATIENT";
                };
                db.execute("UPDATE ambulances SET operational_status=? WHERE ambulance_id=?", vehicle, job.id("ambulance_id"));
            }
            if (!next.equals("ACKNOWLEDGED")) {
                scheduler.changeCase(user.id(), id, job.text("case_status"), next, note);
            } else db.audit(user.id(), next, "CASE", id, note);
            if (next.equals("COMPLETED")) scheduler.process();
        });
    }

    void unable(long id, String note) throws SQLException {
        db.write(() -> {
            var job = mission(id);
            check(List.of("ASSIGNED","ACKNOWLEDGED","EN_ROUTE").contains(job.text("assignment_status")),
                    "Cannot return this mission after arrival.");
            release(job, "ABORTED", "OUT_OF_SERVICE", required(note,500));
            scheduler.changeCase(user.id(), id, job.text("case_status"), "UNDER_REVIEW", note);
            scheduler.process();
        });
    }

    void report(long id, String reason) throws SQLException {
        db.write(() -> {
            user.require(CREW, OPERATOR);
            if (user.is(CREW)) {
                check(db.exists("""
                        SELECT 1 FROM ambulance_assignments JOIN ambulance_personnel USING(personnel_id)
                        WHERE case_id=? AND user_id=?
                        """, id, user.id()), "Not your mission.");
            }
            var row = db.one("SELECT requester_user_id FROM emergency_cases WHERE case_id=?", id);
            db.execute("UPDATE emergency_cases SET suspicious_flagged=1,suspicious_flag_reason=? WHERE case_id=?",
                    required(reason,255), id);
            if (row.get("requester_user_id") != null) {
                long owner = row.id("requester_user_id");
                db.execute("""
                        INSERT INTO misuse_records(user_id,case_id,reported_by_user_id,reason,evidence_notes)
                        VALUES(?,?,?,?,?)
                        """, owner, id, user.id(), reason, reason);
                db.execute("""
                        INSERT INTO account_risk(user_id,review_status) VALUES(?,'PENDING_REVIEW')
                        ON DUPLICATE KEY UPDATE review_status='PENDING_REVIEW'
                        """, owner);
            }
            db.audit(user.id(), "FLAG", "CASE", id, reason);
        });
    }
}

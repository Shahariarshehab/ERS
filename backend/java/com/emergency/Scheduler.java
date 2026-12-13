package com.emergency;

import com.emergency.Database.Row;
import java.sql.SQLException;

final class Scheduler {
    static final String WAITING = "('SUBMITTED','UNDER_REVIEW','UNAVAILABLE')";
    private final Database db;
    private long system;

    Scheduler(Database db) throws SQLException {
        this.db = db;
        db.write(() -> {
            db.execute("""
                    INSERT INTO users(full_name,phone,password_hash,role_id,account_status)
                    SELECT 'Automatic assignment','SYSTEM-AUTO','!',role_id,'DEACTIVATED'
                    FROM roles WHERE role_name='PUBLIC_USER'
                    AND NOT EXISTS(SELECT 1 FROM users WHERE phone='SYSTEM-AUTO')
                    """);
            system = db.one("SELECT user_id FROM users WHERE phone='SYSTEM-AUTO' AND account_status='DEACTIVATED'")
                    .id("user_id");
            process();
        });
    }

    // Call inside the same transaction that made a case or a vehicle available.
    void process() throws SQLException {
        var waiting = db.rows("""
                SELECT c.*, COALESCE(c.nearest_node_id, hub.node_id) scene
                FROM emergency_cases c
                LEFT JOIN road_nodes hub ON hub.operational_zone=c.operational_zone AND RIGHT(hub.node_code,4)='-HUB'
                WHERE c.case_status IN %s
                AND NOT EXISTS(SELECT 1 FROM ambulance_assignments a WHERE a.active_case_id=c.case_id)
                ORDER BY c.severity_level DESC, c.created_at, c.case_id
                """.formatted(WAITING));
        if (waiting.isEmpty()) return;
        var fleet = db.rows("""
                SELECT a.ambulance_id, a.registration_number, p.personnel_id,
                       COALESCE(a.base_node_id,hub.node_id) origin
                FROM ambulances a JOIN ambulance_personnel p ON p.personnel_id=a.assigned_personnel_id
                JOIN users u ON u.user_id=p.user_id
                LEFT JOIN road_nodes hub ON hub.operational_zone=a.operational_zone AND hub.node_code LIKE '%-HUB'
                WHERE a.active_status=1 AND a.operational_status='AVAILABLE'
                AND p.employment_status='ACTIVE' AND u.account_status='ACTIVE'
                AND NOT EXISTS(SELECT 1 FROM ambulance_assignments m WHERE m.released_at IS NULL
                               AND (m.personnel_id=p.personnel_id OR m.ambulance_id=a.ambulance_id))
                ORDER BY a.ambulance_id
                """);
        if (fleet.isEmpty()) return;
        Routes graph = new Routes(db);
        var hospitals = db.rows("""
                SELECT h.hospital_id, COALESCE(g.node_id,hub.node_id) gate
                FROM hospitals h LEFT JOIN road_nodes g ON g.hospital_id=h.hospital_id
                LEFT JOIN road_nodes hub ON hub.operational_zone=h.operational_zone AND hub.node_code LIKE '%-HUB'
                WHERE h.active_status=1 ORDER BY h.hospital_id
                """);
        for (Row request : waiting) {
            if (fleet.isEmpty()) break;
            if (request.get("scene") == null) continue;
            long scene = request.id("scene");
            Routes.Stop destination = null;
            boolean preferred = request.get("destination_hospital_id") != null;
            for (Row hospital : hospitals) {
                if (preferred && request.id("destination_hospital_id") != hospital.id("hospital_id")) continue;
                if (hospital.get("gate") == null) continue;
                var path = graph.shortest(scene, hospital.id("gate"));
                if (path != null && (destination == null || Routes.FASTEST.compare(path, destination) < 0)) {
                    destination = path;
                    request.put("destination_hospital_id", hospital.id("hospital_id"));
                }
            }
            if (preferred && destination == null) continue;
            Row best = null;
            Routes.Stop fastest = null;
            for (Row vehicle : fleet) {
                if (vehicle.get("origin") == null) continue;
                var path = graph.shortest(vehicle.id("origin"), scene);
                if (path != null && (fastest == null || Routes.FASTEST.compare(path, fastest) < 0)) {
                    best = vehicle;
                    fastest = path;
                }
            }
            if (best == null) continue;
            long assignment = assign(request, best);
            graph.save(db, assignment, best.id("origin"), fastest, destination);
            long crew = best.id("personnel_id");
            fleet.removeIf(vehicle -> vehicle.id("personnel_id") == crew);
        }
    }

    private long assign(Row request, Row vehicle) throws SQLException {
        long id = request.id("case_id");
        long ambulance = vehicle.id("ambulance_id");
        // The legacy dispatcher_id foreign key records the non-login automation account.
        long assignment = db.execute("""
                INSERT INTO ambulance_assignments(case_id,ambulance_id,dispatcher_id,personnel_id,destination_hospital_id)
                VALUES(?,?,?,?,?)
                """, id, ambulance, system, vehicle.id("personnel_id"), request.get("destination_hospital_id"));
        db.execute("UPDATE ambulances SET operational_status='ASSIGNED' WHERE ambulance_id=?", ambulance);
        db.execute("UPDATE emergency_cases SET destination_hospital_id=? WHERE case_id=?",
                request.get("destination_hospital_id"),id);
        String note = "Automatic assignment to " + vehicle.text("registration_number");
        changeCase(system, id, request.text("case_status"), "AMBULANCE_ASSIGNED", note);
        changeAssignment(system, assignment, null, "ASSIGNED", note);
        return assignment;
    }

    void changeCase(long actor, long id, String from, String to, String note) throws SQLException {
        db.execute("UPDATE emergency_cases SET case_status=? WHERE case_id=?", to, id);
        db.execute("""
                INSERT INTO case_status_history(case_id,from_status,to_status,changed_by_user_id,change_note)
                VALUES(?,?,?,?,?)
                """, id, from, to, actor, note);
        db.audit(actor, to, "CASE", id, note);
    }

    void changeAssignment(long actor, long id, String from, String to, String note) throws SQLException {
        db.execute("""
                INSERT INTO assignment_status_history(assignment_id,from_status,to_status,changed_by_user_id,notes)
                VALUES(?,?,?,?,?)
                """, id, from, to, actor, note);
    }
}

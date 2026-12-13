package com.emergency;

import java.sql.SQLException;
import static com.emergency.Accounts.*;
import static com.emergency.Database.check;

final class Management {
    private final Database db;
    private final Accounts user;
    private final Scheduler scheduler;

    Management(Database db, Accounts user, Scheduler scheduler) {
        this.db = db;
        this.user = user;
        this.scheduler = scheduler;
    }

    void userStatus(long id, String status) throws SQLException {
        db.write(() -> {
            user.require(ADMIN);
            check(id != user.id(), "You cannot disable your own account.");
            var account = db.one("""
                    SELECT role_name FROM users JOIN roles USING(role_id)
                    WHERE user_id=? AND phone <> 'SYSTEM-AUTO'
                    """, id);
            check(ROLES.contains(account.text("role_name")), "Inactive legacy role.");
            check(!db.exists("""
                    SELECT 1 FROM ambulance_assignments JOIN ambulance_personnel USING(personnel_id)
                    WHERE released_at IS NULL AND user_id=?
                    """, id), "This crew member has an active assignment.");
            db.execute("UPDATE users SET account_status=? WHERE user_id=?", status,id);
            db.audit(user.id(),"ACCOUNT_STATUS","USER",id,status);
            scheduler.process();
        });
    }

    void condition(long id, String status, String note) throws SQLException {
        db.write(() -> {
            user.require(ADMIN,CREW);
            if (user.is(CREW)) check(db.exists("""
                    SELECT 1 FROM ambulances a JOIN ambulance_personnel p ON a.assigned_personnel_id=p.personnel_id
                    WHERE a.ambulance_id=? AND p.user_id=?
                    """,id,user.id()),"Not your vehicle.");
            check(status.equals("AVAILABLE") || status.equals("OUT_OF_SERVICE"),"Choose a valid status.");
            check(!db.exists("SELECT 1 FROM ambulance_assignments WHERE active_ambulance_id=?",id),
                    "For active missions, use the mission screen.");
            db.execute("UPDATE ambulances SET operational_status=?, notes=? WHERE ambulance_id=?",
                    status,required(note,500),id);
            db.audit(user.id(),status,"AMBULANCE",id,note);
            scheduler.process();
        });
    }

    void vehicle(long id, String plate, String type, long base, Long personnel, String notes, boolean active)
            throws SQLException {
        db.write(() -> {
            user.require(ADMIN);
            String zone = db.one("SELECT operational_zone FROM road_nodes WHERE node_id=?",base).text("operational_zone");
            check(!db.exists("SELECT 1 FROM ambulance_assignments WHERE active_ambulance_id=?",id),
                    "Wait for the active mission to finish.");
            long saved = id;
            if (id == 0) {
                saved = db.execute("""
                        INSERT INTO ambulances(registration_number,ambulance_type,operational_zone,base_node_id,
                            assigned_personnel_id,notes,active_status) VALUES(?,?,?,?,?,?,?)
                        """, required(plate,30),type,zone,base,personnel,notes,active);
            } else {
                db.execute("""
                        UPDATE ambulances SET registration_number=?,ambulance_type=?,operational_zone=?,
                            base_node_id=?,assigned_personnel_id=?,notes=?,active_status=? WHERE ambulance_id=?
                        """,required(plate,30),type,zone,base,personnel,notes,active,id);
            }
            db.audit(user.id(),"SAVE","AMBULANCE",saved,plate);
            scheduler.process();
        });
    }

    void hospital(long id, String name, String zone, String address, String mobile, String type, boolean active)
            throws SQLException {
        db.write(() -> {
            user.require(ADMIN);
            long saved = id;
            if (id == 0) {
                saved = db.execute("""
                        INSERT INTO hospitals(hospital_name,operational_zone,address,contact_number,hospital_type,
                            active_status) VALUES(?,?,?,?,?,?)
                        """,required(name,160),zone,required(address,255),required(mobile,25),type,active);
            } else {
                if (!active) check(!db.exists("""
                        SELECT 1 FROM emergency_cases WHERE destination_hospital_id=?
                        AND case_status NOT IN ('COMPLETED','CANCELLED')
                        """,id),"This hospital is selected by an active case.");
                db.execute("""
                        UPDATE hospitals SET hospital_name=?,operational_zone=?,address=?,contact_number=?,
                            hospital_type=?,active_status=? WHERE hospital_id=?
                        """,required(name,160),zone,required(address,255),required(mobile,25),type,active,id);
            }
            db.audit(user.id(),"SAVE","HOSPITAL",saved,name);
            scheduler.process();
        });
    }

    void review(long report, String decision, String note) throws SQLException {
        db.write(() -> {
            user.require(ADMIN);
            long owner = db.one("SELECT user_id FROM misuse_records WHERE misuse_id=? AND decision='PENDING'",report)
                    .id("user_id");
            db.execute("UPDATE misuse_records SET decision=?,review_date=NOW(),reviewed_by=? WHERE misuse_id=?",
                    decision,user.id(),report);
            int total = (int) db.one("""
                    SELECT COUNT(*) total FROM misuse_records WHERE user_id=?
                    AND decision IN ('CONFIRMED_MISUSE','SUSPEND_APP')
                    """,owner).id("total");
            boolean pending = db.exists("SELECT 1 FROM misuse_records WHERE user_id=? AND decision='PENDING'",owner);
            String risk = total >= 3 ? "RED" : total > 0 ? "YELLOW" : "GREEN";
            if ("SUSPEND_APP".equals(decision) || db.exists(
                    "SELECT 1 FROM account_risk WHERE user_id=? AND risk_level='SUSPENDED'",owner)) {
                risk = "SUSPENDED";
            }
            db.execute("""
                    UPDATE account_risk SET risk_level=?,confirmed_misuse_count=?,review_status=?,
                        last_reviewed_by=?,restriction_reason=? WHERE user_id=?
                    """,risk,total,pending ? "PENDING_REVIEW" : "RESOLVED",user.id(),required(note,255),owner);
            db.audit(user.id(),decision,"MISUSE",report,note);
        });
    }

    void risk(long owner, String level, String note) throws SQLException {
        db.write(() -> {
            user.require(ADMIN);
            db.execute("""
                    UPDATE account_risk SET risk_level=?,restriction_reason=?,last_reviewed_by=?
                    WHERE user_id=?
                    """,level,required(note,255),user.id(),owner);
            db.audit(user.id(),"RISK_" + level,"USER",owner,note);
        });
    }

    void traffic(long edge, String status) throws SQLException {
        db.write(() -> {
            user.require(ADMIN);
            db.execute("UPDATE road_edges SET traffic_status=? WHERE edge_id=?",status,edge);
            db.audit(user.id(),"TRAFFIC","ROAD",edge,status);
            scheduler.process();
        });
    }
}

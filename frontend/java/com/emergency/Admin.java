package com.emergency;

import com.emergency.Database.Row;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.sql.SQLException;
import java.util.*;
import static com.emergency.Accounts.*;
import static com.emergency.Forms.*;

final class Admin {
    final Dashboard ui;
    final Database db;
    final Accounts user;
    final Management service;

    Admin(Dashboard ui) {
        this.ui = ui;
        db = ui.db;
        user = ui.user;
        service = new Management(db,user,ui.scheduler);
    }

    void users() throws SQLException {
        var records = db.rows("""
                SELECT u.user_id,full_name,phone,email,role_name role,account_status status
                FROM users u JOIN roles USING(role_id)
                WHERE role_name IN (?,?,?,?) AND phone<>'SYSTEM-AUTO' ORDER BY user_id
                """,PUBLIC,OPERATOR,CREW,ADMIN);
        var list = table(records,"full_name","phone","email","role","status");
        ui.content(card(line(label("Accounts","subtitle"),space(),
                        primary("+  New account",() -> ui.registration(true))),searchable(list),
                action("Change account status",list,row -> {
                    var form = new Forms();
                    var status = form.choice("Account status","ACTIVE","SUSPENDED","DEACTIVATED");
                    status.setValue(row.text("status"));
                    ui.editor(row.text("full_name"),form.finish("Save status",() -> {
                        service.userStatus(row.id("user_id"),status.getValue());
                        ui.reload();
                    }));
                })));
    }

    void fleet() throws SQLException {
        String query = """
                SELECT a.*,a.registration_number plate,a.ambulance_type type,a.operational_status status,
                       u.full_name crew,n.node_name base
                FROM ambulances a LEFT JOIN ambulance_personnel p ON a.assigned_personnel_id=p.personnel_id
                LEFT JOIN users u ON u.user_id=p.user_id LEFT JOIN road_nodes n ON n.node_id=a.base_node_id
                """;
        boolean staff = user.is(ADMIN);
        var fleet = staff ? db.rows(query) : db.rows(query + " WHERE p.user_id=?",user.id());
        var list = table(fleet,"plate","type","base","status","crew","notes");
        var buttons = line(action("Vehicle condition",list,this::condition));
        if (staff) buttons.getChildren().addAll(action("Edit vehicle",list,this::vehicle),
                primary("+  Add vehicle",() -> vehicle(new Row())));
        ui.content(card(searchable(list),buttons));
    }

    private void condition(Row row) {
        var form = new Forms();
        var status = form.choice("Availability","AVAILABLE","OUT_OF_SERVICE");
        if ("OUT_OF_SERVICE".equals(row.text("status"))) status.setValue("OUT_OF_SERVICE");
        var note = form.text("Condition or issue",row.text("notes"));
        ui.editor(row.text("plate"),form.finish("Update condition",() -> {
            service.condition(row.id("ambulance_id"),status.getValue(),note.getText());
            ui.reload();
        }));
    }

    private void vehicle(Row row) throws SQLException {
        var form = new Forms();
        var plate = form.text("Registration",row.text("plate"));
        var type = form.choice("Type","BASIC_LIFE_SUPPORT","ADVANCED_LIFE_SUPPORT","ICU_CARDIAC","PATIENT_TRANSPORT");
        if (!row.isEmpty()) type.setValue(row.text("type"));
        var base = form.select("Base",db.rows(Screens.NODES),row.get("base_node_id"),false);
        var crew = form.select("Crew",db.rows("""
                SELECT personnel_id id, CONCAT(full_name,' / ',employee_code) name
                FROM ambulance_personnel JOIN users USING(user_id) ORDER BY full_name
                """),row.get("assigned_personnel_id"),true);
        var notes = form.text("Notes",row.text("notes"));
        var active = form.toggle("Active vehicle");
        active.setSelected(row.isEmpty() || row.yes("active_status"));
        ui.editor("Vehicle details",form.finish("Save vehicle",() -> {
            service.vehicle(row.isEmpty() ? 0 : row.id("ambulance_id"),plate.getText(),type.getValue(),
                    base.getValue().id(),crew.getValue().id(),notes.getText(),active.isSelected());
            ui.reload();
        }));
    }

    void hospitals() throws SQLException {
        var list = table(db.rows("SELECT * FROM hospitals ORDER BY hospital_name"),
                "hospital_name","operational_zone","address","contact_number","hospital_type","active_status");
        ui.content(card(searchable(list),line(action("Edit hospital",list,this::hospital),
                primary("+  Add hospital",() -> hospital(new Row())))));
    }

    private void hospital(Row row) {
        var form = new Forms();
        var name = form.text("Hospital",row.text("hospital_name"));
        var address = form.text("Address",row.text("address"));
        var phone = form.text("Contact",row.text("contact_number"));
        var zone = form.choice("Zone","DHAKA_METRO","MIRPUR","SAVAR");
        var type = form.choice("Type","GOVERNMENT","PRIVATE","TRAUMA_CENTER","CARDIAC_SPECIALTY","GENERAL");
        if (!row.isEmpty()) {
            zone.setValue(row.text("operational_zone"));
            type.setValue(row.text("hospital_type"));
        }
        var active = form.toggle("Accepting requests");
        active.setSelected(row.isEmpty() || row.yes("active_status"));
        ui.editor("Hospital details",form.finish("Save hospital",() -> {
            service.hospital(row.isEmpty() ? 0 : row.id("hospital_id"),name.getText(),zone.getValue(),
                    address.getText(),phone.getText(),type.getValue(),active.isSelected());
            ui.reload();
        }));
    }

    void risk() throws SQLException {
        var accounts = table(db.rows("""
                SELECT a.*,u.full_name,a.confirmed_misuse_count confirmed FROM account_risk a
                JOIN users u USING(user_id) ORDER BY confirmed DESC
                """),"full_name","risk_level","confirmed","review_status","restriction_reason");
        var reports = table(db.rows("""
                SELECT m.*,u.full_name FROM misuse_records m JOIN users u USING(user_id)
                ORDER BY m.misuse_id DESC
                """),"full_name","reason","evidence_notes","decision","created_at");
        var flags = table(db.rows("""
                SELECT case_code,source_type,suspicious_flag_reason,case_status FROM emergency_cases
                WHERE suspicious_flagged=1 ORDER BY case_id DESC
                """),"case_code","source_type","suspicious_flag_reason","case_status");
        ui.content(card(label("Misuse reports","subtitle"),reports,action("Review pending report",reports,row -> {
            var form = new Forms();
            var decision = form.choice("Decision","UNCONFIRMED","CONFIRMED_MISUSE","CLEARED","SUSPEND_APP");
            var note = form.text("Review notes","");
            ui.editor("Review report",form.finish("Record decision",() -> {
                service.review(row.id("misuse_id"),decision.getValue(),note.getText());
                ui.reload();
            }));
        })),card(label("App access","subtitle"),accounts,action("Review access",accounts,row -> {
            var form = new Forms();
            var risk = form.choice("Risk level","GREEN","YELLOW","RED","SUSPENDED");
            risk.setValue(row.text("risk_level"));
            var note = form.text("Reason","");
            ui.editor(row.text("full_name"),form.finish("Save decision",() -> {
                service.risk(row.id("user_id"),risk.getValue(),note.getText());
                ui.reload();
            }));
        })),card(label("Flagged cases including telephone calls","subtitle"),flags));
    }

    void audit() throws SQLException {
        var list = table(db.rows("""
                SELECT l.*,u.full_name actor FROM audit_logs l LEFT JOIN users u ON u.user_id=l.actor_user_id
                ORDER BY audit_id DESC
                """),"created_at","actor","action_type","entity_type","entity_id","details");
        ui.content(card(searchable(list),action("Inspect",list,r -> message(r.text("action_type"),
                r.text("old_value") + " → " + r.text("new_value") + "\n" + r.text("details")))));
    }

    void roads() throws SQLException {
        var list = table(db.rows("""
                SELECT e.*,a.node_name origin,b.node_name destination FROM road_edges e
                JOIN road_nodes a ON a.node_id=e.from_node_id JOIN road_nodes b ON b.node_id=e.to_node_id
                """),"road_name","origin","destination","distance_km","travel_time_minutes","traffic_status");
        ui.content(card(label("Road conditions • simulated network","subtitle"),new RoadMap(db,List.of()),
                searchable(list),action("Update traffic",list,row -> {
            var form = new Forms();
            var status = form.choice("Traffic","CLEAR","MODERATE","CONGESTED","BLOCKED");
            status.setValue(row.text("traffic_status"));
            ui.editor(row.text("road_name"),form.finish("Save road condition",() -> {
                service.traffic(row.id("edge_id"),status.getValue());
                ui.reload();
            }));
        })));
    }

    private VBox metric(String name, String query) throws SQLException {
        var result = card(label(name,"muted"),label(db.one(query).text("total"),"title"));
        HBox.setHgrow(result,Priority.ALWAYS);
        return result;
    }

    private VBox chart(String title, String column) throws SQLException {
        var x = new CategoryAxis();
        var y = new NumberAxis();
        var chart = new BarChart<String,Number>(x,y);
        chart.setAnimated(false);
        chart.setLegendVisible(false);
        chart.setPrefHeight(224);
        var series = new XYChart.Series<String, Number>();
        // Only the fixed column expressions below are used for grouping.
        for (var row : db.rows("SELECT " + column + " category, COUNT(*) total FROM emergency_cases GROUP BY 1 ORDER BY 1")) {
            series.getData().add(new XYChart.Data<>(pretty(row.text("category")),row.id("total")));
        }
        chart.getData().add(series);
        return card(label(title,"subtitle"),chart);
    }

    void reports() throws SQLException {
        var list = table(db.rows("""
                SELECT c.case_code,c.case_status,c.severity_level priority,c.source_type,c.operational_zone,
                       a.registration_number vehicle,r.estimated_minutes minutes
                FROM emergency_cases c LEFT JOIN ambulance_assignments m ON m.active_case_id=c.case_id
                LEFT JOIN ambulances a USING(ambulance_id) LEFT JOIN dispatch_routes r USING(assignment_id)
                ORDER BY c.case_id DESC
                """),"case_code","case_status","priority","source_type","operational_zone","vehicle","minutes");
        ui.content(line(metric("Requests","SELECT COUNT(*) total FROM emergency_cases"),
                        metric("Waiting","SELECT COUNT(*) total FROM emergency_cases WHERE case_status IN " + Scheduler.WAITING),
                        metric("Assigned","SELECT COUNT(*) total FROM ambulance_assignments WHERE released_at IS NULL"),
                        metric("Completed","SELECT COUNT(*) total FROM emergency_cases WHERE case_status='COMPLETED'")),
                card(line(label("Recent operations","subtitle"),space(),button("Refresh",ui::reload)),list),
                chart("Requests by category","emergency_category"), chart("Daily volume","DATE(created_at)"),
                chart("Requests by zone","operational_zone"),chart("Case status","case_status"),
                chart("Priority distribution","severity_level"));
    }
}

package com.emergency;

import com.emergency.Database.Row;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.sql.SQLException;
import java.util.*;
import static com.emergency.Accounts.*;
import static com.emergency.Forms.*;

final class Screens {
    final Dashboard ui;
    final Database db;
    final Accounts user;
    final Cases cases;

    Screens(Dashboard ui) {
        this.ui = ui;
        db = ui.db;
        user = ui.user;
        cases = ui.cases;
    }

    static final String NODES = """
            SELECT node_id id, CONCAT(operational_zone,'  /  ',node_name) name
            FROM road_nodes ORDER BY operational_zone,node_name
            """;

    private Row personal() throws SQLException {
        return db.one("""
                SELECT u.full_name,u.phone,u.email,p.* FROM users u
                LEFT JOIN user_profiles p ON p.user_id=u.user_id WHERE u.user_id=?
                """, user.id());
    }

    void profile() throws SQLException {
        var person = personal();
        var form = new Forms();
        var name = form.text("Full name",person.text("full_name"));
        var phone = form.text("Phone",person.text("phone"));
        var email = form.text("Email",person.text("email"));
        var zone = form.choice("Zone","DHAKA_METRO","MIRPUR","SAVAR");
        if (person.get("default_zone") != null) zone.setValue(person.text("default_zone"));
        var address = form.text("Address",person.text("address_line"));
        var landmark = form.text("Landmark",person.text("landmark_note"));
        var contact = form.text("Emergency contact",person.text("emergency_contact_name"));
        var number = form.text("Emergency phone",person.text("emergency_contact_phone"));
        ui.content(form.finish("Save changes", () -> {
            user.profile(name.getText(),phone.getText(),email.getText(),zone.getValue(),
                    address.getText(),landmark.getText(),contact.getText(),number.getText());
            ui.reload();
            message("Profile updated","Your details have been saved.");
        }));
    }

    void intake() throws SQLException {
        boolean app = user.is(PUBLIC);
        var person = app ? personal() : new Row();
        var form = new Forms();
        var caller = form.text("Caller name",person.text("full_name"));
        var phone = form.text("Caller mobile",person.text("phone"));
        var patient = form.text("Patient name",person.text("full_name"));
        var age = form.text("Age (optional)","");
        var category = form.choice("Category","GENERAL_MEDICAL","CARDIAC","TRAUMA_ACCIDENT","RESPIRATORY",
                "STROKE_NEURO","MATERNITY","PEDIATRIC","BURN");
        var condition = form.text("Describe the situation","");
        var location = form.text("Pickup address",person.text("address_line"));
        var landmark = form.text("Landmark",person.text("landmark_note"));
        var node = form.select("Nearest road point",db.rows(NODES),null,false);
        node.setValue(null);
        node.setPromptText("Choose a pickup point");
        var hospital = form.select("Hospital • None selects nearest reachable",db.rows("""
                SELECT hospital_id id,hospital_name name FROM hospitals WHERE active_status=1 ORDER BY name
                """),null,true);
        var other = form.toggle("Requesting for another person");
        other.setOnAction(event -> {
            patient.setText(other.isSelected() ? "" : caller.getText());
            if (other.isSelected()) patient.requestFocus();
        });
        var unresponsive = form.toggle("Person is unresponsive");
        var worsening = form.toggle("Situation is worsening");
        var multiple = form.toggle("Multiple people affected");
        var distinct = app ? null : form.toggle("Verified separate incident");
        var flag = app ? null : form.text("Concern for review (optional)","");
        ui.content(label("Training scenario only. Priority is calculated from the category and answers.", "muted"),
                form.finish(app ? "Submit request" : "Register telephone request", () -> {
                    if (!form.complete(caller, phone, patient, condition, location, landmark, node)) return;
                    Database.check(age.getText().trim().matches("[0-9]{0,3}"), "Enter an age in years.");
                    cases.submit(new Cases.Request(caller.getText(), phone.getText(), patient.getText(),
                            age.getText().isBlank() ? null : Integer.valueOf(age.getText().trim()), other.isSelected(),
                            category.getValue(),condition.getText(),location.getText(),landmark.getText(),
                            node.getValue().id(),hospital.getValue().id(),unresponsive.isSelected(),
                            worsening.isSelected(),multiple.isSelected(),!app && distinct.isSelected(),
                            app ? "" : flag.getText()));
                    ui.show(app ? "My requests" : "Call history");
                }));
    }

    private static final String CASES = """
            SELECT c.*, c.severity_level priority, c.case_code code,c.case_status status,
                   c.patient_name patient, c.operational_zone zone, v.registration_number vehicle,
                   h.hospital_name hospital,a.assignment_status mission,a.assignment_id,
                   a.assigned_at,a.acknowledged_at,a.released_at,p.contact_number crew_phone
            FROM emergency_cases c
            LEFT JOIN ambulance_assignments a ON a.case_id=c.case_id
            LEFT JOIN ambulances v ON v.ambulance_id=a.ambulance_id
            LEFT JOIN ambulance_personnel p ON p.personnel_id=a.personnel_id
            LEFT JOIN hospitals h ON h.hospital_id=c.destination_hospital_id
            """;
    private static final String LAST_ASSIGNMENT = """
             AND (a.assignment_id IS NULL OR a.assignment_id=(
                SELECT MAX(m.assignment_id) FROM ambulance_assignments m WHERE m.case_id=c.case_id))
            """;
    private static final String LATEST = LAST_ASSIGNMENT + " ORDER BY c.created_at DESC,c.case_id DESC";

    void requests() throws SQLException {
        boolean app = user.is(PUBLIC);
        List<Row> rows = app ? db.rows(CASES + " WHERE c.requester_user_id=?" + LATEST,user.id())
                : db.rows(CASES + " WHERE c.case_status IN " + Scheduler.WAITING + LAST_ASSIGNMENT
                        + " ORDER BY priority DESC,c.created_at,c.case_id");
        var list = table(rows,"code","patient","priority","status",app ? "vehicle" : "caller_phone","created_at");
        var actions = new FlowPane(8,8,action("Details & tracking",list,this::detail));
        if (app) actions.getChildren().add(action("Cancel request",list,this::cancel));
        else actions.getChildren().addAll(action("Verify priority",list,this::verify),action("Flag for review",list,this::flag));
        String target = app ? "Request ambulance" : "Register call";
        ui.content(line(label(app ? "Request history and live status" : "Highest priority first • FIFO for ties","subtitle"),
                        space(),button("Refresh",ui::reload),primary("+  " + target,() -> ui.show(target))),
                card(searchable(list),actions),
                label("Select a row for details. The list refreshes every 12 seconds when no row is selected.","muted"));
    }

    void calls() throws SQLException {
        var rows = db.rows(CASES + " WHERE c.operator_user_id=?" + LATEST,user.id());
        var list = table(rows,"code","caller_name","caller_phone","priority","status","vehicle");
        ui.content(card(searchable(list),line(action("Details",list,this::detail),
                action("Cancel call",list,this::cancel),action("Report concern",list,this::flag))));
    }

    void missions(boolean history) throws SQLException {
        var rows = db.rows(CASES + " WHERE p.user_id=? AND a.released_at IS "
                + (history ? "NOT NULL" : "NULL") + " ORDER BY a.assignment_id DESC",user.id());
        if (!history && !rows.isEmpty()) {
            var missions = new VBox(16);
            for (Row row : rows) missions.getChildren().add(missionCard(row));
            ui.content(line(label("Current assignment","subtitle"),space(),button("Refresh",ui::reload)),missions);
            return;
        }
        var list = table(rows,"code","patient","vehicle","mission","location","assigned_at");
        var actions = new FlowPane(8,8,action("Details & route",list,this::detail),action("Report concern",list,this::flag));
        ui.content(line(label(history ? "Released assignments" : "Current assignment","subtitle"),
                space(),button("Refresh",ui::reload)),card(searchable(list),actions));
    }

    private VBox missionCard(Row row) {
        String stage = row.text("mission");
        int current = Cases.STAGES.indexOf(stage);
        var note = new TextField();
        note.setPromptText("Mission note (optional)");
        var updates = new FlowPane(8,8);
        var steps = List.of("Accept call","En route","Arrived at scene","Patient picked up",
                "Arrived at hospital","Complete mission");
        for (int i = 0; i < steps.size(); i++) {
            if (i == current) {
                updates.getChildren().add(primary(steps.get(i), () -> {
                    cases.advance(row.id("case_id"),stage,note.getText());
                    ui.reload();
                }));
            } else if (current > 0 && i > 0) {
                var step = new Button((i < current ? "✓  " : "") + steps.get(i));
                step.setDisable(true);
                updates.getChildren().add(step);
            }
        }
        var actions = new FlowPane(8,8,button("Details & route",() -> detail(row)),
                button("Report concern",() -> flag(row)));
        if (current <= 2) actions.getChildren().add(button("Unable to respond",() -> unable(row)));
        return card(line(label(row.text("code") + "   •   " + row.text("vehicle"),"subtitle"),space(),
                        label(stage.equals("ACKNOWLEDGED") ? "Call accepted" : pretty(stage),"accent")),
                label(row.text("patient") + "   •   " + row.text("location") + "   •   " + row.text("landmark"),"normal"),
                label("Hospital   /   " + row.text("hospital"),"normal"),actions,new Separator(),note,updates);
    }

    private void unable(Row row) {
        var form = new Forms();
        var reason = form.text("Reason","");
        ui.editor("Return to queue",form.finish("Mark vehicle out of service and requeue",() -> {
            cases.unable(row.id("case_id"),reason.getText());
            ui.reload();
        }));
    }

    private void verify(Row row) {
        var form = new Forms();
        var priority = form.choice("Verified simulation priority","1","2","3","4","5");
        priority.setValue(row.text("priority"));
        var note = form.text("Reason for verification","");
        ui.editor(row.text("code"),form.finish("Save verification",() -> {
            cases.verify(row.id("case_id"),Integer.parseInt(priority.getValue()),note.getText());
            ui.reload();
        }));
    }

    private void flag(Row row) {
        var form = new Forms();
        var note = form.text("Reason for administrator review","");
        ui.editor(row.text("code"),form.finish("Send for review",() -> {
            cases.report(row.id("case_id"), note.getText());
            ui.reload();
        }));
    }

    private void cancel(Row row) {
        var form = new Forms();
        var note = form.text("Cancellation reason","");
        ui.editor(row.text("code"),form.finish("Confirm cancellation",() -> {
            cases.cancel(row.id("case_id"),note.getText());
            ui.reload();
        }));
    }

    void detail(Row row) throws SQLException {
        long id = row.id("case_id");
        var details = card(line(label(row.text("code"),"accent"),label(pretty(row.text("status")),"subtitle"),
                        space(),button("Back",ui::reload)),
                label(row.text("patient") + "   •   " + pretty(row.text("emergency_category"))
                        + "   /   Priority " + row.text("priority"),"subtitle"),
                label(row.text("condition_description"),"normal"),
                label("Pickup   /   " + row.text("location") + "  •  " + row.text("landmark"),"normal"),
                label("Caller   /   " + row.text("caller_name") + "   " + row.text("caller_phone"),"normal"),
                label("Hospital   /   " + row.text("hospital"),"normal"));
        if (!user.is(PUBLIC) && row.get("patient_age") != null) {
            details.getChildren().add(label("Patient age   /   " + row.text("patient_age"), "normal"));
        }
        if (row.get("assignment_id") != null) {
            details.getChildren().add(label(row.text("vehicle") + "   •   " + pretty(row.text("mission"))
                    + "   •   " + row.text("crew_phone"), "accent"));
            var route = db.rows("""
                    SELECT s.node_id,s.leg_type leg,n.node_name stop,s.cumulative_distance_km km,s.cumulative_minutes minutes
                    FROM dispatch_routes r JOIN dispatch_route_steps s USING(route_id)
                    JOIN road_nodes n USING(node_id) WHERE r.assignment_id=? ORDER BY step_order
                    """, row.id("assignment_id"));
            if (!route.isEmpty()) {
                details.getChildren().addAll(label("Estimated route","subtitle"),
                        label("Teal to pickup   /   Blue to hospital   •   Simulated road network","muted"),
                        new RoadMap(db,route),
                        table(route,"leg","stop","km","minutes"));
            }
        }
        var history = db.rows("""
                SELECT changed_at, to_status stage, to_severity priority, change_note note
                FROM case_status_history WHERE case_id=? ORDER BY history_id DESC
                """,id);
        details.getChildren().add(label("Status history","subtitle"));
        for (var event : history) {
            details.getChildren().add(label(event.text("changed_at") + "    " + pretty(event.text("stage"))
                    + "  " + event.text("priority") + "    " + event.text("note"),"normal"));
        }
        ui.content(details);
    }
}

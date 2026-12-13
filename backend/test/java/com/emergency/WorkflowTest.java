package com.emergency;

import com.emergency.config.*;
import java.nio.file.Path;
import org.junit.jupiter.api.*;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class WorkflowTest {
    EmbeddedDatabaseManager server;
    Database db;
    Scheduler queue;
    Accounts user;
    Cases cases;
    long first;
    long second;

    @BeforeAll void start() throws Exception {
        Path dir = Path.of("target", "trial-" + System.nanoTime());
        server = EmbeddedDatabaseManager.startIfNeeded(DatabaseConfig.embeddedAt(dir.resolve("data"), dir.resolve("bin"), true));
        db = new Database(server.getResolvedConfig());
        // Start the workflow tests with an empty queue in the isolated test database.
        assertEquals(7,db.rows("SELECT case_id FROM emergency_cases WHERE case_code LIKE 'DEMO-%'").size());
        db.execute("DELETE FROM emergency_cases WHERE case_code LIKE 'DEMO-%'");
        queue = new Scheduler(db);
        user = new Accounts(db);
        cases = new Cases(db, user, queue);
    }

    @AfterAll void stop() throws Exception {
        if (db != null) db.close();
        if (server != null) server.close();
    }

    Cases.Request request(boolean high, String phone) {
        return new Cases.Request("Test", phone, "Patient", 24, true,
                high ? "CARDIAC" : "GENERAL_MEDICAL", "Simulation", "Street", "Shop",
                1, high ? 1L : null, high, false, false, false, "");
    }

    @Test @Order(1) void publicRequestAndAccess() throws Exception {
        user.login("inteshar@gmail.com","bubt1234");
        assertTrue(user.is(Accounts.PUBLIC));
        assertThrows(IllegalArgumentException.class, () -> user.login("tanvir@gmail.com","bubt1234"));
        user.login("user1@gmail.com", "bubt1234");
        db.execute("UPDATE ambulances SET operational_status='OUT_OF_SERVICE'");
        var low = request(false, "01700000021");
        assertEquals(1, Cases.score(low));
        cases.submit(low);
        assertThrows(IllegalArgumentException.class, () -> cases.submit(low));
        assertThrows(IllegalArgumentException.class, () -> cases.verify(1,5,"Test"));
    }

    @Test @Order(2) void priorityAndFifo() throws Exception {
        user.login("biplob@gmail.com", "bubt1234");
        var urgent = request(true, "01711111111");
        assertEquals(5, Cases.score(urgent));
        cases.submit(urgent);
        assertThrows(IllegalArgumentException.class, () -> cases.submit(urgent));
        cases.submit(request(true, "01711111112"));
        var waiting = db.rows("SELECT case_id FROM emergency_cases WHERE severity_level=5 ORDER BY case_id");
        first = waiting.getFirst().id("case_id");
        second = waiting.getLast().id("case_id");
        db.write(() -> {
            db.execute("UPDATE ambulances SET operational_status='AVAILABLE' WHERE ambulance_id=1");
            queue.process();
        });
        assertTrue(db.exists("SELECT 1 FROM ambulance_assignments WHERE active_case_id=?", first));
        assertTrue(db.exists("SELECT 1 FROM dispatch_route_steps WHERE leg_type='TO_HOSPITAL'"));
    }

    @Test @Order(3) void crewCompletionAndRetry() throws Exception {
        user.login("ambulance1@gmail.com", "bubt1234");
        for (String stage : Cases.STAGES) {
            if (!stage.equals("COMPLETED")) cases.advance(first, stage, "Demo");
        }
        assertTrue(db.exists("SELECT 1 FROM ambulance_assignments WHERE active_case_id=?", second));
        cases.unable(second, "Vehicle issue");
        assertFalse(db.exists("SELECT 1 FROM ambulance_assignments WHERE released_at IS NULL"));
        db.write(() -> {
            db.execute("UPDATE ambulances SET operational_status='AVAILABLE' WHERE ambulance_id IN (1,3)");
            queue.process();
        });
        assertEquals(1, db.one("SELECT ambulance_id FROM ambulance_assignments WHERE active_case_id=?", second)
                .id("ambulance_id"));
    }

    @Test @Order(4) void cancellation() throws Exception {
        user.login("user1@gmail.com", "bubt1234");
        assertThrows(IllegalArgumentException.class, () -> cases.cancel(second, "Not my case"));
        long mine = db.one("SELECT case_id FROM emergency_cases WHERE requester_user_id=21 AND case_status='AMBULANCE_ASSIGNED'")
                .id("case_id");
        cases.cancel(mine, "Test");
        assertFalse(db.exists("SELECT 1 FROM ambulance_assignments WHERE active_case_id=?", mine));
    }

    @Test @Order(5) void newUserAndVerification() throws Exception {
        user.logout();
        user.create("Demo","01911111111","demo@example.org","example123",Accounts.PUBLIC,"","");
        user.login("01911111111","example123");
        user.profile("Demo","01911111111","demo@example.org","SAVAR","Home","Gate","Contact","01922222222");
        db.execute("UPDATE ambulances SET operational_status='OUT_OF_SERVICE' WHERE operational_status='AVAILABLE'");
        cases.submit(request(false,"01911111111"));
        long id = db.one("SELECT case_id FROM emergency_cases WHERE requester_user_id=?",user.id()).id("case_id");
        user.login("biplob@gmail.com","bubt1234");
        cases.verify(id,4,"Verified demo");
        cases.report(id,"Example concern");
        assertTrue(db.exists("SELECT 1 FROM emergency_cases WHERE severity_level=4 AND case_id=?",id));
        var manager = new Management(db,user,queue);
        assertThrows(IllegalArgumentException.class, () -> manager.condition(3,"AVAILABLE","Test"));
        user.login("shaharia@gmail.com","bubt1234");
        manager.condition(3,"AVAILABLE","Ready");
        assertTrue(db.exists("SELECT 1 FROM ambulance_assignments WHERE active_case_id=?",id));
        assertTrue(db.exists("SELECT 1 FROM emergency_cases WHERE case_id=? AND destination_hospital_id IS NOT NULL",id));
        long report = db.one("SELECT misuse_id FROM misuse_records WHERE case_id=?",id).id("misuse_id");
        manager.review(report,"UNCONFIRMED","Reviewed");
        assertThrows(IllegalArgumentException.class, () -> manager.review(report,"SUSPEND_APP","Duplicate"));
    }

    @Test @Order(6) void blockedRoadsAndRollback() throws Exception {
        var graph = new Routes(db);
        assertNotNull(graph.shortest(1,14));
        assertThrows(IllegalArgumentException.class, () -> db.write(() -> {
            db.execute("UPDATE road_edges SET traffic_status='BLOCKED'");
            assertNull(new Routes(db).shortest(1,14));
            throw new IllegalArgumentException("Roll back the test changes");
        }));
        assertNotNull(new Routes(db).shortest(1,14));
    }

    @Test @Order(7) void concurrentSubmissions() throws Exception {
        user.login("user1@gmail.com","bubt1234");
        try (var other = new Database(server.getResolvedConfig());
             var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var secondUser = new Accounts(other);
            secondUser.login("user1@gmail.com","bubt1234");
            var otherCases = new Cases(other,secondUser,new Scheduler(other));
            var start = new java.util.concurrent.CountDownLatch(1);
            var left = pool.submit(() -> submitOnce(cases,start));
            var right = pool.submit(() -> submitOnce(otherCases,start));
            start.countDown();
            assertNotEquals(left.get(),right.get());
            assertEquals(1,db.one("""
                    SELECT COUNT(*) total FROM emergency_cases WHERE requester_user_id=21
                    AND case_status NOT IN ('COMPLETED','CANCELLED')
                    """).id("total"));
        }
    }

    private boolean submitOnce(Cases client, java.util.concurrent.CountDownLatch start) throws Exception {
        start.await();
        try {
            client.submit(request(false,"01700000021"));
            return true;
        } catch (IllegalArgumentException duplicate) {
            assertTrue(duplicate.getMessage().contains("already have"));
            return false;
        }
    }

    @Test @Order(8) void administration() throws Exception {
        user.login("shaharia@gmail.com","bubt1234");
        var manager = new Management(db,user,queue);
        manager.hospital(0,"Training hospital","SAVAR","Demo","1234","GENERAL",true);
        user.create("Crew","01911111112","training@example.org","testuser1",Accounts.CREW,"TEST-1","PARAMEDIC");
        long staff = db.one("SELECT personnel_id FROM ambulance_personnel WHERE employee_code='TEST-1'").id("personnel_id");
        manager.vehicle(0,"TEST-AMB","BASIC_LIFE_SUPPORT",5,staff,"Ready",true);
        assertTrue(db.exists("""
                SELECT 1 FROM ambulance_assignments a JOIN emergency_cases c USING(case_id)
                WHERE a.personnel_id=? AND a.released_at IS NULL AND c.requester_user_id=21
                """,staff));
        assertThrows(IllegalArgumentException.class, () -> manager.userStatus(user.id(),"DEACTIVATED"));
        user.login("training@example.org","testuser1");
        assertTrue(user.is(Accounts.CREW));
    }

    private void enter(TextField field) {
        field.requestFocus();
        field.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED,"","",KeyCode.ENTER,false,false,false,false));
    }

    private void registerCall(Dashboard app) throws Exception {
        var page = app.root.getCenter();
        page.applyCss();
        var values = java.util.List.of("Test caller","01711111112","Test patient","29",
                "Practice","Street","Market","Review test");
        int index = 0;
        for (var field : page.lookupAll(".text-field")) {
            ((TextField)field).setText(values.get(index++));
        }
        assertEquals(values.size(),index);
        for (var combo : page.lookupAll(".combo-box")) {
            ((ComboBox<?>)combo).getSelectionModel().select(1);
        }
        for (var box : page.lookupAll(".check-box")) ((CheckBox)box).fire();
        var patient = (TextField)page.lookupAll(".text-field").stream()
                .filter(n -> "Patient name".equals(n.getAccessibleText())).findFirst().orElseThrow();
        assertTrue(patient.getText().isEmpty());
        patient.setText("Test patient");
        var description = (TextField)page.lookupAll(".text-field").stream()
                .filter(n -> "Describe the situation".equals(n.getAccessibleText())).findFirst().orElseThrow();
        var landmark = (TextField)page.lookupAll(".text-field").stream()
                .filter(n -> "Landmark".equals(n.getAccessibleText())).findFirst().orElseThrow();
        description.clear();
        landmark.clear();
        ((Button)page.lookup(".primary")).fire();
        var warning = app.scene.lookup(".warning-overlay");
        String feedback = ((Label)warning.lookup(".normal")).getText();
        assertTrue(feedback.contains("Describe the situation") && feedback.contains("Landmark"));
        ((Button)warning.lookup(".primary")).fire();
        assertSame(description,app.scene.getFocusOwner());
        assertNull(app.scene.lookup(".warning-overlay"));
        description.setText("Practice");
        landmark.setText("Market");
        ((Button)page.lookup(".primary")).fire();
        assertTrue(db.exists("""
                SELECT 1 FROM emergency_cases WHERE caller_name='Test caller' AND source_type='PHONE'
                AND requested_for_other=1 AND patient_age=29 AND severity_level=5
                AND nearest_node_id IS NOT NULL AND destination_hospital_id IS NOT NULL
                AND suspicious_flagged=1 AND suspicious_flag_reason='Review test'
                """));
    }

    @Test @Order(9) void screens() throws Exception {
        var task = new java.util.concurrent.FutureTask<Void>(() -> {
            var scene = new javafx.scene.Scene(new javafx.scene.layout.StackPane(),1160,760);
            var app = new Dashboard(scene,db,queue);
            app.registration(false);
            app.login();
            db.execute("INSERT INTO user_preferences(user_id,theme_name,sidebar_collapsed) VALUES(4,'DEEP_OCEAN',1)");
            for (String login : new String[]{"user1","biplob","ambulance1","shaharia"}) {
                scene.getRoot().applyCss();
                var email = (TextField)scene.lookup(".text-field");
                var password = (PasswordField)scene.lookup(".password-field");
                email.setText(login + "@gmail.com");
                enter(email);
                assertSame(password,scene.getFocusOwner());
                password.setText("bubt1234");
                enter(password);
                assertSame(app.menu,app.root.getLeft());
                assertTrue(app.menu.isVisible() && app.menu.isManaged());
                assertFalse(app.pages.isEmpty());
                if (app.user.is(Accounts.ADMIN)) app.registration(true);
                for (String page : app.pages.keySet()) {
                    System.out.println("Checking " + page);
                    var link = app.menu.getChildren().stream().filter(n -> n instanceof Button b && page.equals(b.getText()))
                            .findFirst().orElseThrow();
                    ((Button)link).fire();
                    assertTrue(link.getStyleClass().contains("active"));
                    for (String theme : new String[]{"SOFT_TEAL","DEEP_OCEAN","SAGE_MIST"}) {
                        scene.getRoot().getStyleClass().setAll("root","workspace",theme);
                        scene.getRoot().applyCss();
                        scene.getRoot().layout();
                    }
                    if (page.equals("My requests")) {
                        var list = (javafx.scene.control.TableView<?>) scene.lookup(".table-view");
                        app.screens.detail((Database.Row)list.getItems().getFirst());
                    }
                    if (page.equals("Request ambulance")) {
                        var pageRoot = app.root.getCenter();
                        var patient = (TextField)pageRoot.lookupAll(".text-field").stream()
                                .filter(n -> "Patient name".equals(n.getAccessibleText())).findFirst().orElseThrow();
                        var other = (CheckBox)pageRoot.lookupAll(".check-box").stream()
                                .filter(n -> ((CheckBox)n).getText().equals("Requesting for another person"))
                                .findFirst().orElseThrow();
                        String name = patient.getText();
                        assertFalse(name.isBlank());
                        other.fire();
                        assertEquals("",patient.getText());
                        assertSame(patient,scene.getFocusOwner());
                        other.fire();
                        assertEquals(name,patient.getText());
                    }
                    if (page.equals("Register call")) registerCall(app);
                }
                app.login();
            }
            app.user.login("training@example.org","testuser1");
            app.home();
            for (String update : java.util.List.of("Accept call","En route","Arrived at scene",
                    "Patient picked up","Arrived at hospital","Complete mission")) {
                scene.getRoot().applyCss();
                var next = (Button)app.root.getCenter().lookup(".primary");
                assertEquals(update,next.getText());
                assertFalse(next.isDisabled());
                next.fire();
            }
            assertTrue(db.exists("""
                    SELECT 1 FROM ambulance_assignments JOIN ambulance_personnel USING(personnel_id)
                    WHERE employee_code='TEST-1' AND assignment_status='COMPLETED' AND released_at IS NOT NULL
                    """));
            app.login();
            return null;
        });
        javafx.application.Platform.startup(task);
        try {
            task.get(60, java.util.concurrent.TimeUnit.SECONDS);
        } finally {
            javafx.application.Platform.exit();
        }
    }
}

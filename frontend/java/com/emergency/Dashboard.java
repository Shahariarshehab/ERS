package com.emergency;

import javafx.animation.*;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.image.*;
import javafx.scene.layout.*;
import javafx.util.Duration;
import java.sql.SQLException;
import java.util.*;
import static com.emergency.Forms.*;
import static com.emergency.Accounts.*;

final class Dashboard {
    final Database db;
    final Scheduler scheduler;
    final Accounts user;
    final Cases cases;
    final Screens screens;
    final Admin admin;
    final Scene scene;
    final BorderPane root = new BorderPane();
    final VBox menu = new VBox(7);
    final Map<String, Action> pages = new LinkedHashMap<>();
    private final Label heading = label("", "title");
    private final Label identity = label("", "muted");
    private final Timeline refresh;
    private String theme = "SOFT_TEAL";
    private String current;
    private boolean viewingList;

    Dashboard(Scene scene, Database db, Scheduler scheduler) {
        this.scene = scene;
        this.db = db;
        this.scheduler = scheduler;
        user = new Accounts(db);
        cases = new Cases(db, user, scheduler);
        screens = new Screens(this);
        admin = new Admin(this);
        scene.setRoot(new StackPane(root));
        scene.getStylesheets().add(getClass().getResource("/ers.css").toExternalForm());
        refresh = new Timeline(new KeyFrame(Duration.seconds(12), event -> {
            if (!root.isDisabled() && viewingList && List.of("My requests","Active missions","Shared queue","Operations").contains(current)
                    && scene.getWindow() != null && scene.getWindow().isFocused()
                    && root.lookup(".table-view") instanceof TableView<?> table
                    && table.getSelectionModel().isEmpty() && !(scene.getFocusOwner() instanceof TextInputControl)
                    && (!(root.lookup(".text-field") instanceof TextField search) || search.getText().isEmpty())
                    && root.getCenter() instanceof ScrollPane pane && pane.getVvalue() == 0) {
                attempt(root, () -> show(current));
            }
        }));
        refresh.setCycleCount(Animation.INDEFINITE);
        login();
    }

    private void appearance() {
        scene.getRoot().getStyleClass().setAll("root", "workspace", theme);
    }

    private void saveAppearance() throws SQLException {
        appearance();
        if (user.id() != 0) db.execute("""
                INSERT INTO user_preferences(user_id,theme_name) VALUES(?,?)
                ON DUPLICATE KEY UPDATE theme_name=VALUES(theme_name)
                """, user.id(), theme);
    }

    private ComboBox<String> themes() {
        var combo = new ComboBox<String>();
        combo.getItems().addAll("Clinical light","Midnight command","Sage mist");
        var keys = List.of("SOFT_TEAL","DEEP_OCEAN","SAGE_MIST");
        combo.getSelectionModel().select(keys.indexOf(theme));
        combo.setOnAction(e -> attempt(combo, () -> {
            theme = keys.get(combo.getSelectionModel().getSelectedIndex());
            saveAppearance();
        }));
        return combo;
    }

    void login() {
        refresh.stop();
        user.logout();
        pages.clear();
        current = "";
        root.setLeft(null);
        root.setTop(null);
        appearance();
        var logo = new ImageView(new Image(getClass().getResourceAsStream("/images/app-icon-128.png")));
        logo.setFitWidth(64);
        logo.setPreserveRatio(true);
        var identifier = new TextField();
        identifier.setPromptText("Phone or email");
        var password = new PasswordField();
        password.setPromptText("Password");
        var signIn = primary("Sign in", () -> {
            user.login(identifier.getText(), password.getText());
            home();
        });
        identifier.setOnAction(event -> password.requestFocus());
        password.setOnAction(event -> signIn.fire());
        signIn.setMaxWidth(Double.MAX_VALUE);
        var panel = card(line(logo, space(), themes()), label("Emergency Response","title"),
                label("DHAKA    /    ACADEMIC SIMULATION","accent"),
                identifier, password, signIn, button("Create public account", () -> registration(false)),
                label("Classroom demonstration only. This program cannot request real assistance.", "muted"));
        panel.setMaxSize(442, Region.USE_PREF_SIZE);
        root.setCenter(new StackPane(panel));
        identifier.requestFocus();
    }

    void registration(boolean staff) {
        var form = new Forms();
        var name = form.text("Full name","");
        var phone = form.text("Mobile number","");
        var email = form.text("Email (optional)","");
        var password = form.password("Password • minimum 8 characters");
        var confirm = form.password("Confirm password");
        var role = staff ? form.choice("Role", ROLES.toArray(String[]::new)) : null;
        var employee = staff ? form.text("Crew employee code","") : null;
        var qualification = staff ? form.choice("Crew qualification","PARAMEDIC","BASIC_EMT","CRITICAL_CARE") : null;
        var box = form.finish("Create account", () -> {
            Database.check(password.getText().equals(confirm.getText()), "Passwords do not match.");
            user.create(name.getText(),phone.getText(),email.getText(),password.getText(),
                    staff ? role.getValue() : PUBLIC, staff ? employee.getText() : "", staff ? qualification.getValue() : "");
            if (staff) show("Users & staff");
            else login();
            message("Account created","The new user can now sign in.");
        });
        if (staff) content(box);
        else {
            box.getChildren().addFirst(label("Create public account","title"));
            box.getChildren().add(button("Back to sign in", this::login));
            box.setMaxSize(660, Region.USE_PREF_SIZE);
            root.setCenter(new StackPane(box));
        }
    }

    void home() throws Exception {
        var prefs = db.rows("SELECT * FROM user_preferences WHERE user_id=?",user.id());
        theme = prefs.isEmpty() ? "SOFT_TEAL" : prefs.getFirst().text("theme_name");
        appearance();
        pages.clear();
        switch (user.role()) {
            case PUBLIC -> {
                pages.put("My requests", screens::requests);
                pages.put("Request ambulance", screens::intake);
                pages.put("Profile & contacts", screens::profile);
            }
            case OPERATOR -> {
                pages.put("Shared queue", screens::requests);
                pages.put("Register call", screens::intake);
                pages.put("Call history", screens::calls);
            }
            case CREW -> {
                pages.put("Active missions", () -> screens.missions(false));
                pages.put("Mission history", () -> screens.missions(true));
                pages.put("My vehicles", admin::fleet);
            }
            case ADMIN -> {
                pages.put("Operations", admin::reports);
                pages.put("Users & staff", admin::users);
                pages.put("Ambulance fleet", admin::fleet);
                pages.put("Hospitals", admin::hospitals);
                pages.put("Risk & misuse", admin::risk);
                pages.put("Activity log", admin::audit);
                pages.put("Road network", admin::roads);
            }
            default -> throw new IllegalStateException("Unknown role");
        }
        menu.getChildren().setAll(label("ERS   +","brand"), label("DHAKA   /   999","railtext"), new Separator());
        menu.setPrefWidth(220);
        menu.getStyleClass().setAll("rail");
        for (String item : pages.keySet()) {
            var link = button(item, () -> show(item));
            link.setMaxWidth(Double.MAX_VALUE);
            link.getStyleClass().add("nav");
            menu.getChildren().add(link);
        }
        var filler = new Region();
        VBox.setVgrow(filler,Priority.ALWAYS);
        menu.getChildren().addAll(filler,label(pretty(user.role()),"railtext"), label("Academic simulation","railtext"));
        root.setLeft(menu);
        var top = line(heading,space(),identity,themes(),button("Sign out",this::login));
        top.setPadding(new Insets(18,24,14,24));
        root.setTop(top);
        show(pages.keySet().iterator().next());
        refresh.play();
    }

    void show(String page) throws Exception {
        try {
            user.require(user.role());
        } catch (IllegalArgumentException denied) {
            login();
            throw denied;
        }
        current = page;
        identity.setText(user.name());
        heading.setText(page);
        for (Node node : menu.getChildren()) {
            if (node instanceof Button btn) {
                btn.getStyleClass().remove("active");
                if (btn.getText().equals(page)) btn.getStyleClass().add("active");
            }
        }
        pages.get(page).run();
        viewingList = true;
    }

    void reload() throws Exception { show(current); }

    void content(Node... nodes) {
        viewingList = false;
        var body = new VBox(16,nodes);
        body.setPadding(new Insets(8,24,24,24));
        root.setCenter(scroll(body));
    }

    void editor(String title, Node form) {
        heading.setText(title);
        content(form,button("Back",this::reload));
    }
}

package com.emergency;

import com.emergency.Database.Row;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;

final class Forms {
    interface Action { void run() throws Exception; }
    private final GridPane grid = new GridPane();
    private int cells;

    Forms() {
        grid.setHgap(20);
        grid.setVgap(14);
        for (int i=0; i<2; i++) {
            var col = new ColumnConstraints();
            col.setPercentWidth(50);
            grid.getColumnConstraints().add(col);
        }
    }

    static Label label(String value, String style) {
        Label label = new Label(value);
        label.getStyleClass().add(style);
        label.setWrapText(true);
        return label;
    }

    static Button button(String title, Action action) {
        var button = new Button(title);
        button.setOnAction(e -> attempt(button, action));
        return button;
    }

    static Button primary(String title, Action action) {
        var button = button(title, action);
        button.getStyleClass().add("primary");
        return button;
    }

    static void attempt(Node source, Action action) {
        try {
            action.run();
        } catch (Exception error) {
            if (!(error instanceof IllegalArgumentException)) error.printStackTrace();
            String reason = error instanceof java.sql.SQLException
                    ? "Check for duplicate values or missing fields and try again." : error.getMessage();
            warning(source, "Check your details", reason, "Go back");
        }
    }

    static void warning(Node focus, String title, String reason, String action) {
        var layers = (StackPane) focus.getScene().getRoot();
        var page = layers.getChildren().getFirst();
        if (page.isDisabled()) return;
        var badge = label("!", "warning-badge");
        var back = new Button(action);
        back.getStyleClass().add("primary");
        back.setDefaultButton(true);
        back.setCancelButton(true);
        var panel = card(line(badge, label(title,"warning-title")), label(reason,"normal"), line(space(),back));
        panel.setMaxSize(410,Region.USE_PREF_SIZE);
        back.setAccessibleHelp(title + ". " + reason);
        var overlay = new StackPane(panel);
        overlay.getStyleClass().add("warning-overlay");
        back.setOnAction(event -> {
            layers.getChildren().remove(overlay);
            page.setDisable(false);
            focus.requestFocus();
        });
        page.setDisable(true);
        layers.getChildren().add(overlay);
        back.requestFocus();
    }

    boolean complete(Control... fields) {
        List<String> missing = new ArrayList<>();
        Control first = null;
        for (Control field : fields) {
            boolean empty = field instanceof TextField text ? text.getText().isBlank()
                    : ((ComboBox<?>)field).getValue() == null;
            if (empty) {
                if (first == null) first = field;
                missing.add(field.getAccessibleText());
            }
        }
        if (first == null) return true;
        warning(first, "Missing required details",
                "Complete these fields before submitting.\n\n•  " + String.join("\n•  ", missing), "Review fields");
        return false;
    }

    static void message(String title, String text) {
        var alert = new Alert(Alert.AlertType.INFORMATION, text, ButtonType.OK);
        alert.setHeaderText(title);
        alert.showAndWait();
    }

    static HBox line(Node... items) {
        HBox row = new HBox(10, items);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    static Region space() {
        var spring = new Region();
        HBox.setHgrow(spring, Priority.ALWAYS);
        return spring;
    }

    static VBox card(Node... items) {
        var box = new VBox(14, items);
        box.getStyleClass().add("card");
        return box;
    }

    static ScrollPane scroll(Node node) {
        var pane = new ScrollPane(node);
        pane.setFitToWidth(true);
        pane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        return pane;
    }

    private void field(String title, Control input) {
        input.setAccessibleText(title);
        input.setMaxWidth(Double.MAX_VALUE);
        grid.add(new VBox(5, label(title,"caption"), input), cells % 2, cells / 2);
        cells++;
    }

    TextField text(String title, String value) {
        var input = new TextField(value);
        field(title, input);
        return input;
    }

    PasswordField password(String title) {
        var input = new PasswordField();
        field(title, input);
        return input;
    }

    CheckBox toggle(String title) {
        var check = new CheckBox(title);
        grid.add(check, cells % 2, cells / 2);
        cells++;
        return check;
    }

    ComboBox<String> choice(String title, String... options) {
        var combo = new ComboBox<String>();
        combo.setConverter(new javafx.util.StringConverter<>() {
            public String toString(String value) { return value == null ? "" : pretty(value); }
            public String fromString(String value) { return value; }
        });
        combo.getItems().addAll(options);
        combo.getSelectionModel().selectFirst();
        field(title, combo);
        return combo;
    }

    record Option(Long id, String name) {
        public String toString() { return name; }
    }

    ComboBox<Option> select(String title, List<Row> rows, Object current, boolean optional) {
        var combo = new ComboBox<Option>();
        if (optional) combo.getItems().add(new Option(null, "None"));
        for (Row row : rows) {
            var item = new Option(row.id("id"), row.text("name"));
            combo.getItems().add(item);
            if (item.id().toString().equals(String.valueOf(current))) combo.setValue(item);
        }
        if (combo.getValue() == null) combo.getSelectionModel().selectFirst();
        field(title, combo);
        return combo;
    }

    VBox finish(String title, Action save) {
        return card(grid, primary(title, save));
    }

    static String pretty(String raw) {
        String s = raw.replace('_',' ').toLowerCase(Locale.ROOT);
        return s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    static TableView<Row> table(List<Row> rows, String... columns) {
        TableView<Row> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(label("No records yet", "muted"));
        table.setPrefHeight(300);
        table.setMinHeight(166);
        for (String key : columns) {
            var col = new TableColumn<Row, String>(pretty(key));
            col.setCellValueFactory(cell -> {
                String value = cell.getValue().text(key);
                if (value.equals("AMBULANCE_ASSIGNED")) value = "Assigned";
                else if (value.matches("[A-Z]+(_[A-Z]+)*")) value = pretty(value);
                return new SimpleStringProperty(value);
            });
            int width = switch (key) {
                case "code","case_code" -> 156;
                case "created_at","assigned_at","changed_at" -> 180;
                case "priority","minutes","km" -> 76;
                case "source_type","vehicle" -> 100;
                default -> 136;
            };
            col.setMinWidth(Math.min(90,width));
            col.setPrefWidth(width);
            if (key.equals("priority") || key.equals("minutes")) col.setMaxWidth(80);
            col.setCellFactory(c -> new TableCell<>() {
                protected void updateItem(String value, boolean empty) {
                    super.updateItem(value, empty);
                    setText(empty ? null : value);
                    setTooltip(empty ? null : new Tooltip(value));
                }
            });
            table.getColumns().add(col);
        }
        table.getItems().setAll(rows);
        return table;
    }

    static Row selected(TableView<Row> table) {
        Row row = table.getSelectionModel().getSelectedItem();
        Database.check(row != null, "Select a row first.");
        return row;
    }

    static Button action(String title, TableView<Row> table, RowAction handler) {
        var btn = button(title, () -> handler.run(selected(table)));
        btn.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        return btn;
    }

    interface RowAction { void run(Row row) throws Exception; }

    static VBox searchable(TableView<Row> table) {
        var input = new TextField();
        input.setPromptText("Search records");
        var all = new ArrayList<>(table.getItems());
        input.textProperty().addListener((obs, old, value) -> table.getItems().setAll(
                all.stream().filter(row -> row.values().toString().toLowerCase(Locale.ROOT)
                        .contains(value.toLowerCase(Locale.ROOT))).toList()));
        return new VBox(10, input, table);
    }
}

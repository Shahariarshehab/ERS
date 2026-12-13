package com.emergency;

import com.emergency.config.*;
import javafx.application.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

public class EmergencyApp extends Application {
    private EmbeddedDatabaseManager server;
    private Database db;

    public void start(Stage window) {
        var root = new StackPane(new Label("Opening the control center…"));
        var scene = new Scene(root, 1160, 760);
        window.setTitle("ERS   •   Emergency Response System   /   Academic simulation");
        window.getIcons().add(new Image(getClass().getResourceAsStream("/images/app-icon-128.png")));
        window.setMinWidth(880);
        window.setMinHeight(630);
        window.setScene(scene);
        window.show();
        Thread.startVirtualThread(() -> {
            try {
                server = EmbeddedDatabaseManager.startIfNeeded(DatabaseConfig.load());
                db = new Database(server.getResolvedConfig());
                var scheduler = new Scheduler(db);
                Platform.runLater(() -> new Dashboard(scene, db, scheduler));
            } catch (Exception e) {
                e.printStackTrace();
                Platform.runLater(() -> root.getChildren().setAll(new Label("Cannot start ERS: " + e.getMessage())));
            }
        });
    }

    public void stop() throws Exception {
        try {
            if (db != null) db.close();
        } finally {
            if (server != null) server.close();
        }
    }
}

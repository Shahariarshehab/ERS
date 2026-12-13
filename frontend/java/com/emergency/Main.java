package com.emergency;

import javafx.application.Application;

/**
 * Primary desktop entry point (works from both VS Code classpath launch and Maven javafx:run).
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        Application.launch(EmergencyApp.class, args);
    }
}

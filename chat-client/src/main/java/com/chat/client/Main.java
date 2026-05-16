package com.chat.client;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;

public class Main extends Application {

    private static Stage primaryStage;

    @Override
    public void start(Stage stage) throws IOException {
        primaryStage = stage;
        
        // Ensure network client connects on startup
        boolean connected = NetworkClient.getInstance().connect("localhost", 8080);
        if (!connected) {
            System.err.println("Could not connect to server at localhost:8080");
        }

        switchScene("/views/login.fxml", "Chat App - Login");
        primaryStage.show();
    }

    public static void setRoot(String fxml, String title) throws IOException {
        switchScene(fxml, title);
    }
    
    private static void switchScene(String fxml, String title) throws IOException {
        FXMLLoader loader = new FXMLLoader(Main.class.getResource(fxml));
        Parent root = loader.load();
        Scene scene = new Scene(root, 900, 650);
        primaryStage.setTitle(title);
        primaryStage.setScene(scene);
    }

    public static Stage getStage() {
        return primaryStage;
    }

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void stop() {
        NetworkClient.getInstance().disconnect();
    }
}

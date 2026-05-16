package com.chat.client.controllers;

import com.chat.client.Main;
import com.chat.client.NetworkClient;
import com.chat.client.model.MessagePayload;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;

import java.io.IOException;

public class LoginController {

    @FXML private TextField emailField;
    @FXML private TextField usernameField;
    @FXML private PasswordField passwordField;
    @FXML private Label messageLabel;
    @FXML private ToggleGroup profileToggle;

    @FXML
    public void initialize() {
        NetworkClient.getInstance().setMessageListener(this::onMessageReceived);
    }

    @FXML
    private void handleLogin() {
        String username = usernameField.getText().trim();
        String password = passwordField.getText();
        if (username.isEmpty() || password.isEmpty()) {
            messageLabel.setText("Please enter username/email and password.");
            return;
        }
        NetworkClient.getInstance().sendPayload(
            new MessagePayload("LOGIN", username, "Server", username + "::" + password));
    }

    @FXML
    private void handleSignup() {
        String email = emailField.getText().trim();
        String username = usernameField.getText().trim();
        String password = passwordField.getText();
        if (email.isEmpty() || username.isEmpty() || password.isEmpty()) {
            messageLabel.setText("Fill in all fields to sign up.");
            return;
        }
        String profileType = "PUBLIC";
        if (profileToggle != null && profileToggle.getSelectedToggle() != null) {
            profileType = (String) profileToggle.getSelectedToggle().getUserData();
        }
        String content = username + "::" + password + "::" + email + "::" + profileType;
        NetworkClient.getInstance().sendPayload(
            new MessagePayload("SIGNUP", username, "Server", content));
    }

    private void onMessageReceived(MessagePayload payload) {
        Platform.runLater(() -> {
            switch (payload.getType()) {
                case "AUTH_SUCCESS":
                    try {
                        SessionContext.setUsername(payload.getReceiver());
                        SessionContext.setProfileType(payload.getProfileType());
                        SessionContext.setAbout(payload.getAbout());
                        SessionContext.setFriendKey(payload.getFriendKey());
                        Main.setRoot("/views/chat.fxml", "ChatApp — " + payload.getReceiver());
                    } catch (IOException e) { e.printStackTrace(); }
                    break;
                case "ERROR":
                    messageLabel.setStyle("-fx-text-fill: #ef4444;");
                    messageLabel.setText(payload.getContent());
                    break;
                case "SUCCESS":
                    messageLabel.setStyle("-fx-text-fill: #10b981;");
                    messageLabel.setText(payload.getContent());
                    break;
            }
        });
    }
}

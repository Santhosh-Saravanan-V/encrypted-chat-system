package com.chat.client.controllers;

import com.chat.client.Main;
import com.chat.client.NetworkClient;
import com.chat.client.crypto.CryptoUtil;
import com.chat.client.model.MessagePayload;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.security.KeyPair;
import java.security.PublicKey;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public class ChatController {

    @FXML private ListView<String> usersListView;
    @FXML private ListView<String> groupsListView;
    @FXML private ListView<MessagePayload> chatListView;
    @FXML private TextField messageInput;
    @FXML private Label chatHeaderLabel;
    @FXML private Label typingIndicatorLabel;
    @FXML private TextField searchUserInput;
    @FXML private TextField chatSearchInput;
    @FXML private Label currentUserLabel;
    @FXML private Label profileBadgeLabel;
    @FXML private HBox replyPreviewBar;
    @FXML private Label replyPreviewLabel;

    private String currentChatUser = null;
    private boolean isGroupChat = false;
    private long lastTypingTime = 0;
    private String myUsername;
    private final Map<String, Integer> unreadCounts = new HashMap<>();
    private MessagePayload replyingTo = null;

    @FXML
    public void initialize() {
        myUsername = SessionContext.getUsername();

        if (currentUserLabel != null) currentUserLabel.setText(myUsername != null ? myUsername : "...");
        if (profileBadgeLabel != null) {
            String pt = SessionContext.getProfileType();
            profileBadgeLabel.setText("PRIVATE".equals(pt) ? "🔒 Private" : "🌐 Public");
        }

        // Generate RSA key pair
        try {
            KeyPair kp = CryptoUtil.generateKeyPair();
            SessionContext.setKeyPair(kp);
            NetworkClient.getInstance().sendPayload(
                new MessagePayload("PUBLIC_KEY", myUsername, "Server", CryptoUtil.publicKeyToBase64(kp.getPublic())));
        } catch (Exception e) { System.err.println("Key gen failed: " + e.getMessage()); }

        NetworkClient.getInstance().setMessageListener(this::onMessageReceived);

        usersListView.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> {
            if (n != null) {
                String clean = n.replaceAll(" \\(\\d+\\)$", "").replaceAll(" ●$", "");
                if (!clean.equals(currentChatUser)) switchToPrivateChat(clean);
            }
        });

        groupsListView.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> {
            if (n != null && !n.equals(currentChatUser)) {
                currentChatUser = n;
                isGroupChat = true;
                chatHeaderLabel.setText("🏠 " + n);
                chatListView.getItems().clear();
                usersListView.getSelectionModel().clearSelection();
                NetworkClient.getInstance().sendPayload(new MessagePayload("GROUP_HISTORY", myUsername, n, ""));
            }
        });

        chatListView.setCellFactory(p -> new ChatBubbleCell());
        messageInput.setOnAction(e -> handleSendMessage());

        // Typing indicator
        messageInput.textProperty().addListener((obs, o, n) -> {
            if (currentChatUser != null && !n.equals(o)) {
                long now = System.currentTimeMillis();
                if (now - lastTypingTime > 2000) {
                    NetworkClient.getInstance().sendPayload(new MessagePayload("TYPING", myUsername, currentChatUser, "true"));
                    lastTypingTime = now;
                }
            }
        });

        // In-chat message search
        if (chatSearchInput != null) {
            chatSearchInput.textProperty().addListener((obs, o, n) -> filterChatMessages(n));
        }
    }

    // ── Navigation ───────────────────────────────────────────────────────

    public void switchToPrivateChat(String username) {
        if (username == null || username.equals(myUsername)) return;
        currentChatUser = username;
        isGroupChat = false;
        chatHeaderLabel.setText("🔒 " + username);
        chatListView.getItems().clear();
        groupsListView.getSelectionModel().clearSelection();
        unreadCounts.remove(username);
        refreshUserListBadges();
        fetchPublicKeyAsync(username);
        NetworkClient.getInstance().sendPayload(new MessagePayload("HISTORY", myUsername, username, ""));
    }

    private void fetchPublicKeyAsync(String user) {
        if (SessionContext.getCachedPublicKey(user) != null) return;
        NetworkClient.getInstance().sendPayload(new MessagePayload("GET_PUBLIC_KEY", myUsername, "Server", user));
    }

    // ── Search ───────────────────────────────────────────────────────────

    @FXML private void handleSearchUser() {
        String q = searchUserInput != null ? searchUserInput.getText().trim() : "";
        if (!q.isEmpty()) {
            NetworkClient.getInstance().sendPayload(new MessagePayload("SEARCH_USER", myUsername, "Server", q));
            searchUserInput.clear();
        }
    }

    private void filterChatMessages(String query) {
        // Simple visual filter — highlight matching messages
        // For now, just scroll to first match
        if (query == null || query.isEmpty()) return;
        for (int i = 0; i < chatListView.getItems().size(); i++) {
            MessagePayload msg = chatListView.getItems().get(i);
            if (msg.getContent() != null && msg.getContent().toLowerCase().contains(query.toLowerCase())) {
                chatListView.scrollTo(i);
                chatListView.getSelectionModel().select(i);
                break;
            }
        }
    }

    // ── Send message ─────────────────────────────────────────────────────

    @FXML private void handleSendMessage() {
        String content = messageInput.getText().trim();
        if (content.isEmpty() || currentChatUser == null) return;
        String now = LocalTime.now().format(DateTimeFormatter.ofPattern("hh:mm a"));
        String type = isGroupChat ? "GROUP_CHAT" : "CHAT";

        MessagePayload message = new MessagePayload(type, myUsername, currentChatUser, content);
        message.setTimestamp(now);
        message.setPlaintextContent(content);

        // Reply context
        if (replyingTo != null) {
            message.setReplyToSender(replyingTo.getSender());
            message.setReplyToContent(replyingTo.getContent() != null && replyingTo.getContent().length() > 50
                ? replyingTo.getContent().substring(0, 50) + "..." : replyingTo.getContent());
        }

        // E2E encrypt for private chats
        if (!isGroupChat) {
            PublicKey recipientKey = SessionContext.getCachedPublicKey(currentChatUser);
            if (recipientKey != null) {
                try { message.setContent(CryptoUtil.hybridEncrypt(content, recipientKey)); } catch (Exception e) {
                    message.setContent(content); // fallback to plaintext
                }
            }
        }

        NetworkClient.getInstance().sendPayload(message);

        // Show plaintext locally
        MessagePayload local = new MessagePayload(type, myUsername, currentChatUser, content);
        local.setTimestamp(now + " ✓");
        if (replyingTo != null) {
            local.setReplyToSender(replyingTo.getSender());
            local.setReplyToContent(message.getReplyToContent());
        }
        chatListView.getItems().add(local);
        chatListView.scrollTo(chatListView.getItems().size() - 1);
        messageInput.clear();
        cancelReply();
    }

    // ── Reply ────────────────────────────────────────────────────────────

    private void setReplyTarget(MessagePayload msg) {
        replyingTo = msg;
        if (replyPreviewBar != null) {
            replyPreviewBar.setVisible(true);
            replyPreviewBar.setManaged(true);
            String preview = (msg.getSender() != null ? msg.getSender() + ": " : "")
                + (msg.getContent() != null ? (msg.getContent().length() > 60 ? msg.getContent().substring(0, 60) + "..." : msg.getContent()) : "");
            replyPreviewLabel.setText(preview);
        }
        messageInput.requestFocus();
    }

    @FXML private void handleCancelReply() { cancelReply(); }

    private void cancelReply() {
        replyingTo = null;
        if (replyPreviewBar != null) {
            replyPreviewBar.setVisible(false);
            replyPreviewBar.setManaged(false);
        }
    }

    // ── Emoji ────────────────────────────────────────────────────────────

    @FXML private void handleEmoji1() { insertEmoji("😊"); }
    @FXML private void handleEmoji2() { insertEmoji("😂"); }
    @FXML private void handleEmoji3() { insertEmoji("❤️"); }
    @FXML private void handleEmoji4() { insertEmoji("👍"); }
    @FXML private void handleEmoji5() { insertEmoji("🔥"); }
    @FXML private void handleEmoji6() { insertEmoji("😢"); }
    @FXML private void handleEmoji7() { insertEmoji("🎉"); }
    @FXML private void handleEmoji8() { insertEmoji("😎"); }

    private void insertEmoji(String e) {
        if (messageInput != null) {
            messageInput.setText(messageInput.getText() + e);
            messageInput.requestFocus();
            messageInput.positionCaret(messageInput.getText().length());
        }
    }

    // ── File attach ──────────────────────────────────────────────────────

    @FXML private void handleAttachFile() {
        if (currentChatUser == null) { showAlert("Select a conversation first."); return; }
        FileChooser fc = new FileChooser();
        fc.setTitle("Attach File");
        fc.getExtensionFilters().addAll(
            new FileChooser.ExtensionFilter("Images", "*.png", "*.jpg", "*.jpeg", "*.gif"),
            new FileChooser.ExtensionFilter("Documents", "*.pdf", "*.txt", "*.doc", "*.docx"),
            new FileChooser.ExtensionFilter("All", "*.*"));
        File file = fc.showOpenDialog(Main.getStage());
        if (file != null) {
            if (file.length() > 2 * 1024 * 1024) { showAlert("Max 2 MB."); return; }
            try {
                String b64 = Base64.getEncoder().encodeToString(Files.readAllBytes(file.toPath()));
                String type = isGroupChat ? "GROUP_CHAT" : "CHAT";
                String now = LocalTime.now().format(DateTimeFormatter.ofPattern("hh:mm a"));
                MessagePayload msg = new MessagePayload(type, myUsername, currentChatUser, "📎 " + file.getName(), file.getName(), b64);
                msg.setTimestamp(now);
                msg.setPlaintextContent("📎 " + file.getName());
                NetworkClient.getInstance().sendPayload(msg);
                MessagePayload local = new MessagePayload(type, myUsername, currentChatUser, "📎 " + file.getName(), file.getName(), b64);
                local.setTimestamp(now + " ✓");
                chatListView.getItems().add(local);
                chatListView.scrollTo(chatListView.getItems().size() - 1);
            } catch (IOException e) { showAlert("Error: " + e.getMessage()); }
        }
    }

    // ── Groups ───────────────────────────────────────────────────────────

    @FXML private void handleCreateGroup() {
        TextInputDialog d = new TextInputDialog();
        d.setTitle("Create Group"); d.setHeaderText("New group"); d.setContentText("Name:");
        d.showAndWait().ifPresent(name -> {
            if (!name.trim().isEmpty())
                NetworkClient.getInstance().sendPayload(new MessagePayload("CREATE_GROUP", myUsername, "Server", name.trim()));
        });
    }

    // ── Add Friend (for private profiles) ────────────────────────────────

    @FXML private void handleAddFriend() {
        Dialog<String[]> dialog = new Dialog<>();
        dialog.setTitle("Add Friend");
        dialog.setHeaderText("Enter username and friend key");
        ButtonType addBtn = new ButtonType("Add", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(addBtn, ButtonType.CANCEL);

        TextField userField = new TextField(); userField.setPromptText("Username");
        TextField keyField = new TextField(); keyField.setPromptText("Friend Key (for private profiles)");
        VBox vb = new VBox(10, new Label("Username:"), userField, new Label("Friend Key:"), keyField);
        vb.setPadding(new Insets(20));
        dialog.getDialogPane().setContent(vb);
        dialog.setResultConverter(btn -> {
            if (btn == addBtn) return new String[]{userField.getText().trim(), keyField.getText().trim()};
            return null;
        });
        Optional<String[]> result = dialog.showAndWait();
        result.ifPresent(r -> {
            if (!r[0].isEmpty()) {
                String content = r[0] + "::" + (r[1].isEmpty() ? "NONE" : r[1]);
                NetworkClient.getInstance().sendPayload(new MessagePayload("ADD_FRIEND", myUsername, "Server", content));
            }
        });
    }

    // ── Settings ─────────────────────────────────────────────────────────

    @FXML private void handleSettings() {
        Dialog<String> d = new Dialog<>();
        d.setTitle("Settings");
        d.setHeaderText("Profile Settings");
        ButtonType saveBtn = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(saveBtn, ButtonType.CANCEL);

        TextField aboutField = new TextField(SessionContext.getAbout());
        aboutField.setPromptText("About / Status");
        VBox vb = new VBox(10);
        vb.setPadding(new Insets(20));
        vb.getChildren().addAll(
            new Label("About:"), aboutField,
            new Label("Profile: " + ("PRIVATE".equals(SessionContext.getProfileType()) ? "🔒 Private" : "🌐 Public"))
        );
        if (SessionContext.getFriendKey() != null) {
            vb.getChildren().add(new Label("Your Friend Key: " + SessionContext.getFriendKey()));
        }
        d.getDialogPane().setContent(vb);
        d.setResultConverter(btn -> btn == saveBtn ? aboutField.getText() : null);
        d.showAndWait().ifPresent(about -> {
            if (about != null && !about.isEmpty()) {
                SessionContext.setAbout(about);
                NetworkClient.getInstance().sendPayload(new MessagePayload("UPDATE_STATUS", myUsername, "Server", about));
            }
        });
    }

    // ── Logout ───────────────────────────────────────────────────────────

    @FXML private void handleLogout() {
        NetworkClient.getInstance().sendPayload(new MessagePayload("LOGOUT", myUsername, "Server", ""));
        SessionContext.clearSession();
        try { Main.setRoot("/views/login.fxml", "ChatApp — Login"); } catch (IOException e) { e.printStackTrace(); }
    }

    // ── Message handler ──────────────────────────────────────────────────

    private void onMessageReceived(MessagePayload payload) {
        Platform.runLater(() -> {
            if (payload == null || payload.getType() == null) return;
            switch (payload.getType()) {
                case "ONLINE_USERS": updateOnlineUsers(payload.getContent()); break;
                case "GROUPS_LIST": updateGroupsList(payload.getContent()); break;
                case "PUBLIC_KEY_RESPONSE": handleKeyResponse(payload); break;
                case "CHAT": handleIncomingChat(payload); break;
                case "GROUP_CHAT": handleIncomingGroupChat(payload); break;
                case "HISTORY": case "GROUP_HISTORY":
                    chatListView.getItems().add(payload);
                    chatListView.scrollTo(chatListView.getItems().size() - 1);
                    break;
                case "SEARCH_RESULT": handleSearchResult(payload); break;
                case "TYPING":
                    if (payload.getSender() != null && payload.getSender().equals(currentChatUser)) {
                        typingIndicatorLabel.setVisible(true);
                        new java.util.Timer().schedule(new java.util.TimerTask() {
                            @Override public void run() { Platform.runLater(() -> typingIndicatorLabel.setVisible(false)); }
                        }, 3000);
                    }
                    break;
                case "DELETE_MSG":
                    // Remove deleted message from view
                    chatListView.getItems().removeIf(m ->
                        m.getTimestamp() != null && m.getTimestamp().equals(payload.getTimestamp())
                        && m.getSender() != null && m.getSender().equals(payload.getSender()));
                    break;
                case "ERROR":
                    showAlert(payload.getContent());
                    break;
                case "SUCCESS":
                    System.out.println("✅ " + payload.getContent());
                    break;
            }
        });
    }

    private void handleKeyResponse(MessagePayload p) {
        if (p.getContent() != null && !p.getContent().isEmpty()) {
            try {
                SessionContext.cachePublicKey(p.getSender(), CryptoUtil.base64ToPublicKey(p.getContent()));
            } catch (Exception e) { /* ignore */ }
        }
    }

    private void handleIncomingChat(MessagePayload p) {
        String display = p.getContent();
        if (CryptoUtil.isEncrypted(display)) {
            try { display = CryptoUtil.hybridDecrypt(display, SessionContext.getKeyPair().getPrivate()); }
            catch (Exception e) { display = p.getPlaintextContent() != null ? p.getPlaintextContent() : display; }
        }
        String now = LocalTime.now().format(DateTimeFormatter.ofPattern("hh:mm a"));
        MessagePayload d = new MessagePayload("CHAT", p.getSender(), p.getReceiver(), display, p.getFileName(), p.getFileData());
        d.setTimestamp(now + " ✓✓");
        d.setReplyToSender(p.getReplyToSender());
        d.setReplyToContent(p.getReplyToContent());

        if (currentChatUser != null && !isGroupChat && currentChatUser.equals(p.getSender())) {
            chatListView.getItems().add(d);
            chatListView.scrollTo(chatListView.getItems().size() - 1);
        } else {
            unreadCounts.merge(p.getSender(), 1, Integer::sum);
            refreshUserListBadges();
        }
    }

    private void handleIncomingGroupChat(MessagePayload p) {
        String display = p.getContent();
        if (CryptoUtil.isEncrypted(display)) {
            try { display = CryptoUtil.hybridDecrypt(display, SessionContext.getKeyPair().getPrivate()); }
            catch (Exception e) { display = p.getPlaintextContent() != null ? p.getPlaintextContent() : display; }
        }
        MessagePayload d = new MessagePayload("GROUP_CHAT", p.getSender(), p.getReceiver(), display, p.getFileName(), p.getFileData());
        d.setTimestamp(p.getTimestamp());
        d.setReplyToSender(p.getReplyToSender());
        d.setReplyToContent(p.getReplyToContent());

        if (currentChatUser != null && isGroupChat && currentChatUser.equals(p.getReceiver())) {
            chatListView.getItems().add(d);
            chatListView.scrollTo(chatListView.getItems().size() - 1);
        }
    }

    private void handleSearchResult(MessagePayload p) {
        String user = p.getContent();
        String profile = p.getProfileType();
        String about = p.getAbout();
        Alert a = new Alert(Alert.AlertType.INFORMATION);
        a.setTitle("User Found");
        a.setHeaderText(user + ("PRIVATE".equals(profile) ? " 🔒" : " 🌐"));
        a.setContentText(about + "\n\nClick OK to open chat.");
        a.showAndWait().ifPresent(r -> switchToPrivateChat(user));
    }

    // ── User list ────────────────────────────────────────────────────────

    private void updateOnlineUsers(String list) {
        usersListView.getItems().clear();
        if (list != null && !list.isEmpty()) {
            for (String u : list.split(",")) {
                if (!u.equals(myUsername)) {
                    Integer c = unreadCounts.get(u);
                    String display = u + " ●";
                    if (c != null && c > 0) display = u + " (" + c + ")";
                    usersListView.getItems().add(display);
                }
            }
        }
    }

    private void refreshUserListBadges() {
        for (int i = 0; i < usersListView.getItems().size(); i++) {
            String raw = usersListView.getItems().get(i).replaceAll(" \\(\\d+\\)$", "").replaceAll(" ●$", "");
            Integer c = unreadCounts.get(raw);
            usersListView.getItems().set(i, c != null && c > 0 ? raw + " (" + c + ")" : raw + " ●");
        }
    }

    private void updateGroupsList(String list) {
        groupsListView.getItems().clear();
        if (list != null && !list.isEmpty())
            for (String g : list.split(",")) groupsListView.getItems().add(g);
    }

    private void showAlert(String msg) {
        Alert a = new Alert(Alert.AlertType.WARNING);
        a.setTitle("ChatApp"); a.setHeaderText(null); a.setContentText(msg);
        a.showAndWait();
    }

    // ── Chat bubble ──────────────────────────────────────────────────────

    private class ChatBubbleCell extends ListCell<MessagePayload> {
        @Override
        protected void updateItem(MessagePayload item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setGraphic(null); setText(null);
                setStyle("-fx-background-color: transparent;");
                setOnMouseClicked(null); setContextMenu(null);
                return;
            }

            boolean isMine = myUsername != null && myUsername.equals(item.getSender());
            boolean isDeleted = item.isDeleted();

            VBox bubble = new VBox(2);
            bubble.setPadding(new Insets(8, 12, 6, 12));
            bubble.setMaxWidth(400);

            // Reply quote
            if (item.getReplyToSender() != null && !item.getReplyToSender().isEmpty()) {
                Label quote = new Label("↩ " + item.getReplyToSender() + ": " +
                    (item.getReplyToContent() != null ? item.getReplyToContent() : ""));
                quote.setWrapText(true);
                quote.setMaxWidth(360);
                quote.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px; -fx-font-style: italic; "
                    + "-fx-background-color: rgba(255,255,255,0.03); -fx-padding: 4 8; -fx-background-radius: 4;");
                bubble.getChildren().add(quote);
            }

            // Sender name
            if (!isMine && item.getSender() != null) {
                Label sender = new Label(item.getSender());
                sender.setStyle("-fx-text-fill: #0d9488; -fx-font-size: 11px; -fx-font-weight: bold;");
                bubble.getChildren().add(sender);
            }

            // Content
            if (item.getContent() != null && !item.getContent().isEmpty()) {
                Label content = new Label(isDeleted ? "🚫 This message was deleted" : item.getContent());
                content.setWrapText(true);
                content.setMaxWidth(370);
                content.setStyle("-fx-text-fill: " + (isDeleted ? "#64748b" : "#e2e8f0") + "; -fx-font-size: 13px;"
                    + (isDeleted ? " -fx-font-style: italic;" : ""));
                bubble.getChildren().add(content);
            }

            // Attachment
            if (!isDeleted && item.getFileName() != null && !item.getFileName().isEmpty()) {
                Label att = new Label("📎 " + item.getFileName() + "  ⬇");
                att.setStyle("-fx-text-fill: #5eead4; -fx-font-size: 11px; -fx-font-style: italic; -fx-cursor: hand;");
                bubble.getChildren().add(att);
            }

            // Meta row: lock + time
            HBox meta = new HBox(5);
            meta.setAlignment(isMine ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
            if (!isGroupChat) {
                Label lock = new Label("🔒"); lock.setStyle("-fx-font-size: 9px;");
                meta.getChildren().add(lock);
            }
            String ts = item.getTimestamp();
            if (ts == null || ts.isEmpty()) ts = "";
            Label time = new Label(ts);
            time.setStyle("-fx-text-fill: #475569; -fx-font-size: 10px;");
            meta.getChildren().add(time);
            bubble.getChildren().add(meta);

            // Style
            HBox hbox = new HBox();
            hbox.setPadding(new Insets(2, 6, 2, 6));
            if (isMine) {
                bubble.setStyle("-fx-background-color: #0d9488; -fx-background-radius: 12 4 12 12;");
                hbox.setAlignment(Pos.CENTER_RIGHT);
            } else {
                bubble.setStyle("-fx-background-color: #1e293b; -fx-background-radius: 4 12 12 12;"
                    + "-fx-border-color: #334155; -fx-border-radius: 4 12 12 12; -fx-border-width: 1;");
                hbox.setAlignment(Pos.CENTER_LEFT);
            }
            hbox.getChildren().add(bubble);
            setGraphic(hbox);
            setStyle("-fx-background-color: transparent;");

            // Context menu: Reply, Forward, Delete
            if (!isDeleted) {
                ContextMenu ctx = new ContextMenu();
                MenuItem reply = new MenuItem("↩ Reply");
                reply.setOnAction(e -> setReplyTarget(item));
                MenuItem forward = new MenuItem("↪ Forward");
                forward.setOnAction(e -> handleForwardMessage(item));
                MenuItem delete = new MenuItem("🗑 Delete");
                delete.setOnAction(e -> handleDeleteMessage(item));
                ctx.getItems().addAll(reply, forward, delete);
                setContextMenu(ctx);
            } else {
                setContextMenu(null);
            }

            // Click: save attachment or DM from group
            setOnMouseClicked(event -> {
                if (!isDeleted && item.getFileName() != null && !item.getFileName().isEmpty()
                        && item.getFileData() != null && !item.getFileData().isEmpty()) {
                    FileChooser save = new FileChooser();
                    save.setInitialFileName(item.getFileName());
                    File f = save.showSaveDialog(Main.getStage());
                    if (f != null) {
                        try { Files.write(f.toPath(), Base64.getDecoder().decode(item.getFileData())); }
                        catch (Exception ex) { ex.printStackTrace(); }
                    }
                } else if (!isMine && isGroupChat && item.getSender() != null) {
                    switchToPrivateChat(item.getSender());
                }
            });
        }
    }

    // ── Forward ──────────────────────────────────────────────────────────

    private void handleForwardMessage(MessagePayload msg) {
        TextInputDialog d = new TextInputDialog();
        d.setTitle("Forward Message");
        d.setHeaderText("Forward to:");
        d.setContentText("Username:");
        d.showAndWait().ifPresent(target -> {
            if (!target.trim().isEmpty()) {
                MessagePayload fwd = new MessagePayload("FORWARD", myUsername, target.trim(), msg.getContent());
                fwd.setPlaintextContent(msg.getContent());
                NetworkClient.getInstance().sendPayload(fwd);
            }
        });
    }

    // ── Delete ───────────────────────────────────────────────────────────

    private void handleDeleteMessage(MessagePayload msg) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "Delete this message?", ButtonType.YES, ButtonType.NO);
        confirm.setTitle("Delete Message");
        confirm.showAndWait().ifPresent(btn -> {
            if (btn == ButtonType.YES) {
                chatListView.getItems().remove(msg);
                MessagePayload del = new MessagePayload("DELETE_MSG", myUsername, currentChatUser, "");
                del.setTimestamp(msg.getTimestamp());
                NetworkClient.getInstance().sendPayload(del);
            }
        });
    }
}

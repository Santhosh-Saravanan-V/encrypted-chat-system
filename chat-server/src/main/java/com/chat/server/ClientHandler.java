package com.chat.server;

import com.chat.server.dao.MessageDAO;
import com.chat.server.dao.UserDAO;
import com.chat.server.dao.GroupDAO;
import com.chat.server.model.MessagePayload;
import com.chat.server.model.User;
import com.google.gson.Gson;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.List;

public class ClientHandler implements Runnable {

    private Socket socket;
    private BufferedReader in;
    private PrintWriter out;
    private Gson gson = new Gson();
    private UserDAO userDAO = new UserDAO();
    private MessageDAO messageDAO = new MessageDAO();
    private GroupDAO groupDAO = new GroupDAO();
    private User currentUser;

    public ClientHandler(Socket socket) {
        this.socket = socket;
        try {
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new PrintWriter(socket.getOutputStream(), true);
        } catch (IOException e) { e.printStackTrace(); }
    }

    @Override
    public void run() {
        try {
            String inputLine;
            while ((inputLine = in.readLine()) != null) {
                try {
                    MessagePayload payload = gson.fromJson(inputLine, MessagePayload.class);
                    handleRequest(payload);
                } catch (Exception e) {
                    System.out.println("Payload error ignored: " + e.getMessage());
                }
            }
        } catch (IOException e) {
            System.out.println("Client disconnected.");
        } finally {
            if (currentUser != null) {
                Server.activeClients.remove(currentUser.getUsername());
                broadcastOnlineUsers();
            }
            try { socket.close(); } catch (IOException e) { e.printStackTrace(); }
        }
    }

    private void handleRequest(MessagePayload payload) {
        switch (payload.getType()) {
            case "LOGIN": handleLogin(payload); break;
            case "SIGNUP": handleSignup(payload); break;
            case "CHAT": handleChat(payload); break;
            case "GROUP_CHAT": handleGroupChat(payload); break;
            case "CREATE_GROUP": handleCreateGroup(payload); break;
            case "HISTORY": handleHistoryRequest(payload); break;
            case "GROUP_HISTORY": handleGroupHistoryRequest(payload); break;
            case "TYPING": handleTyping(payload); break;
            case "LOGOUT": handleLogout(payload); break;
            case "PUBLIC_KEY": handlePublicKey(payload); break;
            case "GET_PUBLIC_KEY": handleGetPublicKey(payload); break;
            case "SEARCH_USER": handleSearchUser(payload); break;
            case "ADD_FRIEND": handleAddFriend(payload); break;
            case "UPDATE_STATUS": handleUpdateStatus(payload); break;
            case "DELETE_MSG": handleDeleteMessage(payload); break;
            case "FORWARD": handleForward(payload); break;
            case "GET_PROFILE": handleGetProfile(payload); break;
            default: System.out.println("Unknown: " + payload.getType());
        }
    }

    // ── AUTH ──────────────────────────────────────────────────────────────

    private void handleLogin(MessagePayload payload) {
        String[] parts = payload.getContent().split("::");
        if (parts.length == 2) {
            User user = userDAO.authenticateUser(parts[0], parts[1]);
            if (user != null) {
                currentUser = user;
                Server.activeClients.put(user.getUsername(), this);
                MessagePayload resp = new MessagePayload("AUTH_SUCCESS", "Server", user.getUsername(), "Login successful");
                resp.setProfileType(user.getProfileType());
                resp.setAbout(user.getAbout());
                resp.setFriendKey(user.getFriendKey());
                out.println(gson.toJson(resp));
                broadcastOnlineUsers();
                sendGroupsList();
            } else {
                sendMsg("ERROR", "Invalid credentials");
            }
        }
    }

    private void handleSignup(MessagePayload payload) {
        String[] parts = payload.getContent().split("::");
        if (parts.length >= 3) {
            String profileType = parts.length >= 4 ? parts[3] : "PUBLIC";
            boolean ok = userDAO.registerUser(parts[0], parts[1], parts[2], profileType);
            if (ok) {
                if ("PRIVATE".equals(profileType)) {
                    User u = userDAO.getUserByUsername(parts[0]);
                    sendMsg("SUCCESS", "✅ Registered! Your Friend Key: " + (u != null ? u.getFriendKey() : "N/A") + " — Share this with people you trust.");
                } else {
                    sendMsg("SUCCESS", "✅ Registration successful! You can log in now.");
                }
            } else {
                sendMsg("ERROR", "Registration failed. Username/Email taken.");
            }
        } else {
            sendMsg("ERROR", "Invalid registration format.");
        }
    }

    // ── CHAT ──────────────────────────────────────────────────────────────

    private void handleChat(MessagePayload payload) {
        String receiverName = payload.getReceiver();
        User receiver = userDAO.getUserByUsername(receiverName);
        if (receiver == null) { sendMsg("ERROR", "User not found."); return; }

        // Check if private profile requires friendship
        if ("PRIVATE".equals(receiver.getProfileType())) {
            if (!userDAO.areFriends(currentUser.getId(), receiver.getId())) {
                sendMsg("ERROR", "🔒 " + receiverName + " has a private profile. Add them as a friend first.");
                return;
            }
        }

        String dbContent = payload.getPlaintextContent() != null ? payload.getPlaintextContent() : payload.getContent();
        messageDAO.savePrivateMessage(currentUser.getId(), receiver.getId(), dbContent, payload.getFileName(), payload.getFileData());

        ClientHandler handler = Server.activeClients.get(receiverName);
        if (handler != null) handler.out.println(gson.toJson(payload));
    }

    private void handleGroupChat(MessagePayload payload) {
        String groupName = payload.getReceiver();
        Integer groupId = groupDAO.getGroupIdByName(groupName);
        if (groupId == null) { sendMsg("ERROR", "Group not found."); return; }

        String dbContent = payload.getPlaintextContent() != null ? payload.getPlaintextContent() : payload.getContent();
        groupDAO.saveGroupMessage(currentUser.getId(), groupId, dbContent, payload.getFileName(), payload.getFileData());

        List<String> members = groupDAO.getGroupMemberNames(groupId);
        for (String m : members) {
            if (!m.equals(currentUser.getUsername())) {
                ClientHandler h = Server.activeClients.get(m);
                if (h != null) h.out.println(gson.toJson(payload));
            }
        }
    }

    // ── GROUPS ────────────────────────────────────────────────────────────

    private void handleCreateGroup(MessagePayload payload) {
        int groupId = groupDAO.createGroup(payload.getContent(), currentUser.getId());
        if (groupId != -1) {
            for (String name : Server.activeClients.keySet()) {
                if (!name.equals(currentUser.getUsername())) {
                    User u = userDAO.getUserByUsername(name);
                    if (u != null) groupDAO.addUserToGroup(groupId, u.getId());
                }
            }
            for (ClientHandler h : Server.activeClients.values()) h.sendGroupsList();
        } else {
            sendMsg("ERROR", "Failed to create group.");
        }
    }

    private void sendGroupsList() {
        if (currentUser != null) {
            List<String> groups = groupDAO.getGroupsForUser(currentUser.getId());
            out.println(gson.toJson(new MessagePayload("GROUPS_LIST", "Server", currentUser.getUsername(), String.join(",", groups))));
        }
    }

    // ── HISTORY ───────────────────────────────────────────────────────────

    private void handleHistoryRequest(MessagePayload payload) {
        User counterpart = userDAO.getUserByUsername(payload.getReceiver());
        if (counterpart != null) {
            List<MessagePayload> history = messageDAO.getPrivateHistory(currentUser.getId(), counterpart.getId(), currentUser.getUsername(), counterpart.getUsername());
            for (MessagePayload msg : history) out.println(gson.toJson(msg));
        }
    }

    private void handleGroupHistoryRequest(MessagePayload payload) {
        Integer groupId = groupDAO.getGroupIdByName(payload.getReceiver());
        if (groupId != null) {
            List<MessagePayload> history = groupDAO.getGroupHistory(groupId);
            for (MessagePayload msg : history) out.println(gson.toJson(msg));
        }
    }

    // ── SEARCH & FRIENDS ─────────────────────────────────────────────────

    private void handleSearchUser(MessagePayload payload) {
        String query = payload.getContent();
        // First try exact match (including private users who are friends)
        User exactUser = userDAO.getUserByUsername(query);
        if (exactUser != null) {
            boolean canChat = "PUBLIC".equals(exactUser.getProfileType()) ||
                              userDAO.areFriends(currentUser.getId(), exactUser.getId());
            MessagePayload resp = new MessagePayload("SEARCH_RESULT", "Server", currentUser.getUsername(), exactUser.getUsername());
            resp.setProfileType(exactUser.getProfileType());
            resp.setAbout(canChat ? exactUser.getAbout() : "🔒 Private profile");
            out.println(gson.toJson(resp));
        } else {
            // Search public profiles
            List<User> results = userDAO.searchPublicUsers(query);
            for (User u : results) {
                MessagePayload resp = new MessagePayload("SEARCH_RESULT", "Server", currentUser.getUsername(), u.getUsername());
                resp.setProfileType(u.getProfileType());
                resp.setAbout(u.getAbout());
                out.println(gson.toJson(resp));
            }
        }
    }

    private void handleAddFriend(MessagePayload payload) {
        // content = "targetUsername::friendKey"
        String[] parts = payload.getContent().split("::");
        if (parts.length == 2) {
            String targetUsername = parts[0].trim();
            String friendKey = parts[1].trim();
            User target = userDAO.getUserByUsername(targetUsername);
            if (target == null) { sendMsg("ERROR", "User not found."); return; }

            if ("PUBLIC".equals(target.getProfileType())) {
                userDAO.addFriend(currentUser.getId(), target.getId());
                sendMsg("SUCCESS", "✅ Added " + targetUsername + " as a friend!");
            } else {
                if (userDAO.validateFriendKey(targetUsername, friendKey)) {
                    userDAO.addFriend(currentUser.getId(), target.getId());
                    sendMsg("SUCCESS", "✅ Friend key verified! " + targetUsername + " is now your friend.");
                } else {
                    sendMsg("ERROR", "❌ Invalid friend key for " + targetUsername);
                }
            }
        } else {
            sendMsg("ERROR", "Invalid friend request format.");
        }
    }

    // ── PROFILE ───────────────────────────────────────────────────────────

    private void handleGetProfile(MessagePayload payload) {
        User target = userDAO.getUserByUsername(payload.getContent());
        if (target != null) {
            MessagePayload resp = new MessagePayload("PROFILE_RESPONSE", target.getUsername(), currentUser.getUsername(), target.getAbout());
            resp.setProfileType(target.getProfileType());
            out.println(gson.toJson(resp));
        }
    }

    private void handleUpdateStatus(MessagePayload payload) {
        if (currentUser != null) {
            userDAO.updateAbout(currentUser.getId(), payload.getContent());
            sendMsg("SUCCESS", "Status updated!");
        }
    }

    // ── DELETE & FORWARD ─────────────────────────────────────────────────

    private void handleDeleteMessage(MessagePayload payload) {
        // Relay delete notification to the other user
        String receiver = payload.getReceiver();
        ClientHandler h = Server.activeClients.get(receiver);
        if (h != null) {
            h.out.println(gson.toJson(payload));
        }
        sendMsg("SUCCESS", "Message deleted.");
    }

    private void handleForward(MessagePayload payload) {
        // Forward is essentially sending a chat message with a [Forwarded] tag
        String forwardTarget = payload.getReceiver();
        User target = userDAO.getUserByUsername(forwardTarget);
        if (target != null) {
            String dbContent = payload.getPlaintextContent() != null ? payload.getPlaintextContent() : payload.getContent();
            messageDAO.savePrivateMessage(currentUser.getId(), target.getId(), "↪ Forwarded: " + dbContent, null, null);

            ClientHandler h = Server.activeClients.get(forwardTarget);
            if (h != null) {
                payload.setContent("↪ Forwarded: " + (payload.getPlaintextContent() != null ? payload.getPlaintextContent() : payload.getContent()));
                payload.setSender(currentUser.getUsername());
                h.out.println(gson.toJson(payload));
            }
            sendMsg("SUCCESS", "Message forwarded to " + forwardTarget);
        } else {
            sendMsg("ERROR", "User not found.");
        }
    }

    // ── ENCRYPTION KEYS ──────────────────────────────────────────────────

    private void handlePublicKey(MessagePayload payload) {
        if (currentUser != null) {
            Server.publicKeys.put(currentUser.getUsername(), payload.getContent());
        }
    }

    private void handleGetPublicKey(MessagePayload payload) {
        String target = payload.getContent();
        String key = Server.publicKeys.get(target);
        if (key != null) {
            out.println(gson.toJson(new MessagePayload("PUBLIC_KEY_RESPONSE", target, currentUser.getUsername(), key)));
        } else {
            sendMsg("PUBLIC_KEY_RESPONSE", "");
        }
    }

    // ── TYPING & ONLINE ──────────────────────────────────────────────────

    private void handleTyping(MessagePayload payload) {
        ClientHandler h = Server.activeClients.get(payload.getReceiver());
        if (h != null) h.out.println(gson.toJson(payload));
    }

    private void broadcastOnlineUsers() {
        String list = String.join(",", Server.activeClients.keySet());
        for (ClientHandler h : Server.activeClients.values()) {
            h.out.println(gson.toJson(new MessagePayload("ONLINE_USERS", "Server", h.currentUser.getUsername(), list)));
        }
    }

    private void handleLogout(MessagePayload payload) {
        if (currentUser != null) {
            Server.activeClients.remove(currentUser.getUsername());
            currentUser = null;
            broadcastOnlineUsers();
            out.println(gson.toJson(new MessagePayload("LOGOUT_ACK", "Server", payload.getSender(), "")));
        }
    }

    private void sendMsg(String type, String content) {
        out.println(gson.toJson(new MessagePayload(type, "Server", currentUser == null ? "Anonymous" : currentUser.getUsername(), content)));
    }
}

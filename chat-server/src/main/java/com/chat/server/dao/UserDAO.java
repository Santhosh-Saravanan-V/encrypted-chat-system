package com.chat.server.dao;

import com.chat.server.config.DatabaseConfig;
import com.chat.server.model.User;
import org.mindrot.jbcrypt.BCrypt;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class UserDAO {

    public boolean registerUser(String username, String password, String email, String profileType) {
        String friendKey = "PRIVATE".equalsIgnoreCase(profileType) ? generateFriendKey() : null;
        String query = "INSERT INTO users (username, password_hash, email, profile_type, friend_key) VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setString(1, username.trim());
            stmt.setString(2, BCrypt.hashpw(password, BCrypt.gensalt()));
            stmt.setString(3, email.trim());
            stmt.setString(4, profileType != null ? profileType : "PUBLIC");
            stmt.setString(5, friendKey);
            return stmt.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    // Legacy overload
    public boolean registerUser(String username, String password, String email) {
        return registerUser(username, password, email, "PUBLIC");
    }

    public User authenticateUser(String loginId, String password) {
        String query = "SELECT id, username, profile_type, about, friend_key FROM users WHERE username = ? OR email = ?";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setString(1, loginId.trim());
            stmt.setString(2, loginId.trim());
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                // Need password hash
                String hash = getPasswordHash(loginId.trim());
                if (hash != null && BCrypt.checkpw(password, hash)) {
                    return new User(rs.getInt("id"), rs.getString("username"),
                        rs.getString("profile_type"), rs.getString("about"), rs.getString("friend_key"));
                }
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }

    private String getPasswordHash(String loginId) {
        String query = "SELECT password_hash FROM users WHERE username = ? OR email = ?";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setString(1, loginId);
            stmt.setString(2, loginId);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) return rs.getString("password_hash");
        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }

    public User getUserByUsername(String username) {
        String query = "SELECT id, username, profile_type, about, friend_key FROM users WHERE username = ?";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setString(1, username);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                return new User(rs.getInt("id"), rs.getString("username"),
                    rs.getString("profile_type"), rs.getString("about"), rs.getString("friend_key"));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }

    /** Search for public profiles only (private profiles are hidden) */
    public List<User> searchPublicUsers(String query) {
        List<User> results = new ArrayList<>();
        String sql = "SELECT id, username, profile_type, about, friend_key FROM users WHERE username LIKE ? AND profile_type = 'PUBLIC' LIMIT 20";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, "%" + query + "%");
            ResultSet rs = stmt.executeQuery();
            while (rs.next()) {
                results.add(new User(rs.getInt("id"), rs.getString("username"),
                    rs.getString("profile_type"), rs.getString("about"), rs.getString("friend_key")));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return results;
    }

    // ── Friend system ────────────────────────────────────────────────────

    public boolean addFriend(int userId, int friendId) {
        String query = "INSERT IGNORE INTO friends (user_id, friend_id) VALUES (?, ?)";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            // Bidirectional friendship
            stmt.setInt(1, userId); stmt.setInt(2, friendId); stmt.executeUpdate();
            stmt.setInt(1, friendId); stmt.setInt(2, userId); stmt.executeUpdate();
            return true;
        } catch (SQLException e) { e.printStackTrace(); return false; }
    }

    public boolean areFriends(int userId, int friendId) {
        String query = "SELECT 1 FROM friends WHERE user_id = ? AND friend_id = ?";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setInt(1, userId); stmt.setInt(2, friendId);
            return stmt.executeQuery().next();
        } catch (SQLException e) { e.printStackTrace(); return false; }
    }

    public boolean validateFriendKey(String username, String key) {
        String query = "SELECT 1 FROM users WHERE username = ? AND friend_key = ? AND profile_type = 'PRIVATE'";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setString(1, username); stmt.setString(2, key);
            return stmt.executeQuery().next();
        } catch (SQLException e) { e.printStackTrace(); return false; }
    }

    public boolean updateAbout(int userId, String about) {
        String query = "UPDATE users SET about = ? WHERE id = ?";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setString(1, about); stmt.setInt(2, userId);
            return stmt.executeUpdate() > 0;
        } catch (SQLException e) { e.printStackTrace(); return false; }
    }

    private String generateFriendKey() {
        return UUID.randomUUID().toString().replaceAll("-", "").substring(0, 8).toUpperCase();
    }
}

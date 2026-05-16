package com.chat.server.dao;

import com.chat.server.config.DatabaseConfig;
import com.chat.server.model.MessagePayload;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class GroupDAO {

    public int createGroup(String name, int creatorId) {
        String query = "INSERT INTO chat_groups (name) VALUES (?)";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setString(1, name);
            stmt.executeUpdate();
            ResultSet rs = stmt.getGeneratedKeys();
            if (rs.next()) {
                int groupId = rs.getInt(1);
                addUserToGroup(groupId, creatorId);
                return groupId;
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return -1;
    }

    public void addUserToGroup(int groupId, int userId) {
        String query = "INSERT IGNORE INTO group_members (group_id, user_id) VALUES (?, ?)";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setInt(1, groupId); stmt.setInt(2, userId);
            stmt.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    public List<String> getGroupsForUser(int userId) {
        List<String> groups = new ArrayList<>();
        String query = "SELECT g.name FROM chat_groups g JOIN group_members gm ON g.id = gm.group_id WHERE gm.user_id = ?";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setInt(1, userId);
            ResultSet rs = stmt.executeQuery();
            while (rs.next()) groups.add(rs.getString("name"));
        } catch (SQLException e) { e.printStackTrace(); }
        return groups;
    }

    public Integer getGroupIdByName(String name) {
        String query = "SELECT id FROM chat_groups WHERE name = ?";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setString(1, name);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) return rs.getInt("id");
        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }

    public void saveGroupMessage(int senderId, int groupId, String content, String fileName, String fileData) {
        String query = "INSERT INTO messages (sender_id, group_id, content, file_name, file_data) VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setInt(1, senderId); stmt.setInt(2, groupId);
            stmt.setString(3, content); stmt.setString(4, fileName); stmt.setString(5, fileData);
            stmt.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    public List<MessagePayload> getGroupHistory(int groupId) {
        List<MessagePayload> history = new ArrayList<>();
        String query = "SELECT m.content, m.timestamp, m.file_name, m.file_data, m.is_deleted, " +
                       "u.username as sender_name, g.name as group_name " +
                       "FROM messages m JOIN users u ON m.sender_id = u.id " +
                       "JOIN chat_groups g ON m.group_id = g.id " +
                       "WHERE m.group_id = ? ORDER BY m.timestamp ASC LIMIT 100";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setInt(1, groupId);
            ResultSet rs = stmt.executeQuery();
            while (rs.next()) {
                MessagePayload msg = new MessagePayload();
                msg.setType("GROUP_HISTORY");
                msg.setSender(rs.getString("sender_name"));
                msg.setReceiver(rs.getString("group_name"));
                boolean isDeleted = rs.getInt("is_deleted") == 1;
                msg.setContent(isDeleted ? "🚫 This message was deleted" : rs.getString("content"));
                msg.setDeleted(isDeleted);
                msg.setTimestamp(rs.getTimestamp("timestamp").toString());
                if (!isDeleted) {
                    msg.setFileName(rs.getString("file_name"));
                    msg.setFileData(rs.getString("file_data"));
                }
                history.add(msg);
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return history;
    }

    public List<String> getGroupMemberNames(int groupId) {
        List<String> names = new ArrayList<>();
        String query = "SELECT u.username FROM users u JOIN group_members gm ON u.id = gm.user_id WHERE gm.group_id = ?";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setInt(1, groupId);
            ResultSet rs = stmt.executeQuery();
            while (rs.next()) names.add(rs.getString("username"));
        } catch (SQLException e) { e.printStackTrace(); }
        return names;
    }
}

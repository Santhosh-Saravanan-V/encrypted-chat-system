package com.chat.server.dao;

import com.chat.server.config.DatabaseConfig;
import com.chat.server.model.MessagePayload;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class MessageDAO {

    public void savePrivateMessage(int senderId, int receiverId, String content, String fileName, String fileData) {
        String query = "INSERT INTO messages (sender_id, receiver_id, content, file_name, file_data) VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setInt(1, senderId);
            stmt.setInt(2, receiverId);
            stmt.setString(3, content);
            stmt.setString(4, fileName);
            stmt.setString(5, fileData);
            stmt.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    public List<MessagePayload> getPrivateHistory(int user1Id, int user2Id, String user1Name, String user2Name) {
        List<MessagePayload> history = new ArrayList<>();
        String query = "SELECT m.content, m.timestamp, m.sender_id, m.file_name, m.file_data, m.is_deleted " +
                       "FROM messages m " +
                       "WHERE ((m.sender_id = ? AND m.receiver_id = ?) " +
                       "   OR (m.sender_id = ? AND m.receiver_id = ?)) " +
                       "ORDER BY m.timestamp ASC LIMIT 100";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setInt(1, user1Id); stmt.setInt(2, user2Id);
            stmt.setInt(3, user2Id); stmt.setInt(4, user1Id);
            ResultSet rs = stmt.executeQuery();
            while (rs.next()) {
                MessagePayload msg = new MessagePayload();
                msg.setType("HISTORY");
                int senderId = rs.getInt("sender_id");
                msg.setSender(senderId == user1Id ? user1Name : user2Name);
                msg.setReceiver(senderId == user1Id ? user2Name : user1Name);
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

    /** Mark a message as deleted (soft delete) */
    public boolean deleteMessage(int senderId, String timestamp) {
        String query = "UPDATE messages SET is_deleted = 1, content = '' WHERE sender_id = ? AND timestamp = ?";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setInt(1, senderId);
            stmt.setString(2, timestamp);
            return stmt.executeUpdate() > 0;
        } catch (SQLException e) { e.printStackTrace(); return false; }
    }
}

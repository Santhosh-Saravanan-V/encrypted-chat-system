package com.chat.server.config;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseConfig {

    private static final String URL = "jdbc:mysql://localhost:3306/";
    private static final String DB_NAME = "chatapp";
    private static final String USER = "root";
    private static final String PASSWORD = "Vinayaka 123";

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(URL + DB_NAME, USER, PASSWORD);
    }

    public static void initializeDatabase() {
        try (Connection conn = DriverManager.getConnection(URL, USER, PASSWORD);
             Statement stmt = conn.createStatement()) {

            stmt.executeUpdate("CREATE DATABASE IF NOT EXISTS " + DB_NAME);
            stmt.execute("USE " + DB_NAME);

            // ── Core tables ──────────────────────────────────────────
            stmt.executeUpdate("CREATE TABLE IF NOT EXISTS users (" +
                "id INT AUTO_INCREMENT PRIMARY KEY," +
                "username VARCHAR(50) NOT NULL UNIQUE," +
                "password_hash VARCHAR(100) NOT NULL," +
                "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP" +
                ")");

            stmt.executeUpdate("CREATE TABLE IF NOT EXISTS chat_groups (" +
                "id INT AUTO_INCREMENT PRIMARY KEY," +
                "name VARCHAR(100) NOT NULL," +
                "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP" +
                ")");

            stmt.executeUpdate("CREATE TABLE IF NOT EXISTS group_members (" +
                "group_id INT, user_id INT," +
                "PRIMARY KEY(group_id, user_id)," +
                "FOREIGN KEY(group_id) REFERENCES chat_groups(id) ON DELETE CASCADE," +
                "FOREIGN KEY(user_id) REFERENCES users(id) ON DELETE CASCADE" +
                ")");

            stmt.executeUpdate("CREATE TABLE IF NOT EXISTS messages (" +
                "id INT AUTO_INCREMENT PRIMARY KEY," +
                "sender_id INT NOT NULL," +
                "receiver_id INT," +
                "group_id INT," +
                "content TEXT NOT NULL," +
                "timestamp TIMESTAMP DEFAULT CURRENT_TIMESTAMP," +
                "FOREIGN KEY(sender_id) REFERENCES users(id) ON DELETE CASCADE," +
                "FOREIGN KEY(receiver_id) REFERENCES users(id) ON DELETE CASCADE," +
                "FOREIGN KEY(group_id) REFERENCES chat_groups(id) ON DELETE CASCADE" +
                ")");

            stmt.executeUpdate("CREATE TABLE IF NOT EXISTS friends (" +
                "user_id INT, friend_id INT," +
                "PRIMARY KEY(user_id, friend_id)," +
                "FOREIGN KEY(user_id) REFERENCES users(id) ON DELETE CASCADE," +
                "FOREIGN KEY(friend_id) REFERENCES users(id) ON DELETE CASCADE" +
                ")");

            // ── Migrations (safe to re-run) ──────────────────────────
            safeAlter(stmt, "ALTER TABLE users ADD COLUMN email VARCHAR(150) UNIQUE");
            safeAlter(stmt, "ALTER TABLE users ADD COLUMN profile_type VARCHAR(10) DEFAULT 'PUBLIC'");
            safeAlter(stmt, "ALTER TABLE users ADD COLUMN about VARCHAR(200) DEFAULT 'Hey there! I am using ChatApp'");
            safeAlter(stmt, "ALTER TABLE users ADD COLUMN friend_key VARCHAR(8)");
            safeAlter(stmt, "ALTER TABLE messages ADD COLUMN file_name VARCHAR(255)");
            safeAlter(stmt, "ALTER TABLE messages ADD COLUMN file_data LONGTEXT");
            safeAlter(stmt, "ALTER TABLE messages ADD COLUMN reply_to_id INT");
            safeAlter(stmt, "ALTER TABLE messages ADD COLUMN is_deleted TINYINT DEFAULT 0");

            System.out.println("Database initialized and migrated successfully.");
        } catch (SQLException e) {
            System.err.println("Database initialization failed: " + e.getMessage());
        }
    }

    private static void safeAlter(Statement stmt, String sql) {
        try { stmt.executeUpdate(sql); } catch (SQLException ignored) {}
    }
}

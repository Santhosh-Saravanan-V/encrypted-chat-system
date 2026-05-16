package com.chat.server;

import com.chat.server.config.DatabaseConfig;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Server {

    private static final int PORT = 8080;
    
    // Maps username to their connected ClientHandler
    public static ConcurrentHashMap<String, ClientHandler> activeClients = new ConcurrentHashMap<>();
    
    // Maps username to their Base64-encoded RSA public key for E2E encryption
    public static ConcurrentHashMap<String, String> publicKeys = new ConcurrentHashMap<>();

    public static void main(String[] args) {
        System.out.println("Starting Chat Server...");
        DatabaseConfig.initializeDatabase();

        ExecutorService pool = Executors.newFixedThreadPool(50); // Up to 50 concurrent users
        try (ServerSocket serverSocket = new ServerSocket(PORT)) {
            System.out.println("Server listening on port " + PORT);

            while (true) {
                Socket clientSocket = serverSocket.accept();
                System.out.println("New client connected: " + clientSocket.getInetAddress().getHostAddress());
                ClientHandler clientThread = new ClientHandler(clientSocket);
                pool.execute(clientThread);
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}

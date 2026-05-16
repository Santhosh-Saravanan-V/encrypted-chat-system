# Java Chat Application

This is a real-time chat application built using Java Sockets, JavaFX, Maven, and MySQL.

## Requirements
- Java Development Kit (JDK) 17 or higher
- Maven 3.6+
- MySQL Server running locally on port `3306`

## Database Configuration
Before running the application, make sure your MySQL server is running.
By default, the application connects to `jdbc:mysql://localhost:3306/` using the username `root` and an empty password (``). 

If your MySQL setup requires a password, please update the credentials in:
`chat-server/src/main/java/com/chat/server/config/DatabaseConfig.java`

The server application will automatically create a database named `chatapp` and configure the necessary tables (`users`, `messages`, `groups`, `group_members`) when it first starts.

## How to Build
To build the application and download dependencies, navigate to the project root directory and run:
```bash
mvn clean install
```

## How to Run

### 1. Start the Server
Navigate to the `chat-server` directory and run the server using Maven (or your preferred IDE):
```bash
cd chat-server
mvn compile exec:java -Dexec.mainClass="com.chat.server.Server"
```
You should see:
```text
Starting Chat Server...
Database initialized successfully.
Server listening on port 8080
```

### 2. Start the Client
Open a new terminal, navigate to the `chat-client` directory, and launch the JavaFX client via maven plugin:
```bash
cd chat-client
mvn javafx:run
```
You can run multiple instances of the client to test communication between different users.

## Features
- **User Authentication**: Secure signup and login flow (using BCrypt for password hashing).
- **Online User List**: See exactly who is online at the moment.
- **Private Chat**: Click an online user from the left pane to chat with them.
- **Message History**: When opening a chat with a user, previously exchanged messages are fetched from MySQL.

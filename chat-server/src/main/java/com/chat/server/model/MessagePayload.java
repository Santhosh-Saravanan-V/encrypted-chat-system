package com.chat.server.model;

public class MessagePayload {
    private String type;
    private String sender;
    private String receiver;
    private String content;
    private String plaintextContent;
    private String timestamp;
    private String fileName;
    private String fileData;
    // New: reply, forward, delete, profile
    private String replyToSender;
    private String replyToContent;
    private boolean deleted;
    private String profileType;  // PUBLIC/PRIVATE
    private String about;
    private String friendKey;

    public MessagePayload() {}

    public MessagePayload(String type, String sender, String receiver, String content) {
        this.type = type; this.sender = sender; this.receiver = receiver; this.content = content;
    }

    public MessagePayload(String type, String sender, String receiver, String content, String fileName, String fileData) {
        this(type, sender, receiver, content);
        this.fileName = fileName; this.fileData = fileData;
    }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getSender() { return sender; }
    public void setSender(String sender) { this.sender = sender; }
    public String getReceiver() { return receiver; }
    public void setReceiver(String receiver) { this.receiver = receiver; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getPlaintextContent() { return plaintextContent; }
    public void setPlaintextContent(String p) { this.plaintextContent = p; }
    public String getTimestamp() { return timestamp; }
    public void setTimestamp(String timestamp) { this.timestamp = timestamp; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public String getFileData() { return fileData; }
    public void setFileData(String fileData) { this.fileData = fileData; }
    public String getReplyToSender() { return replyToSender; }
    public void setReplyToSender(String r) { this.replyToSender = r; }
    public String getReplyToContent() { return replyToContent; }
    public void setReplyToContent(String r) { this.replyToContent = r; }
    public boolean isDeleted() { return deleted; }
    public void setDeleted(boolean deleted) { this.deleted = deleted; }
    public String getProfileType() { return profileType; }
    public void setProfileType(String profileType) { this.profileType = profileType; }
    public String getAbout() { return about; }
    public void setAbout(String about) { this.about = about; }
    public String getFriendKey() { return friendKey; }
    public void setFriendKey(String friendKey) { this.friendKey = friendKey; }
}

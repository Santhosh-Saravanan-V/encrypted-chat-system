package com.chat.server.model;

public class User {
    private int id;
    private String username;
    private String profileType; // PUBLIC or PRIVATE
    private String about;
    private String friendKey;

    public User(int id, String username) {
        this.id = id;
        this.username = username;
    }

    public User(int id, String username, String profileType, String about, String friendKey) {
        this.id = id;
        this.username = username;
        this.profileType = profileType;
        this.about = about;
        this.friendKey = friendKey;
    }

    public int getId() { return id; }
    public String getUsername() { return username; }
    public String getProfileType() { return profileType; }
    public String getAbout() { return about; }
    public String getFriendKey() { return friendKey; }
}

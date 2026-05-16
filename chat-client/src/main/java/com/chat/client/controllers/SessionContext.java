package com.chat.client.controllers;

import java.security.KeyPair;
import java.security.PublicKey;
import java.util.concurrent.ConcurrentHashMap;

public class SessionContext {
    private static String username;
    private static KeyPair keyPair;
    private static String profileType;
    private static String about;
    private static String friendKey;
    private static final ConcurrentHashMap<String, PublicKey> publicKeyCache = new ConcurrentHashMap<>();

    public static String getUsername() { return username; }
    public static void setUsername(String u) { username = u; }
    public static KeyPair getKeyPair() { return keyPair; }
    public static void setKeyPair(KeyPair kp) { keyPair = kp; }
    public static String getProfileType() { return profileType; }
    public static void setProfileType(String pt) { profileType = pt; }
    public static String getAbout() { return about; }
    public static void setAbout(String a) { about = a; }
    public static String getFriendKey() { return friendKey; }
    public static void setFriendKey(String fk) { friendKey = fk; }

    public static void cachePublicKey(String user, PublicKey key) { publicKeyCache.put(user, key); }
    public static PublicKey getCachedPublicKey(String user) { return publicKeyCache.get(user); }

    public static void clearSession() {
        username = null; keyPair = null; profileType = null; about = null; friendKey = null;
        publicKeyCache.clear();
    }
}

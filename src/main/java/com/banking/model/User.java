package com.banking.model;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public class User {

    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                    .withZone(ZoneId.systemDefault());

    private final int id;
    private final String username;
    private final long createdAt;

    public User(int id, String username, long createdAt) {
        this.id = id;
        this.username = username;
        this.createdAt = createdAt;
    }

    public int getId() { return id; }
    public String getUsername() { return username; }
    public long getCreatedAt() { return createdAt; }

    public String getFormattedCreatedAt() {
        return FORMATTER.format(Instant.ofEpochSecond(createdAt));
    }

    @Override
    public String toString() {
        return String.format("User{id=%d, username='%s'}", id, username);
    }
}

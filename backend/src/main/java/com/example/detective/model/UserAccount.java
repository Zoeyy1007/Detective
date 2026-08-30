package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "users")
public class UserAccount extends BaseEntity {
    @Column(nullable = false, unique = true, length = 320)
    private String email;

    @Column(name = "display_name", nullable = false, length = 160)
    private String displayName;

    @Column(name = "password_hash")
    private String passwordHash;

    @Column(name = "creator_activated", nullable = false)
    private boolean creatorActivated;

    @Column(name = "account_enabled", nullable = false)
    private boolean accountEnabled;

    protected UserAccount() {
    }

    public String getEmail() {
        return email;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public boolean isCreatorActivated() {
        return creatorActivated;
    }

    public boolean isAccountEnabled() {
        return accountEnabled;
    }

    public void activateCreatorLogin(String passwordHash) {
        this.passwordHash = passwordHash;
        this.creatorActivated = true;
        this.accountEnabled = true;
    }
}

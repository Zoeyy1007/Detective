package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

@Entity
@Table(name = "users")
public class UserAccount extends BaseEntity {
    @Column(unique = true, length = 320)
    private String email;

    @Column(name = "display_name", nullable = false, length = 160)
    private String displayName;

    @Column(name = "password_hash")
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_type", nullable = false, length = 24)
    private AccountType accountType;

    @Column(name = "creator_activated", nullable = false)
    private boolean creatorActivated;

    @Column(name = "account_enabled", nullable = false)
    private boolean accountEnabled;

    @Column(name = "backstage_admin", nullable = false)
    private boolean backstageAdmin;

    protected UserAccount() {
    }

    public static UserAccount guest() {
        UserAccount user = new UserAccount();
        user.displayName = "Guest Detective";
        user.accountType = AccountType.GUEST;
        user.accountEnabled = true;
        return user;
    }

    public static UserAccount registerPlayer(String email, String displayName, String passwordHash) {
        UserAccount user = new UserAccount();
        user.email = email;
        user.displayName = displayName;
        user.passwordHash = passwordHash;
        user.accountType = AccountType.REGISTERED;
        user.creatorActivated = false;
        user.accountEnabled = true;
        return user;
    }

    public void register(String email, String displayName, String passwordHash) {
        if (!isGuest()) throw new IllegalStateException("Only guest accounts can be registered in place.");
        this.email = email;
        this.displayName = displayName;
        this.passwordHash = passwordHash;
        this.accountType = AccountType.REGISTERED;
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

    public boolean isGuest() {
        return accountType == AccountType.GUEST;
    }

    public void resetPassword(String passwordHash) {
        if (isGuest()) throw new IllegalStateException("Guest accounts do not have passwords.");
        this.passwordHash = passwordHash;
    }

    public boolean isCreatorActivated() {
        return creatorActivated;
    }

    public boolean isAccountEnabled() {
        return accountEnabled;
    }

    public boolean isBackstageAdmin() {
        return backstageAdmin;
    }

    public void setCreatorActivated(boolean creatorActivated) {
        this.creatorActivated = creatorActivated;
    }

    public void activateCreatorLogin(String passwordHash) {
        this.passwordHash = passwordHash;
        this.creatorActivated = true;
        this.accountEnabled = true;
    }
}

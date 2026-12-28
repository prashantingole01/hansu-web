package com.hansucontrols.service.account;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** An admin sign-in account. Phase 1 has one, created by AdminBootstrap on the first start. */
@Entity
@Table(name = "admin_users")
public class AdminUser {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 50)
	private String username;

	/** Encoded by the app's PasswordEncoder, e.g. {bcrypt}$2a$10$... Never the password itself. */
	@Column(name = "password_hash", nullable = false, length = 100)
	private String passwordHash;

	@Column(name = "password_changed_at", nullable = false)
	private LocalDateTime passwordChangedAt;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	protected AdminUser() {
	}

	public AdminUser(String username, String passwordHash) {
		this.username = username;
		setPasswordHash(passwordHash);
	}

	public Long getId() { return id; }
	public String getUsername() { return username; }
	public String getPasswordHash() { return passwordHash; }
	public LocalDateTime getPasswordChangedAt() { return passwordChangedAt; }
	public LocalDateTime getCreatedAt() { return createdAt; }

	public void setPasswordHash(String passwordHash) {
		this.passwordHash = passwordHash;
		this.passwordChangedAt = LocalDateTime.now();
	}
}

package com.spendsense.backend.entity;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "users")
public class UserAccount extends BaseEntity {

	@Column(unique = true, length = 320)
	private String email;

	@Column(name = "password_hash", columnDefinition = "text")
	private String passwordHash;

	@Column(nullable = false, length = 64)
	private String timezone = "Asia/Kolkata";

	@Column(name = "default_currency", nullable = false, length = 3, columnDefinition = "char(3)")
	@JdbcTypeCode(SqlTypes.CHAR)
	private String defaultCurrency = "INR";

	public UserAccount() {}

	public String getEmail() { return email; }
	public String getTimezone() { return timezone; }
	public String getDefaultCurrency() { return defaultCurrency; }
}

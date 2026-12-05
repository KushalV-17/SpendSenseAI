package com.spendsense.backend.entity;

import com.spendsense.backend.enums.CategoryType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "categories")
public class Category extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "user_id")
	private UserAccount owner;

	@Column(nullable = false, length = 100)
	private String name;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private CategoryType type;

	@Column(name = "icon_key", length = 80)
	private String iconKey;

	@Column(length = 32)
	private String colour;

	@Column(name = "is_system_default", nullable = false)
	private boolean systemDefault;

	@Column(name = "is_archived", nullable = false)
	private boolean archived;

	protected Category() {}

	public Category(UserAccount owner, String name, CategoryType type) {
		this.owner = owner;
		this.name = name;
		this.type = type;
	}

	public UserAccount getOwner() { return owner; }
	public String getName() { return name; }
	public CategoryType getType() { return type; }
	public String getIconKey() { return iconKey; }
	public String getColour() { return colour; }
	public boolean isSystemDefault() { return systemDefault; }
	public boolean isArchived() { return archived; }
}

package com.alertflow.admin;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;

/** Ekip (EA: Ekip). Bir kullanıcı birden fazla ekipte olabilir. */
@Entity
@Table(name = "team")
public class Team {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 50)
	private String name;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@ManyToMany(fetch = FetchType.EAGER)
	@JoinTable(name = "team_member", joinColumns = @JoinColumn(name = "team_id"),
			inverseJoinColumns = @JoinColumn(name = "user_id"))
	private Set<User> members = new HashSet<>();

	protected Team() {
	}

	Team(String name, Instant createdAt) {
		this.name = name;
		this.createdAt = createdAt;
	}

	void rename(String name) {
		this.name = name;
	}

	void setMembers(Set<User> members) {
		this.members.clear();
		this.members.addAll(members);
	}

	public Long getId() {
		return this.id;
	}

	public String getName() {
		return this.name;
	}

	public Set<User> getMembers() {
		return Set.copyOf(this.members);
	}

}

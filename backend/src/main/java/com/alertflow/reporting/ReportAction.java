package com.alertflow.reporting;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Rapor önlemi (PRD 5.1): açıklama, sorumlu, hedef tarih. */
@Entity
@Table(name = "report_action")
class ReportAction {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private int position;

	@Column(nullable = false, length = 500)
	private String description;

	@Column(name = "owner_user_id")
	private Long ownerUserId;

	@Column(name = "due_date")
	private LocalDate dueDate;

	protected ReportAction() {
	}

	ReportAction(int position, String description, Long ownerUserId, LocalDate dueDate) {
		this.position = position;
		this.description = description;
		this.ownerUserId = ownerUserId;
		this.dueDate = dueDate;
	}

	String getDescription() {
		return this.description;
	}

	Long getOwnerUserId() {
		return this.ownerUserId;
	}

	LocalDate getDueDate() {
		return this.dueDate;
	}

}

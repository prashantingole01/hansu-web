package com.hansucontrols.service.catalogue;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** One catalogue PDF on the public Catalogues page (Phase 1). Not related to the parked Product. */
@Entity
@Table(name = "catalogues")
public class Catalogue {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 200)
	private String title;

	/** The uploaded PDF, /api/files/catalogues/{uuid}.pdf. */
	@Column(name = "file_url", nullable = false, length = 500)
	private String fileUrl;

	/** Size of the PDF in bytes, shown on the Download button. */
	@Column(name = "file_size", nullable = false)
	private long fileSize;

	/** Position on the Catalogues page, smallest first. */
	@Column(name = "sort_order", nullable = false)
	private int sortOrder;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	protected Catalogue() {
	}

	public Catalogue(String title, String fileUrl, long fileSize, int sortOrder) {
		this.title = title;
		this.fileUrl = fileUrl;
		this.fileSize = fileSize;
		this.sortOrder = sortOrder;
	}

	public Long getId() { return id; }
	public String getTitle() { return title; }
	public String getFileUrl() { return fileUrl; }
	public long getFileSize() { return fileSize; }
	public int getSortOrder() { return sortOrder; }
	public LocalDateTime getCreatedAt() { return createdAt; }

	public void setTitle(String title) { this.title = title; }
	public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }

	public void setFile(String fileUrl, long fileSize) {
		this.fileUrl = fileUrl;
		this.fileSize = fileSize;
	}
}

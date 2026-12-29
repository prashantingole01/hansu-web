package com.hansucontrols.service.activity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** One admin action on the website (admin_activity, V7): what, by whom, from where, how it ended, what changed. */
@Entity
@Table(name = "admin_activity")
public class AdminActivity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** When it happened; the database keeps it in UTC, like its other times ("hansu-logs activity" shows India time). */
	@Column(name = "happened_at", nullable = false)
	private LocalDateTime happenedAt;

	@Column(nullable = false, length = 50)
	private String username;

	@Column(nullable = false, length = 45)
	private String address;

	/** ADD, CHANGE or DELETE. */
	@Column(nullable = false, length = 10)
	private String action;

	/** catalogue, tab, product or company. */
	@Column(nullable = false, length = 30)
	private String target;

	@Column(name = "target_id")
	private Long targetId;

	@Column(name = "target_name", length = 200)
	private String targetName;

	/** SUCCESS or FAILURE. */
	@Column(nullable = false, length = 10)
	private String outcome;

	/** Why it failed, as the admin was told. */
	@Column(length = 500)
	private String reason;

	/** JSON: {"field": {"old": ..., "new": ...}}, only the fields that changed. */
	@Column(length = 4000)
	private String changes;

	/** Old photos and logos this row keeps on disk, space-separated. */
	@Column(name = "kept_files", length = 1000)
	private String keptFiles;

	protected AdminActivity() {
	}

	AdminActivity(String username, String address, String action, String target, Long targetId, String targetName,
			String outcome, String reason, String changes, String keptFiles) {
		this.username = username;
		this.address = address;
		this.action = action;
		this.target = target;
		this.targetId = targetId;
		this.targetName = targetName;
		this.outcome = outcome;
		this.reason = reason;
		this.changes = changes;
		this.keptFiles = keptFiles;
	}

	public Long getId() { return id; }
	public LocalDateTime getHappenedAt() { return happenedAt; }
	public String getUsername() { return username; }
	public String getAddress() { return address; }
	public String getAction() { return action; }
	public String getTarget() { return target; }
	public Long getTargetId() { return targetId; }
	public String getTargetName() { return targetName; }
	public String getOutcome() { return outcome; }
	public String getReason() { return reason; }
	public String getChanges() { return changes; }
	public String getKeptFiles() { return keptFiles; }

	void setHappenedAt(LocalDateTime happenedAt) { this.happenedAt = happenedAt; }
}

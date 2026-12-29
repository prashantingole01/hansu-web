package com.hansucontrols.service.activity;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface AdminActivityRepository extends JpaRepository<AdminActivity, Long> {

	/** Rows older than the cut-off, oldest first, a batch at a time. */
	List<AdminActivity> findTop100ByHappenedAtBeforeOrderByHappenedAtAsc(LocalDateTime cutoff);

	/** True while a row still keeps this file. */
	boolean existsByKeptFilesContaining(String url);
}

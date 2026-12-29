package com.hansucontrols.service.activity;

import com.hansucontrols.service.files.FileService;
import com.hansucontrols.service.site.CompanyDetailsRepository;
import com.hansucontrols.service.site.ProductPhotoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Saves admin_activity rows, and keeps the table small: rows older than {@link #KEEP} are deleted as new ones come in,
 * together with the old photos and logos only they were keeping (a file the site or a newer row still uses stays).
 */
@Service
public class ActivityStore {

	static final Duration KEEP = Duration.ofDays(365);

	private final AdminActivityRepository rows;
	private final CompanyDetailsRepository companies;
	private final ProductPhotoRepository photos;
	private final FileService files;
	private final Clock clock;

	@Autowired
	public ActivityStore(AdminActivityRepository rows, CompanyDetailsRepository companies, ProductPhotoRepository photos,
			FileService files) {
		this(rows, companies, photos, files, Clock.systemDefaultZone());
	}

	ActivityStore(AdminActivityRepository rows, CompanyDetailsRepository companies, ProductPhotoRepository photos,
			FileService files, Clock clock) {
		this.rows = rows;
		this.companies = companies;
		this.photos = photos;
		this.files = files;
		this.clock = clock;
	}

	@Transactional
	public void record(AdminActivity row) {
		row.setHappenedAt(LocalDateTime.now(clock));
		rows.save(row);
		deleteExpired();
	}

	/** Up to 100 expired rows at a time: admin actions are few, so each new one easily keeps up. */
	void deleteExpired() {
		List<AdminActivity> expired = rows.findTop100ByHappenedAtBeforeOrderByHappenedAtAsc(LocalDateTime.now(clock).minus(KEEP));
		if (expired.isEmpty()) {
			return;
		}
		Set<String> kept = new LinkedHashSet<>();
		expired.stream().map(AdminActivity::getKeptFiles).filter(Objects::nonNull)
				.forEach(k -> kept.addAll(Arrays.asList(k.trim().split("\\s+"))));
		rows.deleteAllInBatch(expired);
		for (String url : kept) {
			if (!inUse(url)) {
				files.deleteAfterCommit(url);
			}
		}
	}

	private boolean inUse(String url) {
		return photos.existsByImageUrl(url)
				|| companies.findAll().stream().anyMatch(c -> url.equals(c.getLogoUrl()))
				|| rows.existsByKeptFilesContaining(url);
	}
}

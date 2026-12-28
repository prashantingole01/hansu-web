package com.hansucontrols.service.site;

import com.hansucontrols.service.site.SiteDtos.SiteContent;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public site content (no login, see SecurityConfig). */
@RestController
public class SiteController {

	private final CompanyService company;
	private final ProductPhotoService photos;

	public SiteController(CompanyService company, ProductPhotoService photos) {
		this.company = company;
		this.photos = photos;
	}

	/**
	 * The company details for the header and footer, and the home page tabs with their products.
	 * no-cache: browsers must check back every time, so admin changes show on the next page load.
	 */
	@GetMapping("/api/site")
	public ResponseEntity<SiteContent> site() {
		return ResponseEntity.ok()
				.cacheControl(CacheControl.noCache())
				.body(new SiteContent(company.company(), photos.publicGroups()));
	}
}

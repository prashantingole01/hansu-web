package com.hansucontrols.service.site;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

/** Request and response shapes of the public site API and the admin company and product photo APIs. */
public final class SiteDtos {

	private SiteDtos() {
	}

	static final String ONE_LINE = "[^\\r\\n]*";
	static final String ONE_LINE_MESSAGE = "must be on one line";

	/**
	 * An Indian number as written for reading, without +91: 10 digits (mobile, e.g. 98215 50302), or a landline
	 * with its 0 and area code (e.g. 022 2769 1234). Spaces and hyphens are allowed between digits.
	 */
	static final String PHONE = "(?:0[ -]*)?(?:[0-9][ -]*){9}[0-9]";
	static final String PHONE_MESSAGE = "must be a 10-digit number without +91, e.g. 98215 50302 (a landline starts with 0, e.g. 022 2769 1234)";

	// ---------- Public: GET /api/site ----------

	/** Everything the public pages need besides the catalogues: the header and footer details, and the home page tabs. */
	public record SiteContent(Company company, List<PublicGroup> productGroups) {
	}

	public record Company(String name, String logoUrl, List<String> address, String shortAddress, List<String> phones, List<String> emails) {

		static Company from(CompanyDetails c) {
			return new Company(c.getName(), c.getLogoUrl(), c.getAddress(), c.getShortAddress(), c.getPhones(), c.getEmails());
		}
	}

	/** A home page tab with its products in page order. Tabs with no products are left out. */
	public record PublicGroup(long id, String name, List<PublicPhoto> photos) {
	}

	public record PublicPhoto(long id, String name, String imageUrl) {

		static PublicPhoto from(ProductPhoto p) {
			return new PublicPhoto(p.getId(), p.getName(), p.getImageUrl());
		}
	}

	// ---------- Admin: /api/admin/company ----------

	public record AdminCompany(String name, String logoUrl, List<String> address, String shortAddress,
			List<String> phones, List<String> emails, LocalDateTime updatedAt) {

		static AdminCompany from(CompanyDetails c) {
			return new AdminCompany(c.getName(), c.getLogoUrl(), c.getAddress(), c.getShortAddress(), c.getPhones(), c.getEmails(), c.getUpdatedAt());
		}
	}

	/**
	 * Body of PUT /api/admin/company. To change the logo, upload it to POST /api/admin/files (kind=logo) first and
	 * send the URL it returns; send the current logoUrl to keep the logo.
	 */
	public record CompanyRequest(
			@NotBlank @Size(max = 100) @Pattern(regexp = ONE_LINE, message = ONE_LINE_MESSAGE) String name,
			@NotBlank @Size(max = 500) String logoUrl,
			@NotEmpty(message = "enter at least one line") @Size(max = 5, message = "can have at most 5 lines")
			List<@NotBlank @Size(max = 100) @Pattern(regexp = ONE_LINE, message = ONE_LINE_MESSAGE) String> address,
			@NotBlank @Size(max = 60) @Pattern(regexp = ONE_LINE, message = ONE_LINE_MESSAGE) String shortAddress,
			@NotEmpty(message = "enter at least one number") @Size(max = 4, message = "can have at most 4 numbers")
			List<@NotNull @Size(max = 20) @Pattern(regexp = PHONE, message = PHONE_MESSAGE) String> phones,
			@NotEmpty(message = "enter at least one address") @Size(max = 4, message = "can have at most 4 addresses")
			List<@NotBlank @Size(max = 100) @Email(message = "must be an email address, e.g. name@example.com") String> emails) {
	}

	// ---------- Admin: /api/admin/product-groups and /api/admin/product-photos ----------

	/** GET /api/admin/product-groups: every tab in page order, and the most tabs the home page can hold. */
	public record AdminGroupList(List<AdminGroup> groups, int maxTabs) {
	}

	/** A tab with all its products, including tabs with none. maxPhotos: the most products it can hold. */
	public record AdminGroup(long id, String name, List<AdminPhoto> photos, int maxPhotos) {
	}

	public record AdminPhoto(long id, long groupId, String name, String imageUrl) {

		static AdminPhoto from(ProductPhoto p) {
			return new AdminPhoto(p.getId(), p.getGroup().getId(), p.getName(), p.getImageUrl());
		}
	}

	/** Body of POST /api/admin/product-groups and PUT /api/admin/product-groups/{id}. */
	public record GroupRequest(@NotBlank @Size(max = 40) @Pattern(regexp = ONE_LINE, message = ONE_LINE_MESSAGE) String name) {
	}

	/**
	 * Body of POST /api/admin/product-photos and PUT /api/admin/product-photos/{id}. Upload the photo to
	 * POST /api/admin/files (kind=product_photo) first and send the URL it returns; send the current imageUrl to
	 * keep the photo. A product moved to another tab goes to the end of that tab.
	 */
	public record PhotoRequest(
			@NotNull Long groupId,
			@NotBlank @Size(max = 200) @Pattern(regexp = ONE_LINE, message = ONE_LINE_MESSAGE) String name,
			@NotBlank @Size(max = 500) String imageUrl) {
	}

	/** Body of the order endpoints: every id once, in the new page order. */
	public record OrderRequest(@NotNull List<@NotNull Long> ids) {
	}
}

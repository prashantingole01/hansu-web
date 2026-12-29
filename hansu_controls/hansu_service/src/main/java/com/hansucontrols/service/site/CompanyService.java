package com.hansucontrols.service.site;

import com.hansucontrols.service.activity.Activity;
import com.hansucontrols.service.activity.Activity.Action;
import com.hansucontrols.service.config.AdminAudit;
import com.hansucontrols.service.config.InvalidFieldException;
import com.hansucontrols.service.files.FileKind;
import com.hansucontrols.service.files.FileService;
import com.hansucontrols.service.site.SiteDtos.AdminCompany;
import com.hansucontrols.service.site.SiteDtos.Company;
import com.hansucontrols.service.site.SiteDtos.CompanyRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/** Reads and edits the company details shown in the site header and footer. */
@Service
@Transactional
public class CompanyService {

	private final CompanyDetailsRepository companies;
	private final FileService files;

	public CompanyService(CompanyDetailsRepository companies, FileService files) {
		this.companies = companies;
		this.files = files;
	}

	@Transactional(readOnly = true)
	public Company company() {
		return Company.from(load());
	}

	@Transactional(readOnly = true)
	public AdminCompany get() {
		return AdminCompany.from(load());
	}

	/** Saves the details. A new logo must be an upload of kind logo; the old one is deleted once the change is saved. */
	public AdminCompany update(CompanyRequest req) {
		Activity.describe(Action.CHANGE, "company", null, req.name().trim());
		CompanyDetails c = load();
		AdminCompany before = AdminCompany.from(c);
		String oldLogo = c.getLogoUrl();
		boolean newLogo = !oldLogo.equals(req.logoUrl());
		if (newLogo && files.findByUrl(FileKind.LOGO, req.logoUrl()).isEmpty()) {
			throw new InvalidFieldException("logoUrl", "The uploaded logo wasn't found. Upload it again.");
		}
		c.update(req.name().trim(), trimmed(req.address()), req.shortAddress().trim(), trimmed(req.phones()), trimmed(req.emails()));
		c.setLogoUrl(req.logoUrl());
		companies.flush();
		// The old logo stays while its activity row can still show it (ActivityStore deletes it later).
		if (newLogo && !Activity.keepFile(oldLogo)) {
			files.deleteAfterCommit(oldLogo);
		}
		AdminCompany after = AdminCompany.from(c);
		Activity.changed("name", before.name(), after.name());
		Activity.changed("logo", before.logoUrl(), after.logoUrl());
		Activity.changed("address", before.address(), after.address());
		Activity.changed("short address", before.shortAddress(), after.shortAddress());
		Activity.changed("phone numbers", before.phones(), after.phones());
		Activity.changed("email addresses", before.emails(), after.emails());
		AdminAudit.record("changed the company details: " + changes(before, after));
		return after;
	}

	/** What the admin changed, with the new values (the log needs to show, say, a phone number swapped for another). */
	private static String changes(AdminCompany before, AdminCompany after) {
		List<String> changed = new ArrayList<>();
		addIfChanged(changed, "name", before.name(), after.name());
		addIfChanged(changed, "logo", before.logoUrl(), after.logoUrl());
		addIfChanged(changed, "address", String.join(", ", before.address()), String.join(", ", after.address()));
		addIfChanged(changed, "short address", before.shortAddress(), after.shortAddress());
		addIfChanged(changed, "phone numbers", String.join(", ", before.phones()), String.join(", ", after.phones()));
		addIfChanged(changed, "email addresses", String.join(", ", before.emails()), String.join(", ", after.emails()));
		return changed.isEmpty() ? "no changes" : String.join("; ", changed);
	}

	private static void addIfChanged(List<String> changed, String field, String before, String after) {
		if (!before.equals(after)) {
			changed.add(field + " now " + AdminAudit.quoted(after));
		}
	}

	private CompanyDetails load() {
		return companies.findById(CompanyDetails.ID)
				.orElseThrow(() -> new IllegalStateException("The company_details row is missing (it is created by V5__home_page.sql)"));
	}

	private static List<String> trimmed(List<String> values) {
		return values.stream().map(String::trim).toList();
	}
}

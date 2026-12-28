package com.hansucontrols.service.site;

import com.hansucontrols.service.config.InvalidFieldException;
import com.hansucontrols.service.files.FileKind;
import com.hansucontrols.service.files.FileService;
import com.hansucontrols.service.site.SiteDtos.AdminCompany;
import com.hansucontrols.service.site.SiteDtos.Company;
import com.hansucontrols.service.site.SiteDtos.CompanyRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
		CompanyDetails c = load();
		String oldLogo = c.getLogoUrl();
		boolean newLogo = !oldLogo.equals(req.logoUrl());
		if (newLogo && files.findByUrl(FileKind.LOGO, req.logoUrl()).isEmpty()) {
			throw new InvalidFieldException("logoUrl", "The uploaded logo wasn't found. Upload it again.");
		}
		c.update(req.name().trim(), trimmed(req.address()), req.shortAddress().trim(), trimmed(req.phones()), trimmed(req.emails()));
		c.setLogoUrl(req.logoUrl());
		companies.flush();
		if (newLogo) {
			files.deleteAfterCommit(oldLogo);
		}
		return AdminCompany.from(c);
	}

	private CompanyDetails load() {
		return companies.findById(CompanyDetails.ID)
				.orElseThrow(() -> new IllegalStateException("The company_details row is missing (it is created by V5__home_page.sql)"));
	}

	private static List<String> trimmed(List<String> values) {
		return values.stream().map(String::trim).toList();
	}
}

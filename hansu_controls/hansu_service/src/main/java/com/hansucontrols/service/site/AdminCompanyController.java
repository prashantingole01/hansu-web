package com.hansucontrols.service.site;

import com.hansucontrols.service.site.SiteDtos.AdminCompany;
import com.hansucontrols.service.site.SiteDtos.CompanyRequest;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

/** Admin-only editing of the company details in the site header and footer (ROLE_ADMIN, see SecurityConfig). */
@RestController
@RequestMapping("/api/admin/company")
public class AdminCompanyController {

	private final CompanyService service;

	public AdminCompanyController(CompanyService service) {
		this.service = service;
	}

	@GetMapping
	public AdminCompany get() {
		return service.get();
	}

	/** Replaces all the details at once. Writes only accept application/json. */
	@PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
	public AdminCompany update(@Valid @RequestBody CompanyRequest req) {
		return service.update(req);
	}
}

package com.hansucontrols.service.site;

import jakarta.persistence.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.List;

/**
 * The company details in the site header and footer, edited from admin. One row, id 1, seeded by V5__home_page.sql.
 * The tagline, ISO certification and registration numbers are not here: they stay fixed in the frontend
 * (hansu_web/src/data/company.ts).
 */
@Entity
@Table(name = "company_details")
public class CompanyDetails {

	public static final int ID = 1;

	@Id
	private Integer id;

	@Column(nullable = false, length = 100)
	private String name;

	/** An uploaded logo (/api/files/logos/...), or the frontend's own /logo.png until one is uploaded. */
	@Column(name = "logo_url", nullable = false, length = 500)
	private String logoUrl;

	/** The postal address, one entry per line. */
	@Convert(converter = LinesConverter.class)
	@Column(nullable = false, length = 600)
	private List<String> address;

	/** Short form for the top bar, e.g. "Rabale MIDC, Navi Mumbai". */
	@Column(name = "short_address", nullable = false, length = 60)
	private String shortAddress;

	/** Indian numbers as written for reading, without +91. The first is the main number. */
	@Convert(converter = LinesConverter.class)
	@Column(nullable = false, length = 200)
	private List<String> phones;

	/** The first is the main address. */
	@Convert(converter = LinesConverter.class)
	@Column(nullable = false, length = 500)
	private List<String> emails;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	protected CompanyDetails() {
	}

	public CompanyDetails(String name, String logoUrl, List<String> address, String shortAddress, List<String> phones, List<String> emails) {
		this.id = ID;
		update(name, address, shortAddress, phones, emails);
		this.logoUrl = logoUrl;
	}

	public Integer getId() { return id; }
	public String getName() { return name; }
	public String getLogoUrl() { return logoUrl; }
	public List<String> getAddress() { return address; }
	public String getShortAddress() { return shortAddress; }
	public List<String> getPhones() { return phones; }
	public List<String> getEmails() { return emails; }
	public LocalDateTime getUpdatedAt() { return updatedAt; }

	public void setLogoUrl(String logoUrl) { this.logoUrl = logoUrl; }

	public void update(String name, List<String> address, String shortAddress, List<String> phones, List<String> emails) {
		this.name = name;
		this.address = List.copyOf(address);
		this.shortAddress = shortAddress;
		this.phones = List.copyOf(phones);
		this.emails = List.copyOf(emails);
	}
}

package com.hansucontrols.service.product;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Request and response shapes of the admin products API. */
public final class AdminProductDtos {

	private AdminProductDtos() {
	}

	/** File links must be uploads (/api/files/...) or http(s) URLs; this keeps javascript: and similar out of page links. */
	static final String LINK = "^(https?://|/api/files/).*";
	static final String LINK_MESSAGE = "must be an uploaded file or a link starting with http:// or https://";

	/**
	 * Body of POST /api/admin/products and PUT /api/admin/products/{code}.
	 * PUT replaces the whole product: an omitted datasheetUrl or drawingUrl removes that file.
	 * Get the URLs by uploading to POST /api/admin/files first.
	 */
	public record ProductRequest(
			@NotBlank @Size(max = 50)
			@Pattern(regexp = "[A-Za-z0-9._-]+", message = "may only contain letters, digits, '.', '_' and '-'")
			String code,
			@NotBlank @Size(max = 200) String name,
			@NotBlank @Size(max = 100) String material,
			@Size(max = 5000) String description,
			@Size(max = 500) @Pattern(regexp = LINK, message = LINK_MESSAGE) String datasheetUrl,
			@Size(max = 500) @Pattern(regexp = LINK, message = LINK_MESSAGE) String drawingUrl,
			@DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal price,
			/** Defaults to true. Inactive products are hidden from the public catalogue. */
			Boolean active) {
	}

	/** One row of the admin list; includes inactive products. */
	public record AdminProductSummary(String code, String name, String material, boolean active) {

		static AdminProductSummary from(Product p) {
			return new AdminProductSummary(p.getCode(), p.getName(), p.getMaterial(), p.isActive());
		}
	}

	/** Everything an editor needs, including fields the public API hides. */
	public record AdminProduct(
			String code,
			String name,
			String material,
			String description,
			String datasheetUrl,
			String drawingUrl,
			BigDecimal price,
			boolean active,
			LocalDateTime createdAt) {

		static AdminProduct from(Product p) {
			return new AdminProduct(p.getCode(), p.getName(), p.getMaterial(), p.getDescription(),
					p.getDatasheetUrl(), p.getDrawingUrl(), p.getPrice(), p.isActive(), p.getCreatedAt());
		}
	}
}

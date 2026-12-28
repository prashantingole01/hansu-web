package com.hansucontrols.service.product;

/** JSON shapes of the public products API. They mirror the frontend types in src/data/products.ts. */
public final class ProductDtos {

	private ProductDtos() {
	}

	/** One row of the catalogue list. */
	public record ProductSummary(String code, String name, String material, String description) {
	}

	/** One product. datasheetUrl and drawingUrl are null when no file has been uploaded. */
	public record ProductDetail(
			String code,
			String name,
			String material,
			String description,
			String datasheetUrl,
			String drawingUrl) {

		static ProductDetail from(Product p) {
			return new ProductDetail(p.getCode(), p.getName(), p.getMaterial(), p.getDescription(),
					p.getDatasheetUrl(), p.getDrawingUrl());
		}
	}
}

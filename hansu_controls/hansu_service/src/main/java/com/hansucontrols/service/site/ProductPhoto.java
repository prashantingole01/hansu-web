package com.hansucontrols.service.site;

import jakarta.persistence.*;

/** A product shown in a home page tab: its name and photo. Not related to the parked product.Product. */
@Entity
@Table(name = "product_photos")
public class ProductPhoto {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "group_id", nullable = false)
	private ProductGroup group;

	@Column(nullable = false, length = 200)
	private String name;

	/** An uploaded photo (/api/files/photos/...), or one of the frontend's seeded /products/... files. */
	@Column(name = "image_url", nullable = false, length = 500)
	private String imageUrl;

	/** Position within its tab, smallest first. */
	@Column(name = "sort_order", nullable = false)
	private int sortOrder;

	protected ProductPhoto() {
	}

	public ProductPhoto(ProductGroup group, String name, String imageUrl, int sortOrder) {
		this.group = group;
		this.name = name;
		this.imageUrl = imageUrl;
		this.sortOrder = sortOrder;
	}

	public Long getId() { return id; }
	public ProductGroup getGroup() { return group; }
	public String getName() { return name; }
	public String getImageUrl() { return imageUrl; }
	public int getSortOrder() { return sortOrder; }

	public void setGroup(ProductGroup group) { this.group = group; }
	public void setName(String name) { this.name = name; }
	public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
	public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
}

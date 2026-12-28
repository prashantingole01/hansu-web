package com.hansucontrols.service.site;

import jakarta.persistence.*;

/** A tab under "Our Products" on the home page, e.g. Flameproof. */
@Entity
@Table(name = "product_groups")
public class ProductGroup {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** The tab's label. Unique, ignoring case. */
	@Column(nullable = false, length = 40)
	private String name;

	/** Position among the tabs, smallest first. */
	@Column(name = "sort_order", nullable = false)
	private int sortOrder;

	protected ProductGroup() {
	}

	public ProductGroup(String name, int sortOrder) {
		this.name = name;
		this.sortOrder = sortOrder;
	}

	public Long getId() { return id; }
	public String getName() { return name; }
	public int getSortOrder() { return sortOrder; }

	public void setName(String name) { this.name = name; }
	public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
}

package com.hansucontrols.service.product;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "products")
public class Product {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, unique = true, length = 50)
	private String code;

	@Column(nullable = false, length = 200)
	private String name;

	@Column(nullable = false, length = 100)
	private String material;

	@JdbcTypeCode(SqlTypes.LONGVARCHAR)
	private String description;

	/** Uploaded datasheet PDF (/api/files/datasheets/...), or null. */
	@Column(name = "datasheet_url", length = 500)
	private String datasheetUrl;

	/** Uploaded drawing, PDF or image (/api/files/drawings/...), or null. */
	@Column(name = "drawing_url", length = 500)
	private String drawingUrl;

	@Column(precision = 10, scale = 2)
	private BigDecimal price;

	@Column(name = "image_url", length = 500)
	private String imageUrl;

	@Column(nullable = false)
	private boolean active = true;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	protected Product() {
	}

	public Product(String code) {
		this.code = code;
	}

	public Long getId() { return id; }
	public String getCode() { return code; }
	public String getName() { return name; }
	public String getMaterial() { return material; }
	public String getDescription() { return description; }
	public String getDatasheetUrl() { return datasheetUrl; }
	public String getDrawingUrl() { return drawingUrl; }
	public BigDecimal getPrice() { return price; }
	public String getImageUrl() { return imageUrl; }
	public boolean isActive() { return active; }
	public LocalDateTime getCreatedAt() { return createdAt; }

	public void setCode(String code) { this.code = code; }
	public void setName(String name) { this.name = name; }
	public void setMaterial(String material) { this.material = material; }
	public void setDescription(String description) { this.description = description; }
	public void setDatasheetUrl(String datasheetUrl) { this.datasheetUrl = datasheetUrl; }
	public void setDrawingUrl(String drawingUrl) { this.drawingUrl = drawingUrl; }
	public void setPrice(BigDecimal price) { this.price = price; }
	public void setActive(boolean active) { this.active = active; }
}

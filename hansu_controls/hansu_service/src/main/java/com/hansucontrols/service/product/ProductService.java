package com.hansucontrols.service.product;

import com.hansucontrols.service.product.ProductDtos.ProductDetail;
import com.hansucontrols.service.product.ProductDtos.ProductSummary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class ProductService {

	private final ProductRepository products;

	public ProductService(ProductRepository products) {
		this.products = products;
	}

	public List<ProductSummary> filter(String material, String description) {
		return products.filter(blankToNull(material), blankToNull(description));
	}

	public List<String> materials() {
		return products.findMaterials();
	}

	public List<String> descriptions(String material) {
		return products.findDescriptions(blankToNull(material));
	}

	public Optional<ProductDetail> findByCode(String code) {
		return products.findByCodeAndActiveTrue(code).map(ProductDetail::from);
	}

	private static String blankToNull(String s) {
		return s == null || s.isBlank() ? null : s.trim();
	}
}

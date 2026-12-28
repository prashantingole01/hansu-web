package com.hansucontrols.service.product;

import com.hansucontrols.service.product.ProductDtos.ProductDetail;
import com.hansucontrols.service.product.ProductDtos.ProductSummary;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/products")
public class ProductController {

	private final ProductService service;

	public ProductController(ProductService service) {
		this.service = service;
	}

	/** GET /api/products?material=PTFE&description=Gasket — catalogue rows; both filters optional, exact match. */
	@GetMapping
	public List<ProductSummary> list(
			@RequestParam(required = false) String material,
			@RequestParam(required = false) String description) {
		return service.filter(material, description);
	}

	/** GET /api/products/materials — distinct materials, for the filter dropdown. */
	@GetMapping("/materials")
	public List<String> materials() {
		return service.materials();
	}

	/** GET /api/products/descriptions?material=PTFE — distinct descriptions, for the filter dropdown. */
	@GetMapping("/descriptions")
	public List<String> descriptions(@RequestParam(required = false) String material) {
		return service.descriptions(material);
	}

	/** GET /api/products/{code} — one product with its datasheet and drawing. */
	@GetMapping("/{code}")
	public ProductDetail get(@PathVariable String code) {
		return service.findByCode(code)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No product with code " + code));
	}
}

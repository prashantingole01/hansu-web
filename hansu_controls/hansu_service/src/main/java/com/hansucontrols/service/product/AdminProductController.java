package com.hansucontrols.service.product;

import com.hansucontrols.service.product.AdminProductDtos.AdminProduct;
import com.hansucontrols.service.product.AdminProductDtos.AdminProductSummary;
import com.hansucontrols.service.product.AdminProductDtos.ProductRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

/**
 * Admin-only product management (ROLE_ADMIN, see SecurityConfig).
 * Writes only accept application/json, which also keeps plain HTML forms on other sites from posting here.
 */
@RestController
@RequestMapping("/api/admin/products")
public class AdminProductController {

	private final AdminProductService service;

	public AdminProductController(AdminProductService service) {
		this.service = service;
	}

	/** All products, including inactive ones. */
	@GetMapping
	public List<AdminProductSummary> list() {
		return service.list();
	}

	@GetMapping("/{code}")
	public AdminProduct get(@PathVariable String code) {
		return service.get(code).orElseThrow(() -> notFound(code));
	}

	@PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<AdminProduct> create(@Valid @RequestBody ProductRequest req) {
		AdminProduct created = service.create(req);
		var location = ServletUriComponentsBuilder.fromCurrentRequest()
				.path("/{code}").buildAndExpand(created.code()).toUri();
		return ResponseEntity.created(location).body(created);
	}

	/** Replaces the product. The body's code may differ from the path to rename the product. */
	@PutMapping(path = "/{code}", consumes = MediaType.APPLICATION_JSON_VALUE)
	public AdminProduct update(@PathVariable String code, @Valid @RequestBody ProductRequest req) {
		return service.update(code, req).orElseThrow(() -> notFound(code));
	}

	private static ResponseStatusException notFound(String code) {
		return new ResponseStatusException(HttpStatus.NOT_FOUND, "No product with code " + code);
	}
}

package com.hansucontrols.service.product;

import com.hansucontrols.service.config.AdminAudit;
import com.hansucontrols.service.files.FileService;
import com.hansucontrols.service.product.AdminProductDtos.AdminProduct;
import com.hansucontrols.service.product.AdminProductDtos.AdminProductSummary;
import com.hansucontrols.service.product.AdminProductDtos.ProductRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@Transactional
public class AdminProductService {

	private final ProductRepository products;
	private final FileService files;

	public AdminProductService(ProductRepository products, FileService files) {
		this.products = products;
		this.files = files;
	}

	@Transactional(readOnly = true)
	public List<AdminProductSummary> list() {
		return products.findAll(Sort.by("code")).stream().map(AdminProductSummary::from).toList();
	}

	@Transactional(readOnly = true)
	public Optional<AdminProduct> get(String code) {
		return products.findByCode(code).map(AdminProduct::from);
	}

	public AdminProduct create(ProductRequest req) {
		String code = req.code().trim();
		if (products.existsByCode(code)) {
			throw new DuplicateProductException("code", "A product with code " + code + " already exists");
		}
		Product product = new Product(code);
		apply(product, req);
		products.saveAndFlush(product);
		AdminAudit.record("added product catalogue item " + AdminAudit.quoted(code) + " " + AdminAudit.quoted(product.getName()));
		return AdminProduct.from(product);
	}

	/** Replaces the product with this code. Empty when there is no such product. */
	public Optional<AdminProduct> update(String code, ProductRequest req) {
		Optional<Product> found = products.findByCode(code);
		if (found.isEmpty()) {
			return Optional.empty();
		}
		Product product = found.get();

		String newCode = req.code().trim();
		if (!newCode.equals(product.getCode()) && products.existsByCode(newCode)) {
			throw new DuplicateProductException("code", "A product with code " + newCode + " already exists");
		}

		List<String> oldFiles = fileUrls(product);
		String oldCode = product.getCode();
		product.setCode(newCode);
		apply(product, req);
		products.flush();
		AdminAudit.record("changed product catalogue item " + AdminAudit.quoted(newCode) + " " + AdminAudit.quoted(product.getName())
				+ (oldCode.equals(newCode) ? "" : " (code was " + AdminAudit.quoted(oldCode) + ")"));
		deleteUnreferencedAfterCommit(oldFiles, fileUrls(product));
		return Optional.of(AdminProduct.from(product));
	}

	private void apply(Product p, ProductRequest req) {
		p.setName(req.name().trim());
		p.setMaterial(req.material().trim());
		p.setDescription(blankToNull(req.description()));
		p.setDatasheetUrl(blankToNull(req.datasheetUrl()));
		p.setDrawingUrl(blankToNull(req.drawingUrl()));
		p.setPrice(req.price());
		p.setActive(req.active() == null || req.active());
	}

	private static List<String> fileUrls(Product p) {
		List<String> urls = new ArrayList<>();
		if (p.getDatasheetUrl() != null) urls.add(p.getDatasheetUrl());
		if (p.getDrawingUrl() != null) urls.add(p.getDrawingUrl());
		return urls;
	}

	/**
	 * Uploaded files this product no longer uses are deleted once the change is committed,
	 * unless another product still links to them.
	 */
	private void deleteUnreferencedAfterCommit(List<String> before, List<String> after) {
		List<String> orphans = before.stream()
				.filter(FileService::isManaged)
				.filter(url -> !after.contains(url))
				.filter(url -> !products.existsByDatasheetUrl(url) && !products.existsByDrawingUrl(url))
				.distinct()
				.toList();
		if (orphans.isEmpty()) {
			return;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				orphans.forEach(files::deleteByUrl);
			}
		});
	}

	private static String blankToNull(String s) {
		return s == null || s.isBlank() ? null : s.trim();
	}
}

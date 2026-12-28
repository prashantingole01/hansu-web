package com.hansucontrols.service.site;

import com.hansucontrols.service.site.SiteDtos.AdminGroup;
import com.hansucontrols.service.site.SiteDtos.AdminGroupList;
import com.hansucontrols.service.site.SiteDtos.AdminPhoto;
import com.hansucontrols.service.site.SiteDtos.GroupRequest;
import com.hansucontrols.service.site.SiteDtos.OrderRequest;
import com.hansucontrols.service.site.SiteDtos.PhotoRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.List;

/**
 * Admin-only management of the home page tabs (product groups) and their product photos (ROLE_ADMIN, see
 * SecurityConfig). Writes only accept application/json.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminProductPhotoController {

	private final ProductPhotoService service;

	public AdminProductPhotoController(ProductPhotoService service) {
		this.service = service;
	}

	// ---------- Tabs ----------

	/** Every tab in page order with its products, empty tabs included, and the most tabs there can be (409 beyond). */
	@GetMapping("/product-groups")
	public AdminGroupList list() {
		return new AdminGroupList(service.list(), ProductPhotoService.MAX_TABS);
	}

	@GetMapping("/product-groups/{id}")
	public AdminGroup getGroup(@PathVariable long id) {
		return service.getGroup(id).orElseThrow(() -> groupNotFound(id));
	}

	/** Adds a tab at the end. */
	@PostMapping(path = "/product-groups", consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<AdminGroup> createGroup(@Valid @RequestBody GroupRequest req) {
		AdminGroup created = service.createGroup(req);
		return ResponseEntity.created(URI.create("/api/admin/product-groups/" + created.id())).body(created);
	}

	@PutMapping(path = "/product-groups/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
	public AdminGroup renameGroup(@PathVariable long id, @Valid @RequestBody GroupRequest req) {
		return service.renameGroup(id, req).orElseThrow(() -> groupNotFound(id));
	}

	/** Deletes an empty tab; 409 if it still has products. */
	@DeleteMapping("/product-groups/{id}")
	public ResponseEntity<Void> deleteGroup(@PathVariable long id) {
		if (!service.deleteGroup(id)) {
			throw groupNotFound(id);
		}
		return ResponseEntity.noContent().build();
	}

	/** Sets the tab order: body {"ids": [...]} lists every tab id once. */
	@PutMapping(path = "/product-groups/order", consumes = MediaType.APPLICATION_JSON_VALUE)
	public List<AdminGroup> reorderGroups(@Valid @RequestBody OrderRequest req) {
		return service.reorderGroups(req.ids());
	}

	/** Sets the order of one tab's products: body {"ids": [...]} lists every product in the tab once. */
	@PutMapping(path = "/product-groups/{id}/order", consumes = MediaType.APPLICATION_JSON_VALUE)
	public List<AdminPhoto> reorderPhotos(@PathVariable long id, @Valid @RequestBody OrderRequest req) {
		return service.reorderPhotos(id, req.ids()).orElseThrow(() -> groupNotFound(id));
	}

	// ---------- Products ----------

	@GetMapping("/product-photos/{id}")
	public AdminPhoto getPhoto(@PathVariable long id) {
		return service.getPhoto(id).orElseThrow(() -> photoNotFound(id));
	}

	/** Adds a product at the end of its tab. */
	@PostMapping(path = "/product-photos", consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<AdminPhoto> createPhoto(@Valid @RequestBody PhotoRequest req) {
		AdminPhoto created = service.createPhoto(req);
		return ResponseEntity.created(URI.create("/api/admin/product-photos/" + created.id())).body(created);
	}

	@PutMapping(path = "/product-photos/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
	public AdminPhoto updatePhoto(@PathVariable long id, @Valid @RequestBody PhotoRequest req) {
		return service.updatePhoto(id, req).orElseThrow(() -> photoNotFound(id));
	}

	@DeleteMapping("/product-photos/{id}")
	public ResponseEntity<Void> deletePhoto(@PathVariable long id) {
		if (!service.deletePhoto(id)) {
			throw photoNotFound(id);
		}
		return ResponseEntity.noContent().build();
	}

	private static ResponseStatusException groupNotFound(long id) {
		return new ResponseStatusException(HttpStatus.NOT_FOUND, "No tab with id " + id);
	}

	private static ResponseStatusException photoNotFound(long id) {
		return new ResponseStatusException(HttpStatus.NOT_FOUND, "No product photo with id " + id);
	}
}

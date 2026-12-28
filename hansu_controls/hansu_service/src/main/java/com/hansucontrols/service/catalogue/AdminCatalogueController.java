package com.hansucontrols.service.catalogue;

import com.hansucontrols.service.catalogue.CatalogueDtos.AdminCatalogue;
import com.hansucontrols.service.catalogue.CatalogueDtos.AdminCatalogueList;
import com.hansucontrols.service.catalogue.CatalogueDtos.CatalogueRequest;
import com.hansucontrols.service.catalogue.CatalogueDtos.OrderRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

/**
 * Admin-only catalogue management (ROLE_ADMIN, see SecurityConfig).
 * Writes only accept application/json, which also keeps plain HTML forms on other sites from posting here.
 */
@RestController
@RequestMapping("/api/admin/catalogues")
public class AdminCatalogueController {

	private final CatalogueService service;

	public AdminCatalogueController(CatalogueService service) {
		this.service = service;
	}

	/** Every catalogue in page order, and the most the list can hold (adding more is refused with 409). */
	@GetMapping
	public AdminCatalogueList list() {
		return new AdminCatalogueList(service.list(), CatalogueService.MAX_CATALOGUES);
	}

	@GetMapping("/{id}")
	public AdminCatalogue get(@PathVariable long id) {
		return service.get(id).orElseThrow(() -> notFound(id));
	}

	/** Adds a catalogue at the end of the list. */
	@PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<AdminCatalogue> create(@Valid @RequestBody CatalogueRequest req) {
		AdminCatalogue created = service.create(req);
		var location = ServletUriComponentsBuilder.fromCurrentRequest()
				.path("/{id}").buildAndExpand(created.id()).toUri();
		return ResponseEntity.created(location).body(created);
	}

	/** Changes the title and/or the PDF. Send the current fileUrl to keep the PDF. */
	@PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
	public AdminCatalogue update(@PathVariable long id, @Valid @RequestBody CatalogueRequest req) {
		return service.update(id, req).orElseThrow(() -> notFound(id));
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> delete(@PathVariable long id) {
		if (!service.delete(id)) {
			throw notFound(id);
		}
		return ResponseEntity.noContent().build();
	}

	/** Sets the page order: body {"ids": [...]} lists every catalogue id once. Returns the reordered list. */
	@PutMapping(path = "/order", consumes = MediaType.APPLICATION_JSON_VALUE)
	public List<AdminCatalogue> reorder(@Valid @RequestBody OrderRequest req) {
		return service.reorder(req.ids());
	}

	private static ResponseStatusException notFound(long id) {
		return new ResponseStatusException(HttpStatus.NOT_FOUND, "No catalogue with id " + id);
	}
}

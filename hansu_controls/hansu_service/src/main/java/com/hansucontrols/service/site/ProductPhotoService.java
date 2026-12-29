package com.hansucontrols.service.site;

import com.hansucontrols.service.config.AdminAudit;
import com.hansucontrols.service.config.InvalidFieldException;
import com.hansucontrols.service.files.FileKind;
import com.hansucontrols.service.files.FileService;
import com.hansucontrols.service.site.SiteDtos.AdminGroup;
import com.hansucontrols.service.site.SiteDtos.AdminPhoto;
import com.hansucontrols.service.site.SiteDtos.GroupRequest;
import com.hansucontrols.service.site.SiteDtos.PhotoRequest;
import com.hansucontrols.service.site.SiteDtos.PublicGroup;
import com.hansucontrols.service.site.SiteDtos.PublicPhoto;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The home page tabs and the product photos in them. */
@Service
@Transactional
public class ProductPhotoService {

	/** The most products one tab can hold. Adding one more is refused; delete one first, or add a new tab. */
	public static final int MAX_PHOTOS_PER_TAB = 30;

	/** The most tabs the home page can hold; with this many the tab row stays tidy. Adding one more is refused. */
	public static final int MAX_TABS = 10;

	private final ProductGroupRepository groups;
	private final ProductPhotoRepository photos;
	private final FileService files;

	public ProductPhotoService(ProductGroupRepository groups, ProductPhotoRepository photos, FileService files) {
		this.groups = groups;
		this.photos = photos;
		this.files = files;
	}

	// ---------- Reading ----------

	/** Tabs in page order with their photos; tabs without photos are left out, since the website hides them. */
	@Transactional(readOnly = true)
	public List<PublicGroup> publicGroups() {
		Map<Long, List<ProductPhoto>> byGroup = photosByGroup();
		return groups.findAllByOrderBySortOrderAscIdAsc().stream()
				.filter(g -> byGroup.containsKey(g.getId()))
				.map(g -> new PublicGroup(g.getId(), g.getName(), byGroup.get(g.getId()).stream().map(PublicPhoto::from).toList()))
				.toList();
	}

	/** Every tab in page order, empty ones included, with its photos. */
	@Transactional(readOnly = true)
	public List<AdminGroup> list() {
		Map<Long, List<ProductPhoto>> byGroup = photosByGroup();
		return groups.findAllByOrderBySortOrderAscIdAsc().stream()
				.map(g -> adminGroup(g, byGroup.getOrDefault(g.getId(), List.of())))
				.toList();
	}

	@Transactional(readOnly = true)
	public Optional<AdminGroup> getGroup(long id) {
		return groups.findById(id).map(g -> adminGroup(g, photos.findByGroup_IdOrderBySortOrderAscIdAsc(id)));
	}

	@Transactional(readOnly = true)
	public Optional<AdminPhoto> getPhoto(long id) {
		return photos.findById(id).map(AdminPhoto::from);
	}

	// ---------- Tabs ----------

	/** Adds a tab at the end; 409 when there are already {@link #MAX_TABS}. It stays hidden on the website until it has a product. */
	public AdminGroup createGroup(GroupRequest req) {
		if (groups.count() >= MAX_TABS) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"There are already " + MAX_TABS + " tabs, the most the home page can hold. Delete one first.");
		}
		String name = req.name().trim();
		if (groups.existsByNameIgnoreCase(name)) {
			throw duplicateName(name);
		}
		ProductGroup g = new ProductGroup(name, groups.findMaxSortOrder() + 1);
		groups.saveAndFlush(g);
		AdminAudit.record("added tab " + g.getId() + " " + AdminAudit.quoted(g.getName()));
		return adminGroup(g, List.of());
	}

	public Optional<AdminGroup> renameGroup(long id, GroupRequest req) {
		Optional<ProductGroup> found = groups.findById(id);
		if (found.isEmpty()) {
			return Optional.empty();
		}
		String name = req.name().trim();
		if (groups.existsByNameIgnoreCaseAndIdNot(name, id)) {
			throw duplicateName(name);
		}
		ProductGroup g = found.get();
		String oldName = g.getName();
		g.setName(name);
		groups.flush();
		AdminAudit.record("renamed tab " + id + " " + AdminAudit.quoted(oldName) + " to " + AdminAudit.quoted(name));
		return Optional.of(adminGroup(g, photos.findByGroup_IdOrderBySortOrderAscIdAsc(id)));
	}

	/** Deletes an empty tab. False when there is no such tab; 409 when it still has products. */
	public boolean deleteGroup(long id) {
		Optional<ProductGroup> found = groups.findById(id);
		if (found.isEmpty()) {
			return false;
		}
		long count = photos.countByGroup_Id(id);
		if (count > 0) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "The tab \"" + found.get().getName() + "\" still has "
					+ count + (count == 1 ? " product" : " products") + ". Move them to another tab or delete them first.");
		}
		groups.delete(found.get());
		groups.flush();
		AdminAudit.record("deleted tab " + id + " " + AdminAudit.quoted(found.get().getName()));
		return true;
	}

	/** Puts the tabs in the given order. ids must list every tab once, or nothing changes and the answer is 409. */
	public List<AdminGroup> reorderGroups(List<Long> ids) {
		List<ProductGroup> all = groups.findAllByOrderBySortOrderAscIdAsc();
		Map<Long, ProductGroup> byId = all.stream().collect(Collectors.toMap(ProductGroup::getId, Function.identity()));
		requireSameIds(ids, byId.keySet(), "The list of tabs has changed");
		for (int i = 0; i < ids.size(); i++) {
			byId.get(ids.get(i)).setSortOrder(i + 1);
		}
		groups.flush();
		AdminAudit.record("reordered the tabs (new order: " + ids.stream().map(String::valueOf).collect(Collectors.joining(", ")) + ")");
		return list();
	}

	// ---------- Photos ----------

	/** Adds a product at the end of its tab, unless the tab already has {@link #MAX_PHOTOS_PER_TAB}. */
	public AdminPhoto createPhoto(PhotoRequest req) {
		ProductGroup group = requireGroup(req.groupId());
		requireRoomIn(group);
		requireUploadedPhoto(req.imageUrl());
		ProductPhoto p = new ProductPhoto(group, req.name().trim(), req.imageUrl(), photos.findMaxSortOrder(group.getId()) + 1);
		photos.saveAndFlush(p);
		AdminAudit.record("added product " + p.getId() + " " + AdminAudit.quoted(p.getName()) + " to tab " + AdminAudit.quoted(group.getName()));
		return AdminPhoto.from(p);
	}

	/** Changes the name, photo and/or tab; a move into a full tab is refused. Empty when there is no such product. */
	public Optional<AdminPhoto> updatePhoto(long id, PhotoRequest req) {
		Optional<ProductPhoto> found = photos.findById(id);
		if (found.isEmpty()) {
			return Optional.empty();
		}
		ProductPhoto p = found.get();
		String oldUrl = p.getImageUrl();
		String oldName = p.getName();
		String oldTab = p.getGroup().getName();
		boolean newPhoto = !oldUrl.equals(req.imageUrl());
		if (newPhoto) {
			requireUploadedPhoto(req.imageUrl());
		}
		if (!p.getGroup().getId().equals(req.groupId())) {
			ProductGroup group = requireGroup(req.groupId());
			requireRoomIn(group);
			p.setSortOrder(photos.findMaxSortOrder(group.getId()) + 1);
			p.setGroup(group);
		}
		p.setName(req.name().trim());
		p.setImageUrl(req.imageUrl());
		photos.flush();
		List<String> changed = new ArrayList<>();
		if (!oldName.equals(p.getName())) changed.add("name was " + AdminAudit.quoted(oldName));
		if (newPhoto) changed.add("new photo");
		if (!oldTab.equals(p.getGroup().getName())) changed.add("moved from tab " + AdminAudit.quoted(oldTab));
		String changes = String.join("; ", changed);
		AdminAudit.record("changed product " + id + " " + AdminAudit.quoted(p.getName()) + " in tab " + AdminAudit.quoted(p.getGroup().getName())
				+ " (" + (changes.isEmpty() ? "no changes" : changes) + ")");
		if (newPhoto) {
			deletePhotoFileIfUnused(oldUrl);
		}
		return Optional.of(AdminPhoto.from(p));
	}

	/** Removes the product and its uploaded photo. False when there is no such product. */
	public boolean deletePhoto(long id) {
		Optional<ProductPhoto> found = photos.findById(id);
		if (found.isEmpty()) {
			return false;
		}
		photos.delete(found.get());
		photos.flush();
		AdminAudit.record("deleted product " + id + " " + AdminAudit.quoted(found.get().getName()) + " from tab "
				+ AdminAudit.quoted(found.get().getGroup().getName()));
		deletePhotoFileIfUnused(found.get().getImageUrl());
		return true;
	}

	/** Puts one tab's products in the given order. ids must list every product in the tab once, or the answer is 409. */
	public Optional<List<AdminPhoto>> reorderPhotos(long groupId, List<Long> ids) {
		if (!groups.existsById(groupId)) {
			return Optional.empty();
		}
		List<ProductPhoto> inGroup = photos.findByGroup_IdOrderBySortOrderAscIdAsc(groupId);
		Map<Long, ProductPhoto> byId = inGroup.stream().collect(Collectors.toMap(ProductPhoto::getId, Function.identity()));
		requireSameIds(ids, byId.keySet(), "The products in this tab have changed");
		for (int i = 0; i < ids.size(); i++) {
			byId.get(ids.get(i)).setSortOrder(i + 1);
		}
		photos.flush();
		AdminAudit.record("reordered the products in tab " + groupId + " "
				+ AdminAudit.quoted(groups.findById(groupId).map(ProductGroup::getName).orElse(""))
				+ " (new order: " + ids.stream().map(String::valueOf).collect(Collectors.joining(", ")) + ")");
		return Optional.of(ids.stream().map(byId::get).map(AdminPhoto::from).toList());
	}

	// ---------- Helpers ----------

	private Map<Long, List<ProductPhoto>> photosByGroup() {
		// groupingBy keeps the repository's order within each tab.
		return photos.findAllByOrderBySortOrderAscIdAsc().stream()
				.collect(Collectors.groupingBy(p -> p.getGroup().getId()));
	}

	private static AdminGroup adminGroup(ProductGroup g, List<ProductPhoto> inGroup) {
		return new AdminGroup(g.getId(), g.getName(), inGroup.stream().map(AdminPhoto::from).toList(), MAX_PHOTOS_PER_TAB);
	}

	private ProductGroup requireGroup(Long id) {
		return groups.findById(id)
				.orElseThrow(() -> new InvalidFieldException("groupId", "That tab no longer exists. Reload the page and choose another."));
	}

	private void requireRoomIn(ProductGroup group) {
		if (photos.countByGroup_Id(group.getId()) >= MAX_PHOTOS_PER_TAB) {
			throw new InvalidFieldException("groupId", "The tab \"" + group.getName() + "\" already has " + MAX_PHOTOS_PER_TAB
					+ " products, the most a tab can hold. Delete one of them first, or add a new tab.");
		}
	}

	private void requireUploadedPhoto(String url) {
		if (files.findByUrl(FileKind.PRODUCT_PHOTO, url).isEmpty()) {
			throw new InvalidFieldException("imageUrl", "The uploaded photo wasn't found. Upload it again.");
		}
	}

	/** Deletes an uploaded photo once the change is saved, unless another product still shows it. */
	private void deletePhotoFileIfUnused(String url) {
		if (!photos.existsByImageUrl(url)) {
			files.deleteAfterCommit(url);
		}
	}

	/** whatChanged: the start of the 409 message, e.g. "The list of tabs has changed". */
	private static void requireSameIds(List<Long> ids, Set<Long> current, String whatChanged) {
		Set<Long> given = new HashSet<>(ids);
		if (given.size() != ids.size() || !given.equals(current)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					whatChanged + " since this page was loaded. Reload the page and try again.");
		}
	}

	private static InvalidFieldException duplicateName(String name) {
		return new InvalidFieldException("name", "There is already a tab called \"" + name + "\".");
	}
}

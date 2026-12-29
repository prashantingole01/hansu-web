package com.hansucontrols.service.site;

import com.hansucontrols.service.config.InvalidFieldException;
import com.hansucontrols.service.files.FileKind;
import com.hansucontrols.service.files.FileService;
import com.hansucontrols.service.files.LocalFileStorage;
import com.hansucontrols.service.files.TestImages;
import com.hansucontrols.service.files.TestPdfs;
import com.hansucontrols.service.site.SiteDtos.AdminPhoto;
import com.hansucontrols.service.site.SiteDtos.GroupRequest;
import com.hansucontrols.service.site.SiteDtos.PhotoRequest;
import com.hansucontrols.service.site.SiteDtos.PublicGroup;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.*;

/** Tab and product photo rules with the real file storage (in a temp folder) and a mocked database. */
@ExtendWith(OutputCaptureExtension.class)
class ProductPhotoServiceTest {


	@TempDir
	Path uploads;

	ProductGroupRepository groups = mock(ProductGroupRepository.class);
	ProductPhotoRepository photos = mock(ProductPhotoRepository.class);
	FileService files;
	ProductPhotoService service;

	ProductGroup flameproof = group(1, "Flameproof", 1);
	ProductGroup frp = group(3, "FRP", 2);

	@BeforeEach
	void setUp() throws Exception {
		files = new FileService(new LocalFileStorage("local", uploads.toString()));
		service = new ProductPhotoService(groups, photos, files);
		given(groups.findById(1L)).willReturn(Optional.of(flameproof));
		given(groups.findById(3L)).willReturn(Optional.of(frp));
		given(groups.existsById(1L)).willReturn(true);
		TransactionSynchronizationManager.initSynchronization();
	}

	@AfterEach
	void tearDown() {
		TransactionSynchronizationManager.clearSynchronization();
	}

	static ProductGroup group(long id, String name, int sortOrder) {
		ProductGroup g = new ProductGroup(name, sortOrder);
		ReflectionTestUtils.setField(g, "id", id);
		return g;
	}

	static ProductPhoto photo(long id, ProductGroup group, String imageUrl, int sortOrder) {
		ProductPhoto p = new ProductPhoto(group, "Product " + id, imageUrl, sortOrder);
		ReflectionTestUtils.setField(p, "id", id);
		return p;
	}

	String upload() throws Exception {
		return files.store(FileKind.PRODUCT_PHOTO, new MockMultipartFile("file", "p.png", "image/png", TestImages.SMALL_PNG)).url();
	}

	boolean exists(String url) {
		return files.findByUrl(FileKind.PRODUCT_PHOTO, url).isPresent();
	}

	static void commit() {
		TransactionSynchronizationUtils.triggerAfterCommit();
	}

	// ---------- Reading ----------

	@Test
	void publicListLeavesOutEmptyTabsAndKeepsOrder() {
		ProductGroup empty = group(2, "Weatherproof", 2);
		given(groups.findAllByOrderBySortOrderAscIdAsc()).willReturn(List.of(flameproof, empty, frp));
		given(photos.findAllByOrderBySortOrderAscIdAsc()).willReturn(List.of(
				photo(10, flameproof, "/products/a.webp", 1), photo(30, frp, "/products/c.webp", 1), photo(11, flameproof, "/products/b.webp", 2)));

		List<PublicGroup> result = service.publicGroups();

		assertThat(result).extracting(PublicGroup::name).containsExactly("Flameproof", "FRP");
		assertThat(result.get(0).photos()).extracting(p -> p.id()).containsExactly(10L, 11L);
		assertThat(service.list()).hasSize(3);
	}

	// ---------- Tabs ----------

	@Test
	void newTabGoesAtTheEndWithATrimmedName() {
		given(groups.findMaxSortOrder()).willReturn(3);
		given(groups.saveAndFlush(any())).willAnswer(inv -> {
			ProductGroup g = inv.getArgument(0);
			ReflectionTestUtils.setField(g, "id", 4L);
			return g;
		});

		service.createGroup(new GroupRequest("  Explosion Proof "));

		ArgumentCaptor<ProductGroup> saved = ArgumentCaptor.forClass(ProductGroup.class);
		verify(groups).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getName()).isEqualTo("Explosion Proof");
		assertThat(saved.getValue().getSortOrder()).isEqualTo(4);
	}

	@Test
	void theHomePageHoldsAtMostTenTabs() {
		given(groups.saveAndFlush(any())).willAnswer(inv -> {
			ProductGroup g = inv.getArgument(0);
			ReflectionTestUtils.setField(g, "id", 10L);
			return g;
		});
		given(groups.count()).willReturn(9L);
		service.createGroup(new GroupRequest("The 10th"));

		given(groups.count()).willReturn(10L);
		assertThatThrownBy(() -> service.createGroup(new GroupRequest("The 11th")))
				.isInstanceOfSatisfying(ResponseStatusException.class, e -> {
					assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
					assertThat(e.getReason()).isEqualTo("There are already 10 tabs, the most the home page can hold. Delete one first.");
				});
		verify(groups, times(1)).saveAndFlush(any());
	}

	@Test
	void tabNamesMustBeUnique() {
		given(groups.existsByNameIgnoreCase("frp")).willReturn(true);
		given(groups.existsByNameIgnoreCaseAndIdNot("Flameproof", 3L)).willReturn(true);

		assertThatThrownBy(() -> service.createGroup(new GroupRequest("frp")))
				.isInstanceOfSatisfying(InvalidFieldException.class, e -> assertThat(e.getField()).isEqualTo("name"));
		assertThatThrownBy(() -> service.renameGroup(3, new GroupRequest("Flameproof")))
				.isInstanceOf(InvalidFieldException.class);
		verify(groups, never()).saveAndFlush(any());
		assertThat(frp.getName()).isEqualTo("FRP");
	}

	@Test
	void renamingATabToItsOwnNameWithOtherCaseIsAllowed() {
		service.renameGroup(3, new GroupRequest("Frp"));

		assertThat(frp.getName()).isEqualTo("Frp");
	}

	@Test
	void onlyEmptyTabsCanBeDeleted() {
		given(photos.countByGroup_Id(1L)).willReturn(2L);

		assertThatThrownBy(() -> service.deleteGroup(1))
				.isInstanceOfSatisfying(ResponseStatusException.class, e -> {
					assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
					assertThat(e.getReason()).contains("still has 2 products");
				});
		verify(groups, never()).delete(any());

		assertThat(service.deleteGroup(3)).isTrue();
		verify(groups).delete(frp);
		assertThat(service.deleteGroup(99)).isFalse();
	}

	@Test
	void reorderTabs() {
		given(groups.findAllByOrderBySortOrderAscIdAsc()).willReturn(List.of(flameproof, frp));

		service.reorderGroups(List.of(3L, 1L));

		assertThat(frp.getSortOrder()).isEqualTo(1);
		assertThat(flameproof.getSortOrder()).isEqualTo(2);
		assertThatThrownBy(() -> service.reorderGroups(List.of(3L)))
				.isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
		assertThatThrownBy(() -> service.reorderGroups(List.of(3L, 3L)))
				.isInstanceOf(ResponseStatusException.class);
	}

	// ---------- Photos ----------

	@Test
	void newPhotoGoesAtTheEndOfItsTab() throws Exception {
		String url = upload();
		given(photos.findMaxSortOrder(3L)).willReturn(5);
		given(photos.saveAndFlush(any())).willAnswer(inv -> {
			ProductPhoto p = inv.getArgument(0);
			ReflectionTestUtils.setField(p, "id", 40L);
			return p;
		});

		AdminPhoto created = service.createPhoto(new PhotoRequest(3L, " FRP Isolator ", url));

		assertThat(created.id()).isEqualTo(40);
		assertThat(created.groupId()).isEqualTo(3);
		assertThat(created.name()).isEqualTo("FRP Isolator");
		ArgumentCaptor<ProductPhoto> saved = ArgumentCaptor.forClass(ProductPhoto.class);
		verify(photos).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getSortOrder()).isEqualTo(6);
	}

	@Test
	void newPhotoNeedsAnUploadedPhotoAndAnExistingTab() throws Exception {
		String catalogue = files.store(FileKind.CATALOGUE, new MockMultipartFile("file", "c.pdf", "application/pdf",
				TestPdfs.SIMPLE)).url();

		for (String bad : List.of("/products/flp-break-glass.webp", catalogue, "/api/files/photos/0a1b2c3d-0000-4000-8000-00000000abcd.png")) {
			assertThatThrownBy(() -> service.createPhoto(new PhotoRequest(1L, "X", bad)))
					.isInstanceOfSatisfying(InvalidFieldException.class, e -> assertThat(e.getField()).isEqualTo("imageUrl"));
		}
		String url = upload();
		assertThatThrownBy(() -> service.createPhoto(new PhotoRequest(99L, "X", url)))
				.isInstanceOfSatisfying(InvalidFieldException.class, e -> assertThat(e.getField()).isEqualTo("groupId"));
		verify(photos, never()).saveAndFlush(any());
	}

	@Test
	void aFullTabTakesNoNewProductsButItsProductsCanStillBeEdited() throws Exception {
		String url = upload();
		given(photos.saveAndFlush(any())).willAnswer(inv -> {
			ProductPhoto p = inv.getArgument(0);
			ReflectionTestUtils.setField(p, "id", 40L);
			return p;
		});
		given(photos.countByGroup_Id(3L)).willReturn(29L);
		service.createPhoto(new PhotoRequest(3L, "The 30th", url));

		given(photos.countByGroup_Id(3L)).willReturn(30L);
		assertThatThrownBy(() -> service.createPhoto(new PhotoRequest(3L, "The 31st", url)))
				.isInstanceOfSatisfying(InvalidFieldException.class, e -> {
					assertThat(e.getField()).isEqualTo("groupId");
					assertThat(e).hasMessage("The tab \"FRP\" already has 30 products, the most a tab can hold. "
							+ "Delete one of them first, or add a new tab.");
				});
		verify(photos, times(1)).saveAndFlush(any());

		given(photos.findById(10L)).willReturn(Optional.of(photo(10, frp, url, 4)));
		assertThat(service.updatePhoto(10, new PhotoRequest(3L, "Renamed", url))).hasValueSatisfying(p -> assertThat(p.name()).isEqualTo("Renamed"));
	}

	@Test
	void keepingASeededPhotoWhileRenamingIsAllowed() {
		ProductPhoto p = photo(10, flameproof, "/products/flp-break-glass.webp", 4);
		given(photos.findById(10L)).willReturn(Optional.of(p));

		service.updatePhoto(10, new PhotoRequest(1L, "Flameproof Break Glass Unit", "/products/flp-break-glass.webp"));

		assertThat(p.getName()).isEqualTo("Flameproof Break Glass Unit");
		assertThat(p.getSortOrder()).isEqualTo(4);
		assertThat(TransactionSynchronizationManager.getSynchronizations()).as("only the change-log line; no file deleted").hasSize(1);
	}

	@Test
	void replacingAPhotoDeletesTheOldUploadAfterCommit() throws Exception {
		String oldUrl = upload();
		String newUrl = upload();
		ProductPhoto p = photo(10, flameproof, oldUrl, 1);
		given(photos.findById(10L)).willReturn(Optional.of(p));

		service.updatePhoto(10, new PhotoRequest(1L, "Product 10", newUrl));

		assertThat(p.getImageUrl()).isEqualTo(newUrl);
		assertThat(exists(oldUrl)).isTrue();
		commit();
		assertThat(exists(oldUrl)).isFalse();
		assertThat(exists(newUrl)).isTrue();
	}

	@Test
	void movingToAnotherTabPutsItAtTheEnd(CapturedOutput log) {
		ProductPhoto p = photo(10, flameproof, "/products/a.webp", 2);
		given(photos.findById(10L)).willReturn(Optional.of(p));
		given(photos.findMaxSortOrder(3L)).willReturn(3);

		AdminPhoto moved = service.updatePhoto(10, new PhotoRequest(3L, "Product 10", "/products/a.webp")).orElseThrow();

		assertThat(moved.groupId()).isEqualTo(3);
		assertThat(p.getSortOrder()).isEqualTo(4);
		commit();
		assertThat(log.getOut()).contains("changed product 10 \"Product 10\"", "(moved from tab \"" + flameproof.getName() + "\")");
	}

	@Test
	void movingIntoAFullTabIsRefused() {
		ProductPhoto p = photo(10, flameproof, "/products/a.webp", 2);
		given(photos.findById(10L)).willReturn(Optional.of(p));
		given(photos.countByGroup_Id(3L)).willReturn(30L);

		assertThatThrownBy(() -> service.updatePhoto(10, new PhotoRequest(3L, "Product 10", "/products/a.webp")))
				.isInstanceOfSatisfying(InvalidFieldException.class, e -> assertThat(e.getField()).isEqualTo("groupId"));
		assertThat(p.getGroup()).isSameAs(flameproof);
		assertThat(p.getSortOrder()).isEqualTo(2);
	}

	@Test
	void deletingAPhotoDeletesItsUploadUnlessAnotherProductUsesIt() throws Exception {
		String url = upload();
		ProductPhoto p = photo(10, flameproof, url, 1);
		given(photos.findById(10L)).willReturn(Optional.of(p));
		given(photos.existsByImageUrl(url)).willReturn(true, false);

		assertThat(service.deletePhoto(10)).isTrue();
		commit();
		assertThat(exists(url)).as("another product still shows it").isTrue();

		assertThat(service.deletePhoto(10)).isTrue();
		commit();
		assertThat(exists(url)).isFalse();

		assertThat(service.deletePhoto(99)).isFalse();
	}

	@Test
	void reorderPhotosWithinATab() {
		ProductPhoto a = photo(10, flameproof, "/products/a.webp", 1);
		ProductPhoto b = photo(11, flameproof, "/products/b.webp", 2);
		given(photos.findByGroup_IdOrderBySortOrderAscIdAsc(1L)).willReturn(List.of(a, b));

		List<AdminPhoto> result = service.reorderPhotos(1, List.of(11L, 10L)).orElseThrow();

		assertThat(result).extracting(AdminPhoto::id).containsExactly(11L, 10L);
		assertThat(b.getSortOrder()).isEqualTo(1);
		assertThat(a.getSortOrder()).isEqualTo(2);
		assertThatThrownBy(() -> service.reorderPhotos(1, List.of(10L, 12L)))
				.isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
		assertThat(service.reorderPhotos(99, List.of())).isEmpty();
	}
}

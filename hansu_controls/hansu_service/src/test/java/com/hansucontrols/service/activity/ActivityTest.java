package com.hansucontrols.service.activity;

import com.hansucontrols.service.activity.Activity.Action;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class ActivityTest {

	@AfterEach
	void tearDown() {
		ActivityDrafts.clear();
	}

	@Test
	void collectsWhatTheServiceSays() {
		ActivityDrafts.start("PUT", "/api/admin/catalogues/12");
		Activity.describe(Action.CHANGE, "catalogue", 12L, "Junction Boxes, 2027");
		Activity.changed("title", "Junction Boxes", "Junction Boxes, 2027");
		Activity.changed("PDF", "/api/files/catalogues/a.pdf (240 KB)", "/api/files/catalogues/a.pdf (240 KB)");
		Activity.changed("phone numbers", List.of("98215 50302"), List.of("98215 50302", "022 2769 1234"));

		assertThat(ActivityDrafts.action()).isEqualTo("CHANGE");
		assertThat(ActivityDrafts.targetId()).isEqualTo(12L);
		assertThat(ActivityDrafts.changes()).as("unchanged values are left out").containsOnlyKeys("title", "phone numbers");
		assertThat(ActivityDrafts.changes().get("title")).containsExactly(Map.entry("old", "Junction Boxes"), Map.entry("new", "Junction Boxes, 2027"));
		assertThat(ActivityDrafts.changes().get("phone numbers").get("new")).isEqualTo("98215 50302, 022 2769 1234");
	}

	@Test
	void valuesAreCutToKeepRowsSmall() {
		ActivityDrafts.start("PUT", "/api/admin/company");
		Activity.changed("address", null, "x".repeat(1000));
		assertThat(ActivityDrafts.changes().get("address").get("new")).hasSize(Activity.MAX_VALUE + 1).endsWith("…");
		assertThat(ActivityDrafts.changes().get("address").get("old")).isNull();
	}

	@Test
	void keepsReplacedUploadsButNotTheSitesOwnFiles() {
		MockHttpServletRequest request = ActivityDrafts.start("PUT", "/api/admin/product-photos/4");
		assertThat(Activity.keepFile("/api/files/photos/0a1b2c3d-0000-4000-8000-00000000abcd.jpg")).isTrue();
		assertThat(Activity.keepFile("/products/flp-break-glass.webp")).as("a frontend file, not an upload").isFalse();
		assertThat(ActivityDrafts.keptFiles()).containsExactly("/api/files/photos/0a1b2c3d-0000-4000-8000-00000000abcd.jpg");
		assertThat(request).isNotNull();
	}

	@Test
	void outsideAnAdminRequestNothingHappens() {
		assertThatCode(() -> {
			Activity.describe(Action.ADD, "tab", null, "FRP");
			Activity.changed("name", null, "FRP");
		}).doesNotThrowAnyException();
		assertThat(Activity.keepFile("/api/files/photos/0a1b2c3d-0000-4000-8000-00000000abcd.jpg"))
				.as("not kept, so the caller deletes it as before").isFalse();
	}
}

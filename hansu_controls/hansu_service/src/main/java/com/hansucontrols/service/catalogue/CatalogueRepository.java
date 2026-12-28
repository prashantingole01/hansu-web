package com.hansucontrols.service.catalogue;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface CatalogueRepository extends JpaRepository<Catalogue, Long> {

	/** All catalogues in page order. */
	List<Catalogue> findAllByOrderBySortOrderAscIdAsc();

	/** Highest sort_order in use, or 0 when there are no catalogues. */
	@Query("select coalesce(max(c.sortOrder), 0) from Catalogue c")
	int findMaxSortOrder();

	boolean existsByFileUrl(String fileUrl);
}

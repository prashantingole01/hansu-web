package com.hansucontrols.service.site;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ProductGroupRepository extends JpaRepository<ProductGroup, Long> {

	/** All tabs in page order. */
	List<ProductGroup> findAllByOrderBySortOrderAscIdAsc();

	/** Highest sort_order in use, or 0 when there are no tabs. */
	@Query("select coalesce(max(g.sortOrder), 0) from ProductGroup g")
	int findMaxSortOrder();

	boolean existsByNameIgnoreCase(String name);

	boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);
}

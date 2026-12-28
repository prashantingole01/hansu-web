package com.hansucontrols.service.site;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ProductPhotoRepository extends JpaRepository<ProductPhoto, Long> {

	/** Every photo, in order within its tab. */
	List<ProductPhoto> findAllByOrderBySortOrderAscIdAsc();

	/** One tab's photos in page order. */
	List<ProductPhoto> findByGroup_IdOrderBySortOrderAscIdAsc(Long groupId);

	/** Highest sort_order in the tab, or 0 when it is empty. */
	@Query("select coalesce(max(p.sortOrder), 0) from ProductPhoto p where p.group.id = :groupId")
	int findMaxSortOrder(@Param("groupId") Long groupId);

	long countByGroup_Id(Long groupId);

	boolean existsByImageUrl(String imageUrl);
}

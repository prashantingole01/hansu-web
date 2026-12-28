package com.hansucontrols.service.product;

import com.hansucontrols.service.product.ProductDtos.ProductSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

	/** Active products; each filter is an exact match and null means "any". */
	@Query("""
			select new com.hansucontrols.service.product.ProductDtos$ProductSummary(p.code, p.name, p.material, p.description)
			from Product p
			where p.active = true
			  and (:material is null or p.material = :material)
			  and (:description is null or p.description = :description)
			order by p.code
			""")
	List<ProductSummary> filter(@Param("material") String material, @Param("description") String description);

	@Query("select distinct p.material from Product p where p.active = true order by p.material")
	List<String> findMaterials();

	/** Distinct descriptions of active products, limited to one material when given. */
	@Query("""
			select distinct p.description from Product p
			where p.active = true and p.description is not null
			  and (:material is null or p.material = :material)
			order by p.description
			""")
	List<String> findDescriptions(@Param("material") String material);

	Optional<Product> findByCodeAndActiveTrue(String code);

	/** Any product, active or not (admin use). */
	Optional<Product> findByCode(String code);

	boolean existsByCode(String code);

	boolean existsByDatasheetUrl(String datasheetUrl);

	boolean existsByDrawingUrl(String drawingUrl);
}

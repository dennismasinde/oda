package io.madden.catalog;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    List<Product> findByActiveTrue(Sort sort);
    List<Product> findByActiveTrueAndCategory(Category category, Sort sort);

    @Query("select p from Product p where p.active = true and (lower(p.name) like concat('%', :q, '%') "
            + "or lower(coalesce(p.brand, '')) like concat('%', :q, '%') "
            + "or lower(coalesce(p.tags, '')) like concat('%', :q, '%') "
            + "or lower(coalesce(p.description, '')) like concat('%', :q, '%'))")
    List<Product> search(@Param("q") String q, Sort sort);

    @Query("select p from Product p where p.active = true and p.category = :c and (lower(p.name) like concat('%', :q, '%') "
            + "or lower(coalesce(p.brand, '')) like concat('%', :q, '%') "
            + "or lower(coalesce(p.tags, '')) like concat('%', :q, '%') "
            + "or lower(coalesce(p.description, '')) like concat('%', :q, '%'))")
    List<Product> searchInCategory(@Param("q") String q, @Param("c") Category category, Sort sort);

    long countByCategory(Category category);

    @Query("select p.category.id, count(p) from Product p group by p.category.id")
    List<Object[]> countsByCategory();

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Product p set p.category = :to where p.category = :from")
    int reassignCategory(@Param("from") Category from, @Param("to") Category to);

    boolean existsBySku(String sku);
    Optional<Product> findBySku(String sku);

    /** Atomic: only takes stock if enough is on the shelf, so two buyers can never both get the last bottle. */
    @Modifying(flushAutomatically = true)
    @Query("update Product p set p.stock = p.stock - :qty where p.id = :id and p.stock >= :qty")
    int removeIfAvailable(@Param("id") Long id, @Param("qty") int qty);

    @Modifying(flushAutomatically = true)
    @Query("update Product p set p.stock = p.stock + :delta where p.id = :id")
    int adjustStock(@Param("id") Long id, @Param("delta") int delta);

    @Query("select p.stock from Product p where p.id = :id")
    Integer stockOf(@Param("id") Long id);

    @Query("select p.lowStockThreshold from Product p where p.id = :id")
    Integer thresholdOf(@Param("id") Long id);

    @Query("select p.name from Product p where p.id = :id")
    String nameOf(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id = :id")
    Optional<Product> lockById(@Param("id") Long id);

    /** Published products at or below their reorder level, emptiest first. */
    @Query("select p from Product p where p.active = true and p.stock <= p.lowStockThreshold order by p.stock, p.name")
    List<Product> findLowStock();
}

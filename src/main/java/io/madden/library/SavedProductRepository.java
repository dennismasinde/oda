package io.madden.library;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SavedProductRepository extends JpaRepository<SavedProduct, Long> {
    List<SavedProduct> findByCustomerSubOrderByIdDesc(String customerSub);
    boolean existsByCustomerSubAndProductId(String customerSub, long productId);
    void deleteByCustomerSubAndProductId(String customerSub, long productId);
}

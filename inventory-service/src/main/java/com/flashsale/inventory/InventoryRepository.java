package com.flashsale.inventory;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface InventoryRepository extends JpaRepository<Inventory, Long> {

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(value = """
            INSERT INTO inventory (product_id, available) VALUES (:productId, :quantity)
            ON CONFLICT (product_id) DO UPDATE SET available = :quantity, updated_at = now()
            """, nativeQuery = true)
    void setStock(@Param("productId") Long productId, @Param("quantity") int quantity);

    // Check and update in one SQL statement, so concurrent requests cannot drive stock negative
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(value = """
            UPDATE inventory
            SET available = available - :quantity, reserved = reserved + :quantity, updated_at = now()
            WHERE product_id = :productId AND available >= :quantity
            """, nativeQuery = true)
    int reserve(@Param("productId") Long productId, @Param("quantity") int quantity);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(value = """
            UPDATE inventory
            SET available = available + :quantity, reserved = reserved - :quantity, updated_at = now()
            WHERE product_id = :productId AND reserved >= :quantity
            """, nativeQuery = true)
    int release(@Param("productId") Long productId, @Param("quantity") int quantity);

    @Query(value = """
            SELECT COUNT(*) FROM reservation
            WHERE order_id = :orderId AND product_id = :productId AND quantity = :quantity
            """, nativeQuery = true)
    long countReservation(@Param("orderId") Long orderId, @Param("productId") Long productId,
                          @Param("quantity") int quantity);

    @Transactional
    @Modifying
    @Query(value = "INSERT INTO reservation (order_id, product_id, quantity) VALUES (:orderId, :productId, :quantity)",
            nativeQuery = true)
    void recordReservation(@Param("orderId") Long orderId, @Param("productId") Long productId,
                           @Param("quantity") int quantity);

    interface ReservedItem {
        Long getProductId();
        int getQuantity();
    }

    @Query(value = "SELECT product_id AS productId, quantity AS quantity FROM reservation WHERE order_id = :orderId",
            nativeQuery = true)
    Optional<ReservedItem> findReservation(@Param("orderId") Long orderId);

    @Transactional
    @Modifying
    @Query(value = "DELETE FROM reservation WHERE order_id = :orderId", nativeQuery = true)
    int deleteReservation(@Param("orderId") Long orderId);
}

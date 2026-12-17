package com.example.farmFeed.repository;

import com.example.farmFeed.entity.VendorInventory;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface VendorInventoryRepository extends JpaRepository<VendorInventory, Long> {

    /**
     * Get all inventory items for a specific vendor
     */
    List<VendorInventory> findByVendorIdAndIsActiveTrue(Long vendorId);

    /**
     * Get a specific inventory item for a vendor
     */
    Optional<VendorInventory> findByVendorIdAndFertilizerId(Long vendorId, Long fertilizerId);

    Optional<VendorInventory> findByVendorIdAndFertilizerIdAndIsActiveTrue(Long vendorId, Long fertilizerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT inventory FROM VendorInventory inventory WHERE inventory.vendorId = :vendorId AND inventory.fertilizerId = :fertilizerId AND inventory.isActive = true")
    Optional<VendorInventory> findActiveOfferForUpdate(
            @Param("vendorId") Long vendorId,
            @Param("fertilizerId") Long fertilizerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT inventory FROM VendorInventory inventory WHERE inventory.vendorId = :vendorId AND inventory.fertilizerId = :fertilizerId")
    Optional<VendorInventory> findOfferForUpdate(
            @Param("vendorId") Long vendorId,
            @Param("fertilizerId") Long fertilizerId);

    List<VendorInventory> findByIsActiveTrue();

    /**
     * Check if vendor already has this fertilizer in inventory
     */
    boolean existsByVendorIdAndFertilizerId(Long vendorId, Long fertilizerId);

    /**
     * Get all vendors selling a specific fertilizer
     */
    List<VendorInventory> findByFertilizerIdAndIsActiveTrue(Long fertilizerId);

    /**
     * Get deleted inventory items (soft delete)
     */
    List<VendorInventory> findByVendorIdAndIsActiveFalse(Long vendorId);
}

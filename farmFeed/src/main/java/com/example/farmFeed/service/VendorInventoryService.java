package com.example.farmFeed.service;

import com.example.farmFeed.entity.VendorInventory;
import com.example.farmFeed.entity.Product;
import com.example.farmFeed.entity.Vendor;
import com.example.farmFeed.repository.VendorInventoryRepository;
import com.example.farmFeed.repository.VendorRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.HashMap;
import java.util.ArrayList;

@Service
public class VendorInventoryService {

    @Autowired
    private VendorInventoryRepository repository;

    @Autowired
    private FertilizerService fertilizerService;

    @Autowired
    private VendorRepository vendorRepository;

    @Autowired
    private ProductService productService;

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getCatalogOffers() {
        List<Product> products = productService.getAllProducts();
        List<VendorInventory> activeInventory = repository.findByIsActiveTrue();

        Map<Long, List<VendorInventory>> inventoryByProduct = new HashMap<>();
        for (VendorInventory inventory : activeInventory) {
            inventoryByProduct.computeIfAbsent(inventory.getFertilizerId(), ignored -> new ArrayList<>())
                    .add(inventory);
        }

        List<Long> vendorIds = activeInventory.stream()
                .map(VendorInventory::getVendorId)
                .distinct()
                .toList();
        Map<Long, Vendor> vendorsById = vendorRepository.findAllById(vendorIds).stream()
                .collect(java.util.stream.Collectors.toMap(Vendor::getId, vendor -> vendor));

        List<Map<String, Object>> catalog = new ArrayList<>();
        for (Product product : products) {
            List<Map<String, Object>> offers = new ArrayList<>();
            for (VendorInventory inventory : inventoryByProduct.getOrDefault(product.getId(), List.of())) {
                Vendor vendor = vendorsById.get(inventory.getVendorId());
                if (vendor == null || !Boolean.TRUE.equals(vendor.getIsActive())) {
                    continue;
                }

                Map<String, Object> offer = new HashMap<>();
                offer.put("vendorId", inventory.getVendorId());
                offer.put("vendorName", vendor.getShopName());
                offer.put("price", inventory.getVendorPrice());
                offer.put("stock", inventory.getQuantityInStock());
                offers.add(offer);
            }

            Map<String, Object> item = new HashMap<>();
            item.put("id", product.getId());
            item.put("name", product.getName());
            item.put("description", product.getDescription());
            item.put("category", product.getCategory());
            item.put("subcategory", product.getSubcategory());
            item.put("price", product.getPrice());
            item.put("stockQuantity", product.getStockQuantity());
            item.put("imageUrl", product.getImageUrl());
            item.put("rating", product.getRating());
            item.put("totalReviews", product.getTotalReviews());
            item.put("offers", offers);
            catalog.add(item);
        }

        return catalog;
    }

    @Transactional
    public VendorInventory addToInventory(Long vendorId, Long fertilizerId, Double vendorPrice, Integer quantity) {
        try {
            if (vendorId == null || fertilizerId == null) {
                throw new IllegalArgumentException("Vendor and product are required");
            }
            if (vendorPrice == null || vendorPrice <= 0) {
                throw new IllegalArgumentException("Vendor price must be greater than zero");
            }
            if (quantity == null || quantity < 0) {
                throw new IllegalArgumentException("Stock quantity cannot be negative");
            }
            if (productService.getProductById(fertilizerId).isEmpty()) {
                throw new IllegalArgumentException("Product not found");
            }

            Optional<VendorInventory> existing = repository.findByVendorIdAndFertilizerId(vendorId, fertilizerId);

            if (existing.isPresent()) {
                VendorInventory item = existing.get();
                item.setVendorPrice(vendorPrice);
                item.setQuantityInStock(item.getQuantityInStock() + quantity);
                item.setIsActive(true);
                return repository.save(item);
            }

            VendorInventory newItem = VendorInventory.builder()
                    .vendorId(vendorId)
                    .fertilizerId(fertilizerId)
                    .vendorPrice(vendorPrice)
                    .quantityInStock(quantity)
                    .isActive(true)
                    .build();

            return repository.save(newItem);
        } catch (Exception e) {
            throw new RuntimeException("Failed to add to inventory: " + e.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getVendorInventory(Long vendorId) {
        try {
            List<VendorInventory> items = repository.findByVendorIdAndIsActiveTrue(vendorId);
            
            if (items.isEmpty()) {
                return new ArrayList<>();
            }

                List<Long> fertIds = items.stream()
                    .map(VendorInventory::getFertilizerId)
                    .distinct()
                    .toList();

            List<Map<String, Object>> allFerts = fertilizerService.getFertilizersByIds(fertIds);
            
            Map<String, Map<String, Object>> fertMap = new HashMap<>();
            for (Map<String, Object> fert : allFerts) {
                Object fertIdObj = fert.get("fertilizer_id");
                if (fertIdObj != null) {
                    fertMap.put(fertIdObj.toString(), fert);
                }
            }

            List<Map<String, Object>> result = new ArrayList<>();
            for (VendorInventory item : items) {
                Map<String, Object> data = fertMap.get(String.valueOf(item.getFertilizerId()));
                
                if (data != null) {
                    Map<String, Object> inv = new HashMap<>(data);
                    inv.put("inventory_id", item.getId());
                    inv.put("fertilizer_id", item.getFertilizerId());
                    inv.put("vendor_price", item.getVendorPrice());
                    inv.put("quantity_in_stock", item.getQuantityInStock());
                    inv.put("base_price", data.get("price"));
                    inv.put("added_at", item.getAddedAt());
                    result.add(inv);
                }
            }

            return result;
        } catch (Exception e) {
            throw new RuntimeException("Failed to fetch inventory: " + e.getMessage());
        }
    }

    @Transactional
    public VendorInventory updateInventoryItem(Long vendorId, Long fertilizerId, Double newPrice, Integer newQuantity) {
        try {
            if (newPrice != null && newPrice <= 0) {
                throw new IllegalArgumentException("Vendor price must be greater than zero");
            }
            if (newQuantity != null && newQuantity < 0) {
                throw new IllegalArgumentException("Stock quantity cannot be negative");
            }
            if (newPrice == null && newQuantity == null) {
                throw new IllegalArgumentException("At least one inventory value is required");
            }

            Optional<VendorInventory> item = repository.findByVendorIdAndFertilizerId(vendorId, fertilizerId);

            if (item.isEmpty()) {
                throw new RuntimeException("Inventory item not found");
            }

            VendorInventory updated = item.get();
            if (newPrice != null) updated.setVendorPrice(newPrice);
            if (newQuantity != null) updated.setQuantityInStock(newQuantity);

            return repository.save(updated);
        } catch (Exception e) {
            throw new RuntimeException("Failed to update inventory: " + e.getMessage());
        }
    }

    @Transactional
    public boolean removeFromInventory(Long vendorId, Long fertilizerId) {
        try {
            Optional<VendorInventory> item = repository.findByVendorIdAndFertilizerId(vendorId, fertilizerId);

            if (item.isEmpty()) {
                throw new RuntimeException("Inventory item not found");
            }

            VendorInventory removed = item.get();
            removed.setIsActive(false);
            repository.save(removed);

            return true;
        } catch (Exception e) {
            throw new RuntimeException("Failed to remove from inventory: " + e.getMessage());
        }
    }

    /**
     * Get stock analysis for vendor
     */
    public Map<String, Object> getStockAnalysis(Long vendorId) {
        List<VendorInventory> items = repository.findByVendorIdAndIsActiveTrue(vendorId);
        
        long totalItems = items.size();
        long lowStock = items.stream().filter(i -> i.getQuantityInStock() > 0 && i.getQuantityInStock() < 10).count();
        long outOfStock = items.stream().filter(i -> i.getQuantityInStock() <= 0).count();
        double avgPrice = items.stream().mapToDouble(VendorInventory::getVendorPrice).average().orElse(0.0);
        double maxPrice = items.stream().mapToDouble(VendorInventory::getVendorPrice).max().orElse(0.0);
        
        Map<String, Object> analysis = new HashMap<>();
        analysis.put("totalItems", totalItems);
        analysis.put("lowStockCount", lowStock);
        analysis.put("outOfStockCount", outOfStock);
        analysis.put("averagePrice", Math.round(avgPrice * 100.0) / 100.0);
        analysis.put("maxPrice", maxPrice);
        
        return analysis;
    }

    /**
     * Check if vendor already has a fertilizer
     */
    public boolean hasInventoryItem(Long vendorId, Long fertilizerId) {
        return repository.existsByVendorIdAndFertilizerId(vendorId, fertilizerId);
    }

    /**
     * Get total inventory count for vendor
     */
    public long getInventoryCount(Long vendorId) {
        return repository.findByVendorIdAndIsActiveTrue(vendorId).size();
    }
}

package com.example.farmFeed.service;

import com.example.farmFeed.entity.Cart;
import com.example.farmFeed.entity.Product;
import com.example.farmFeed.entity.Vendor;
import com.example.farmFeed.entity.VendorInventory;
import com.example.farmFeed.repository.CartRepository;
import com.example.farmFeed.repository.ProductRepository;
import com.example.farmFeed.repository.FertilizerRepository;
import com.example.farmFeed.repository.VendorInventoryRepository;
import com.example.farmFeed.repository.VendorRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Base64;

import java.util.*;

@Service
public class CartService {

    private static final Logger logger = LoggerFactory.getLogger(CartService.class);

    @Autowired
    private CartRepository cartRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private FertilizerRepository fertilizerRepository;

    @Autowired
    private VendorInventoryRepository vendorInventoryRepository;

    @Autowired
    private VendorRepository vendorRepository;

    /**
     * Add item to cart
     */
    @Transactional
    public Cart addToCart(Long farmerId, Long productId, Long vendorId, Integer quantity) {
        logger.info("Adding product {} to cart for farmer {}", productId, farmerId);
        if (quantity == null || quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be greater than 0");
        }
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new IllegalArgumentException("Product not found"));
        VendorInventory offer = vendorInventoryRepository
                .findByVendorIdAndFertilizerIdAndIsActiveTrue(vendorId, productId)
                .orElseThrow(() -> new IllegalArgumentException("This seller does not currently offer the product"));
        int availableStock = offer.getQuantityInStock() != null ? offer.getQuantityInStock() : 0;

        Optional<Cart> existingCart = cartRepository.findByFarmerIdAndProductIdAndVendorId(farmerId, productId, vendorId);
        
        if (existingCart.isPresent()) {
            Cart cart = existingCart.get();
            int newQuantity = cart.getQuantity() + quantity;
            if (newQuantity > availableStock) {
                throw new IllegalArgumentException("Requested quantity (" + newQuantity + ") exceeds available stock (" + availableStock + ")");
            }
            cart.setQuantity(newQuantity);
            return cartRepository.save(cart);
        }

        if (quantity > availableStock) {
            throw new IllegalArgumentException("Requested quantity (" + quantity + ") exceeds available stock (" + availableStock + ")");
        }
        
        Cart newCart = Cart.builder()
                .farmerId(farmerId)
                .productId(productId)
                .vendorId(vendorId)
                .quantity(quantity)
                .build();
        
        return cartRepository.save(newCart);
    }

    /**
     * Get cart items for farmer
     */
    @Transactional(readOnly = true)
    public List<Cart> getCartItems(Long farmerId) {
        logger.info("Fetching cart items for farmer: {}", farmerId);
        return cartRepository.getCartByFarmer(farmerId);
    }

    /**
     * Get cart with product details
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> getCartWithDetails(Long farmerId) {
        logger.info("Fetching cart with details for farmer: {}", farmerId);
        
        List<Cart> cartItems = cartRepository.getCartByFarmer(farmerId);
        List<Map<String, Object>> cartDetails = new ArrayList<>();
        
        for (Cart item : cartItems) {
            Optional<Product> product = productRepository.findById(item.getProductId());
            if (product.isPresent()) {
                Product p = product.get();
                Map<String, Object> cartDetail = new HashMap<>();
                cartDetail.put("cartId", item.getId());
                
                // Create a product map with base64 encoded image or URL
                Map<String, Object> productMap = new HashMap<>();
                productMap.put("id", p.getId());
                productMap.put("name", p.getName());
                productMap.put("description", p.getDescription());
                productMap.put("category", p.getCategory());
                Optional<VendorInventory> offer = vendorInventoryRepository
                        .findByVendorIdAndFertilizerIdAndIsActiveTrue(item.getVendorId(), item.getProductId());
                Double unitPrice = offer.map(VendorInventory::getVendorPrice).orElse(0.0);
                productMap.put("price", unitPrice);
                productMap.put("stock", offer.map(VendorInventory::getQuantityInStock).orElse(0));
                productMap.put("vendorId", item.getVendorId());
                productMap.put("available", offer.isPresent());
                productMap.put("vendorName", offer.isPresent()
                        ? vendorRepository.findById(item.getVendorId()).map(Vendor::getShopName).orElse("Seller")
                        : "Unavailable seller");
                productMap.put("rating", p.getRating());
                productMap.put("total_reviews", p.getTotalReviews());
                productMap.put("image_url", p.getImageUrl());
                
                // Use imageLink directly
                if (p.getImageUrl() != null && !p.getImageUrl().isEmpty()) {
                    productMap.put("image", p.getImageUrl());
                } else {
                    // Try to get image from catalog (FertilizerRepository) by name - much more reliable
                    String imageUrl = fertilizerRepository.findImageByProductName(p.getName());
                    productMap.put("image", imageUrl);
                }
                
                cartDetail.put("product", productMap);
                cartDetail.put("quantity", item.getQuantity());
                cartDetail.put("subtotal", unitPrice * item.getQuantity());
                cartDetails.add(cartDetail);
            }
        }
        
        return cartDetails;
    }

    /**
     * Update quantity
     */
    @Transactional
    public Cart updateQuantity(Long farmerId, Long cartId, Integer quantity) {
        logger.info("Updating quantity for cart item: {}", cartId);
        if (quantity == null || quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be greater than 0");
        }
        
        Optional<Cart> cart = cartRepository.findById(cartId);
        if (cart.isPresent()) {
            Cart c = cart.get();
            if (!farmerId.equals(c.getFarmerId())) {
                return null;
            }
            VendorInventory offer = vendorInventoryRepository
                    .findByVendorIdAndFertilizerIdAndIsActiveTrue(c.getVendorId(), c.getProductId())
                    .orElseThrow(() -> new IllegalArgumentException("This seller no longer offers the product"));
            int availableStock = offer.getQuantityInStock() != null ? offer.getQuantityInStock() : 0;
            if (quantity > availableStock) {
                throw new IllegalArgumentException("Requested quantity (" + quantity + ") exceeds available stock (" + availableStock + ")");
            }
            c.setQuantity(quantity);
            return cartRepository.save(c);
        }
        
        return null;
    }

    /**
     * Remove item from cart
     */
    @Transactional
    public boolean removeFromCart(Long farmerId, Long cartId) {
        logger.info("Removing item from cart: {}", cartId);
        Optional<Cart> cart = cartRepository.findById(cartId);
        if (cart.isEmpty() || !farmerId.equals(cart.get().getFarmerId())) {
            return false;
        }
        cartRepository.deleteById(cartId);
        return true;
    }

    /**
     * Remove product from cart
     */
    @Transactional
    public void removeProductFromCart(Long farmerId, Long productId) {
        logger.info("Removing product {} from farmer {}'s cart", productId, farmerId);
        cartRepository.deleteByFarmerIdAndProductId(farmerId, productId);
    }

    /**
     * Clear cart
     */
    @Transactional
    public void clearCart(Long farmerId) {
        logger.info("Clearing cart for farmer: {}", farmerId);
        cartRepository.deleteByFarmerId(farmerId);
    }

    /**
     * Get cart total
     */
    @Transactional(readOnly = true)
    public Double getCartTotal(Long farmerId) {
        logger.info("Calculating cart total for farmer: {}", farmerId);
        
        List<Cart> cartItems = cartRepository.getCartByFarmer(farmerId);
        Double total = 0.0;
        
        for (Cart item : cartItems) {
            Optional<Product> product = productRepository.findById(item.getProductId());
            if (product.isPresent()) {
                double unitPrice = vendorInventoryRepository
                        .findByVendorIdAndFertilizerIdAndIsActiveTrue(item.getVendorId(), item.getProductId())
                        .map(VendorInventory::getVendorPrice)
                        .orElseThrow(() -> new IllegalArgumentException("A cart item is no longer available"));
                total += unitPrice * item.getQuantity();
            }
        }
        
        return total;
    }

    /**
     * Get cart item count
     */
    @Transactional(readOnly = true)
    public Long getCartItemCount(Long farmerId) {
        logger.info("Fetching item count for farmer's cart: {}", farmerId);
        return cartRepository.getCartCount(farmerId);
    }
}

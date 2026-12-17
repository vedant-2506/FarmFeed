package com.example.farmFeed.controller;

import com.example.farmFeed.entity.Cart;
import com.example.farmFeed.config.SessionIdentity;
import com.example.farmFeed.service.CartService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

@RestController
@CrossOrigin(origins = "*")
@RequestMapping("/api/cart")
public class CartController {

    private static final Logger logger = LoggerFactory.getLogger(CartController.class);

    @Autowired
    private CartService cartService;

    @Autowired
    private SessionIdentity sessionIdentity;

    @ModelAttribute
    public void authorizeCartAccess(HttpServletRequest request) {
        sessionIdentity.requireRole(request, "farmer");
        java.util.regex.Matcher farmerPath = java.util.regex.Pattern
                .compile(".*/api/cart/farmer/(\\d+)(?:/.*)?")
                .matcher(request.getRequestURI());
        if (farmerPath.matches()) {
            sessionIdentity.requireUser(request, "farmer", Long.valueOf(farmerPath.group(1)));
        }
    }

    /**
     * POST /api/cart/add - Add item to cart
     */
    @PostMapping("/add")
    public ResponseEntity<?> addToCart(
            @RequestBody Map<String, Object> request,
            HttpServletRequest httpRequest) {
        try {
            logger.info("Adding item to cart");
            logger.info("Request payload: {}", request);
            
            // Validate request parameters
            if (request.get("farmerId") == null) {
                logger.warn("farmerId is missing from request");
                return ResponseEntity.badRequest()
                        .body(Map.of("success", false, "error", "farmerId is required"));
            }
            if (request.get("productId") == null) {
                logger.warn("productId is missing from request");
                return ResponseEntity.badRequest()
                        .body(Map.of("success", false, "error", "productId is required"));
            }
            if (request.get("vendorId") == null) {
                logger.warn("vendorId is missing from request");
                return ResponseEntity.badRequest()
                        .body(Map.of("success", false, "error", "vendorId is required"));
            }
            if (request.get("quantity") == null) {
                logger.warn("quantity is missing from request");
                return ResponseEntity.badRequest()
                        .body(Map.of("success", false, "error", "quantity is required"));
            }
            
            Long farmerId = ((Number) request.get("farmerId")).longValue();
            long authenticatedFarmerId = sessionIdentity.authenticatedUserId(httpRequest, "farmer");
            if (!Long.valueOf(authenticatedFarmerId).equals(farmerId)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(Map.of("success", false, "error", "You can only modify your own cart"));
            }
            Long productId = ((Number) request.get("productId")).longValue();
            Long vendorId = ((Number) request.get("vendorId")).longValue();
            Integer quantity = ((Number) request.get("quantity")).intValue();
            
            logger.info("Parsed values: farmerId={}, productId={}, vendorId={}, quantity={}", 
                    farmerId, productId, vendorId, quantity);
            
            Cart cartItem = cartService.addToCart(farmerId, productId, vendorId, quantity);
            
            logger.info("Item added to cart successfully. CartId: {}", cartItem.getId());
            
            return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                    "success", true,
                    "message", "Item added to cart",
                    "cartId", cartItem.getId()
            ));
        } catch (NumberFormatException e) {
            logger.error("Invalid number format: {}", e.getMessage());
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", "Invalid number format in request"));
        } catch (IllegalArgumentException e) {
            logger.warn("Cart validation failed: {}", e.getMessage());
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error adding to cart: {} - Cause: {}", e.getMessage(), e.getCause(), e);
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * GET /api/cart/farmer/{farmerId} - Get farmer's cart
     */
    @GetMapping("/farmer/{farmerId}")
    public ResponseEntity<?> getCart(@PathVariable Long farmerId) {
        try {
            logger.info("Fetching cart for farmer: {}", farmerId);
            List<Cart> cartItems = cartService.getCartItems(farmerId);
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "count", cartItems.size(),
                    "data", cartItems
            ));
        } catch (IllegalArgumentException e) {
            logger.warn("Cart validation failed: {}", e.getMessage());
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error fetching cart: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * GET /api/cart/farmer/{farmerId}/details - Get cart with product details
     */
    @GetMapping("/farmer/{farmerId}/details")
    public ResponseEntity<?> getCartWithDetails(@PathVariable Long farmerId) {
        try {
            logger.info("Fetching cart details for farmer: {}", farmerId);
            List<Map<String, Object>> cartDetails = cartService.getCartWithDetails(farmerId);
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "count", cartDetails.size(),
                    "data", cartDetails
            ));
        } catch (IllegalArgumentException e) {
            logger.warn("Cart validation failed: {}", e.getMessage());
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error fetching cart details: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * GET /api/cart/farmer/{farmerId}/total - Get cart total
     */
    @GetMapping("/farmer/{farmerId}/total")
    public ResponseEntity<?> getCartTotal(@PathVariable Long farmerId) {
        try {
            logger.info("Calculating cart total for farmer: {}", farmerId);
            Double total = cartService.getCartTotal(farmerId);
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "total", total
            ));
        } catch (IllegalArgumentException e) {
            logger.warn("Cart validation failed: {}", e.getMessage());
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error calculating cart total: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * GET /api/cart/farmer/{farmerId}/count - Get cart item count
     */
    @GetMapping("/farmer/{farmerId}/count")
    public ResponseEntity<?> getCartCount(@PathVariable Long farmerId) {
        try {
            logger.info("Fetching cart count for farmer: {}", farmerId);
            Long count = cartService.getCartItemCount(farmerId);
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "itemCount", count
            ));
        } catch (IllegalArgumentException e) {
            logger.warn("Cart validation failed: {}", e.getMessage());
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error fetching cart count: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * PUT /api/cart/{cartId}/quantity - Update quantity
     */
    @PutMapping("/{cartId}/quantity")
    public ResponseEntity<?> updateQuantity(
            @PathVariable Long cartId,
            @RequestBody Map<String, Integer> request,
            HttpServletRequest httpRequest) {
        try {
            logger.info("Updating quantity for cart item: {}", cartId);
            
            Integer quantity = request.get("quantity");
            if (quantity == null || quantity <= 0) {
                return ResponseEntity.badRequest()
                        .body(Map.of("success", false, "error", "Invalid quantity"));
            }
            
            long farmerId = sessionIdentity.authenticatedUserId(httpRequest, "farmer");
            Cart updatedCart = cartService.updateQuantity(farmerId, cartId, quantity);
            
            if (updatedCart == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("success", false, "error", "Cart item not found"));
            }
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "Quantity updated",
                    "data", updatedCart
            ));
        } catch (IllegalArgumentException e) {
            logger.warn("Cart validation failed: {}", e.getMessage());
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error updating quantity: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * DELETE /api/cart/{cartId} - Remove item from cart
     */
    @DeleteMapping("/{cartId}")
    public ResponseEntity<?> removeFromCart(
            @PathVariable Long cartId,
            HttpServletRequest request) {
        try {
            logger.info("Removing item from cart: {}", cartId);
            
            long farmerId = sessionIdentity.authenticatedUserId(request, "farmer");
            if (!cartService.removeFromCart(farmerId, cartId)) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("success", false, "error", "Cart item not found"));
            }
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "Item removed from cart"
            ));
        } catch (IllegalArgumentException e) {
            logger.warn("Cart validation failed: {}", e.getMessage());
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error removing from cart: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * DELETE /api/cart/farmer/{farmerId}/product/{productId} - Remove product from cart
     */
    @DeleteMapping("/farmer/{farmerId}/product/{productId}")
    public ResponseEntity<?> removeProductFromCart(
            @PathVariable Long farmerId,
            @PathVariable Long productId) {
        try {
            logger.info("Removing product {} from cart for farmer: {}", productId, farmerId);
            
            cartService.removeProductFromCart(farmerId, productId);
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "Product removed from cart"
            ));
        } catch (IllegalArgumentException e) {
            logger.warn("Cart validation failed: {}", e.getMessage());
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error removing product from cart: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * DELETE /api/cart/farmer/{farmerId}/clear - Clear entire cart
     */
    @DeleteMapping("/farmer/{farmerId}/clear")
    public ResponseEntity<?> clearCart(@PathVariable Long farmerId) {
        try {
            logger.info("Clearing cart for farmer: {}", farmerId);
            
            cartService.clearCart(farmerId);
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "Cart cleared successfully"
            ));
        } catch (IllegalArgumentException e) {
            logger.warn("Cart validation failed: {}", e.getMessage());
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error clearing cart: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }
}

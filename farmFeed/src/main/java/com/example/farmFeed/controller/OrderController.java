package com.example.farmFeed.controller;

import com.example.farmFeed.entity.Order;
import com.example.farmFeed.config.SessionIdentity;
import com.example.farmFeed.service.OrderService;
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
@RequestMapping("/api/orders")
public class OrderController {

    private static final Logger logger = LoggerFactory.getLogger(OrderController.class);

    @Autowired
    private OrderService orderService;

    @Autowired
    private SessionIdentity sessionIdentity;

    @ModelAttribute
    public void authorizeOrderRoute(HttpServletRequest request) {
        String path = request.getRequestURI();
        java.util.regex.Matcher farmerPath = java.util.regex.Pattern
                .compile(".*/api/orders/farmer/(\\d+)(?:/.*)?")
                .matcher(path);
        if (farmerPath.matches()) {
            sessionIdentity.requireUser(request, "farmer", Long.valueOf(farmerPath.group(1)));
            return;
        }

        java.util.regex.Matcher vendorPath = java.util.regex.Pattern
                .compile(".*/api/orders/vendor/(\\d+)(?:/.*)?")
                .matcher(path);
        if (vendorPath.matches()) {
            sessionIdentity.requireUser(request, "vendor", Long.valueOf(vendorPath.group(1)));
            return;
        }

        if (path.matches(".*/api/orders/admin(?:/.*)?")
                || path.matches(".*/api/orders/\\d+/(?:status|pay)")) {
            sessionIdentity.requireRole(request, "admin");
        } else if (path.matches(".*/api/orders/(?:place)?")
                || path.matches(".*/api/orders/\\d+/cancel")) {
            sessionIdentity.requireRole(request, "farmer");
        } else if (path.matches(".*/api/orders/\\d+/(?:accept|accept-vendor|reject|ship|deliver|tracking)")) {
            sessionIdentity.requireRole(request, "vendor");
        }
    }

    /**
     * POST /api/orders - Create new order
     */
    @PostMapping
    public ResponseEntity<?> createOrder(
            @RequestBody Order order,
            HttpServletRequest request) {
        try {
            order.setFarmerId(sessionIdentity.authenticatedUserId(request, "farmer"));
            logger.info("Creating new order for authenticated farmer");
            
            Order createdOrder = orderService.createOrder(order);
            
            return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                    "success", true,
                    "message", "Order created successfully",
                    "orderId", createdOrder.getId(),
                    "data", createdOrder
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error creating order: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * GET /api/orders/{id} - Get order details
     */
    @GetMapping("/{id}")
    public ResponseEntity<?> getOrderById(
            @PathVariable Long id,
            HttpServletRequest request) {
        try {
            logger.info("Fetching order: {}", id);
            Optional<Order> order = orderService.getOrderById(id);
            
            if (order.isPresent()) {
                Order found = order.get();
                boolean authorized = sessionIdentity.hasRole(request, "admin")
                        || (sessionIdentity.hasRole(request, "farmer")
                            && sessionIdentity.authenticatedUserId(request, "farmer") == found.getFarmerId())
                        || (found.getVendorId() != null
                            && sessionIdentity.hasRole(request, "vendor")
                            && sessionIdentity.authenticatedUserId(request, "vendor") == found.getVendorId());
                if (!authorized) {
                    HttpStatus status = sessionIdentity.hasRole(request, "farmer")
                            || sessionIdentity.hasRole(request, "vendor")
                            || sessionIdentity.hasRole(request, "admin")
                            ? HttpStatus.FORBIDDEN
                            : HttpStatus.UNAUTHORIZED;
                    return ResponseEntity.status(status)
                            .body(Map.of("success", false, "error", "You cannot access this order"));
                }
                return ResponseEntity.ok(Map.of(
                        "success", true,
                        "data", found
                ));
            }
            
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("success", false, "error", "Order not found"));
        } catch (Exception e) {
            logger.error("Error fetching order: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * GET /api/orders/farmer/{farmerId} - Get farmer's orders (order tracking)
     */
    @GetMapping("/farmer/{farmerId}")
    public ResponseEntity<?> getFarmerOrders(@PathVariable Long farmerId) {
        try {
            logger.info("Fetching orders for farmer: {}", farmerId);
            List<Order> orders = orderService.getOrdersByFarmer(farmerId);
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "count", orders.size(),
                    "data", orders
            ));
        } catch (Exception e) {
            logger.error("Error fetching farmer orders: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * GET /api/orders/farmer/{farmerId}/pending - Get farmer's pending orders
     */
    @GetMapping("/farmer/{farmerId}/pending")
    public ResponseEntity<?> getPendingFarmerOrders(@PathVariable Long farmerId) {
        try {
            logger.info("Fetching pending orders for farmer: {}", farmerId);
            List<Order> orders = orderService.getPendingOrdersForFarmer(farmerId);
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "count", orders.size(),
                    "data", orders
            ));
        } catch (Exception e) {
            logger.error("Error fetching pending orders: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * GET /api/orders/vendor/{vendorId} - Get vendor's orders
     */
    @GetMapping("/vendor/{vendorId}")
    public ResponseEntity<?> getVendorOrders(@PathVariable Long vendorId) {
        try {
            logger.info("Fetching orders for vendor: {}", vendorId);
            List<Order> orders = orderService.getOrdersByVendor(vendorId);
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "count", orders.size(),
                    "data", orders
            ));
        } catch (Exception e) {
            logger.error("Error fetching vendor orders: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * GET /api/orders/vendor/{vendorId}/pending - Get vendor's pending orders
     */
    @GetMapping("/vendor/{vendorId}/pending")
    public ResponseEntity<?> getPendingVendorOrders(@PathVariable Long vendorId) {
        try {
            logger.info("Fetching pending orders for vendor: {}", vendorId);
            List<Order> orders = orderService.getPendingOrdersForVendor(vendorId);
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "count", orders.size(),
                    "data", orders
            ));
        } catch (Exception e) {
            logger.error("Error fetching pending vendor orders: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * PUT /api/orders/{id}/status - Update order status
     */
    @PutMapping("/{id}/status")
    public ResponseEntity<?> updateOrderStatus(
            @PathVariable Long id,
            @RequestBody Map<String, String> request) {
        try {
            logger.info("Updating status for order: {}", id);
            
            String status = request.get("status");
            if (status == null || status.isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("success", false, "error", "Status is required"));
            }
            
            Order updatedOrder = orderService.updateOrderStatus(id, status);
            
            if (updatedOrder == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("success", false, "error", "Order not found"));
            }
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "Order status updated",
                    "data", updatedOrder
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error updating order status: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * PUT /api/orders/{id}/tracking - Update tracking number
     */
    @PutMapping("/{id}/tracking")
    public ResponseEntity<?> updateTrackingNumber(
            @PathVariable Long id,
            @RequestBody Map<String, String> request,
            HttpServletRequest httpRequest) {
        try {
            logger.info("Updating tracking for order: {}", id);
            
            String trackingNumber = request.get("trackingNumber");
            if (trackingNumber == null || trackingNumber.isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("success", false, "error", "Tracking number is required"));
            }
            
            long vendorId = sessionIdentity.authenticatedUserId(httpRequest, "vendor");
            Order updatedOrder = orderService.updateTrackingNumber(id, vendorId, trackingNumber);
            
            if (updatedOrder == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("success", false, "error", "Order not found"));
            }
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "Tracking number updated",
                    "data", updatedOrder
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error updating tracking: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * POST /api/orders/{id}/cancel - Cancel order
     */
    @PostMapping("/{id}/cancel")
    public ResponseEntity<?> cancelOrder(
            @PathVariable Long id,
            HttpServletRequest request) {
        try {
            logger.info("Cancelling order: {}", id);
            long farmerId = sessionIdentity.authenticatedUserId(request, "farmer");
            Order cancelledOrder = orderService.cancelOrder(farmerId, id);
            
            if (cancelledOrder == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("success", false, "error", "Order not found"));
            }
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "Order cancelled successfully",
                    "data", cancelledOrder
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error cancelling order: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * POST /api/orders/{id}/pay - Mark order as paid
     */
    @PostMapping("/{id}/pay")
    public ResponseEntity<?> markAsPaid(@PathVariable Long id) {
        try {
            logger.info("Marking order as paid: {}", id);
            
            Order paidOrder = orderService.markOrderAsPaid(id);
            
            if (paidOrder == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("success", false, "error", "Order not found"));
            }
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "Order marked as paid",
                    "data", paidOrder
            ));
        } catch (Exception e) {
            logger.error("Error marking order as paid: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * GET /api/orders/vendor/{vendorId}/income/monthly - Get monthly income
     */
    @GetMapping("/vendor/{vendorId}/income/monthly")
    public ResponseEntity<?> getMonthlyIncome(
            @PathVariable Long vendorId,
            @RequestParam Integer year,
            @RequestParam Integer month) {
        try {
            logger.info("Fetching monthly income for vendor: {} for {}/{}", vendorId, month, year);
            
            Double income = orderService.getMonthlyIncome(vendorId, year, month);
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "income", income,
                    "month", month,
                    "year", year
            ));
        } catch (Exception e) {
            logger.error("Error fetching monthly income: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * GET /api/orders/vendor/{vendorId}/income/total - Get total income
     */
    @GetMapping("/vendor/{vendorId}/income/total")
    public ResponseEntity<?> getTotalIncome(@PathVariable Long vendorId) {
        try {
            logger.info("Fetching total income for vendor: {}", vendorId);
            
            Double totalIncome = orderService.getTotalIncome(vendorId);
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "totalIncome", totalIncome
            ));
        } catch (Exception e) {
            logger.error("Error fetching total income: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * GET /api/orders/vendor/{vendorId}/pending-count - Get pending order count
     */
    @GetMapping("/vendor/{vendorId}/pending-count")
    public ResponseEntity<?> getPendingCount(@PathVariable Long vendorId) {
        try {
            logger.info("Fetching pending count for vendor: {}", vendorId);
            
            Long count = orderService.getPendingOrderCount(vendorId);
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "pendingCount", count
            ));
        } catch (Exception e) {
            logger.error("Error fetching pending count: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * POST /api/orders/place - Farmer places order(s) from cart
     * Creates one order per cart line, assigned to that line's seller
     * Request body should contain: farmerId, deliveryAddress, paymentMethod, cartItems
     */
    @PostMapping("/place")
    public ResponseEntity<?> placeOrdersFromCart(
            @RequestBody Map<String, Object> request,
            HttpServletRequest httpRequest) {
        try {
            logger.info("Processing order placement from cart");
            
            Long farmerId = sessionIdentity.authenticatedUserId(httpRequest, "farmer");
            String fullName = request.get("fullName") instanceof String value ? value.trim() : "";
            String phone = request.get("phone") instanceof String value ? value.trim() : "";
            String streetAddress = request.get("streetAddress") instanceof String value ? value.trim() : "";
            String city = request.get("city") instanceof String value ? value.trim() : "";
            String state = request.get("state") instanceof String value ? value.trim() : "";
            String postalCode = request.get("postalCode") instanceof String value ? value.trim() : "";
            String paymentMethod = (String) request.get("paymentMethod");
            if (fullName.isBlank() || !phone.matches("\\d{10}") || streetAddress.isBlank()
                    || city.isBlank() || state.isBlank() || !postalCode.matches("\\d{6}")) {
                return ResponseEntity.badRequest()
                        .body(Map.of("success", false, "error", "Valid delivery details are required"));
            }
            String deliveryAddress = streetAddress + ", " + city + ", " + state + " " + postalCode;
            Map<String, Object> result = orderService.createOrdersFromCart(
                    farmerId, deliveryAddress, paymentMethod, fullName, phone);
            
            return ResponseEntity.status(HttpStatus.CREATED).body(result);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error placing orders: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * POST /api/orders/{id}/accept - Vendor accepts order
     * Updates status from PENDING to ACCEPTED
     */
    @PostMapping("/{id}/accept")
    public ResponseEntity<?> acceptOrder(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, Object> request,
            HttpServletRequest httpRequest) {
        try {
            logger.info("Vendor accepting order: {}", id);
            long vendorId = sessionIdentity.authenticatedUserId(httpRequest, "vendor");
            Order acceptedOrder = orderService.acceptOrderByVendor(id, vendorId);
            
            if (acceptedOrder == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("success", false, "error", "Order not found"));
            }
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "Order accepted successfully",
                    "data", acceptedOrder
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error accepting order: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * POST /api/orders/{id}/reject - Vendor rejects order
     * Updates status from PENDING to REJECTED
     */
    @PostMapping("/{id}/reject")
    public ResponseEntity<?> rejectOrder(
            @PathVariable Long id,
            HttpServletRequest request) {
        try {
            logger.info("Vendor rejecting order: {}", id);
            long vendorId = sessionIdentity.authenticatedUserId(request, "vendor");
            Order rejectedOrder = orderService.rejectOrderByVendor(id, vendorId);
            
            if (rejectedOrder == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("success", false, "error", "Order not found"));
            }
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "Order rejected successfully",
                    "data", rejectedOrder
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error rejecting order: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * POST /api/orders/{id}/ship - Vendor ships order
     * Status changes from ACCEPTED to SHIPPED
     * Requires tracking number in request body
     */
    @PostMapping("/{id}/ship")
    public ResponseEntity<?> shipOrder(
            @PathVariable Long id,
            @RequestBody Map<String, String> request,
            HttpServletRequest httpRequest) {
        try {
            logger.info("Shipping order: {}", id);
            
            String trackingNumber = request.get("trackingNumber");
            if (trackingNumber == null || trackingNumber.isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("success", false, "error", "Tracking number is required for shipment"));
            }
            
            long vendorId = sessionIdentity.authenticatedUserId(httpRequest, "vendor");
            Order shippedOrder = orderService.updateTrackingNumber(id, vendorId, trackingNumber);
            
            if (shippedOrder == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("success", false, "error", "Order not found"));
            }
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "Order shipped successfully",
                    "trackingNumber", trackingNumber,
                    "data", shippedOrder
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error shipping order: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * POST /api/orders/{id}/deliver - Vendor marks order as delivered
     * Status changes from SHIPPED to DELIVERED
     */
    @PostMapping("/{id}/deliver")
    public ResponseEntity<?> deliverOrder(
            @PathVariable Long id,
            HttpServletRequest request) {
        try {
            logger.info("Marking order as delivered: {}", id);
            long vendorId = sessionIdentity.authenticatedUserId(request, "vendor");
            Order deliveredOrder = orderService.deliverOrderByVendor(id, vendorId);
            
            if (deliveredOrder == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("success", false, "error", "Order not found"));
            }
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "Order marked as delivered",
                    "data", deliveredOrder
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error marking order as delivered: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * GET /api/orders/vendor/{vendorId}/shifting - Get shifting orders for vendor
     * Status = SHIFTING (Out for Delivery)
     */
    @GetMapping("/vendor/{vendorId}/shifting")
    public ResponseEntity<?> getShiftingOrders(@PathVariable Long vendorId) {
        try {
            logger.info("Fetching shifting orders for vendor: {}", vendorId);
            List<Order> orders = orderService.getShiftingOrdersForVendor(vendorId);
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "count", orders.size(),
                    "data", orders
            ));
        } catch (Exception e) {
            logger.error("Error fetching shifting orders: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * POST /api/orders/{id}/accept - Vendor accepts order and claims it
     * Updates vendorId and status to SHIFTING
     */
    @PostMapping("/{id}/accept-vendor")
    public ResponseEntity<?> acceptOrderByVendor(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, Object> request,
            HttpServletRequest httpRequest) {
        try {
            logger.info("Vendor accepting order: {}", id);
            long vendorId = sessionIdentity.authenticatedUserId(httpRequest, "vendor");
            
            Order acceptedOrder = orderService.acceptOrderByVendor(id, vendorId);
            
            if (acceptedOrder == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("success", false, "error", "Order not found"));
            }
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "Order accepted successfully",
                    "data", acceptedOrder
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error accepting order: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * GET /api/orders/admin/all - Get all orders for admin dashboard
     */
    @GetMapping("/admin/all")
    public ResponseEntity<?> getAllOrdersForAdmin(
            @RequestParam(required = false) String status) {
        try {
            logger.info("Fetching all orders for admin dashboard");
            
            List<Order> orders;
            if (status != null && !status.isEmpty()) {
                orders = orderService.getOrdersByStatus(status);
            } else {
                orders = orderService.getAllOrders();
            }
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "count", orders.size(),
                    "data", orders
            ));
        } catch (Exception e) {
            logger.error("Error fetching orders: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * GET /api/orders/admin/stats - Get order statistics for admin
     */
    @GetMapping("/admin/stats")
    public ResponseEntity<?> getOrderStats() {
        try {
            logger.info("Fetching order statistics");
            
            Map<String, Object> stats = orderService.getOrderStatistics();
            
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "data", stats
            ));
        } catch (Exception e) {
            logger.error("Error fetching order stats: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }
}

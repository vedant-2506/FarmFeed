package com.example.farmFeed.service;

import com.example.farmFeed.entity.Order;
import com.example.farmFeed.entity.Cart;
import com.example.farmFeed.entity.Farmer;
import com.example.farmFeed.entity.Product;
import com.example.farmFeed.entity.VendorInventory;
import com.example.farmFeed.repository.CartRepository;
import com.example.farmFeed.repository.OrderRepository;
import com.example.farmFeed.repository.FarmerRepository;
import com.example.farmFeed.repository.ProductRepository;
import com.example.farmFeed.repository.VendorInventoryRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;

@Service
public class OrderService {

    private static final Logger logger = LoggerFactory.getLogger(OrderService.class);

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private FarmerRepository farmerRepository;

    @Autowired
    private CartRepository cartRepository;

    @Autowired
    private VendorInventoryRepository vendorInventoryRepository;

    /**
     * Create new order
     */
    @Transactional
    public Order createOrder(Order order) {
        if (order.getFarmerId() == null || order.getVendorId() == null
                || order.getProductId() == null || order.getQuantity() == null
                || order.getQuantity() <= 0
                || order.getDeliveryAddress() == null || order.getDeliveryAddress().isBlank()) {
            throw new IllegalArgumentException("Farmer, seller, product, a positive quantity, and delivery address are required");
        }

        VendorInventory offer = vendorInventoryRepository
                .findActiveOfferForUpdate(order.getVendorId(), order.getProductId())
                .orElseThrow(() -> new IllegalArgumentException("The selected seller no longer offers this product"));
        reserveStock(offer, order.getQuantity());

        order.setTotalPrice(offer.getVendorPrice() * order.getQuantity());
        order.setStatus("pending");
        order.setPaymentMethod(normalizePaymentMethod(order.getPaymentMethod()));
        order.setIsPaid(false);
        populateOrderDisplayFields(order);
        return orderRepository.save(order);
    }

    /**
     * Get order by ID
     */
    @Transactional(readOnly = true)
    public Optional<Order> getOrderById(Long id) {
        logger.info("Fetching order: {}", id);
        return orderRepository.findById(id);
    }

    /**
     * Get all orders by farmer
     */
    @Transactional(readOnly = true)
    public List<Order> getOrdersByFarmer(Long farmerId) {
        logger.info("Fetching orders for farmer: {}", farmerId);
        return orderRepository.getOrderHistoryByFarmer(farmerId);
    }

    /**
     * Get all orders by vendor
     */
    @Transactional(readOnly = true)
    public List<Order> getOrdersByVendor(Long vendorId) {
        logger.info("Fetching orders for vendor: {}", vendorId);
        return orderRepository.findByVendorId(vendorId);
    }

    /**
     * Get pending orders for vendor
     */
    @Transactional(readOnly = true)
    public List<Order> getPendingOrdersForVendor(Long vendorId) {
        logger.info("Fetching pending orders for vendor: {}", vendorId);
        return orderRepository.getPendingOrdersForVendor(vendorId);
    }

    /**
     * Get pending orders for farmer
     */
    @Transactional(readOnly = true)
    public List<Order> getPendingOrdersForFarmer(Long farmerId) {
        logger.info("Fetching pending orders for farmer: {}", farmerId);
        return orderRepository.getPendingOrdersByFarmer(farmerId);
    }

    /**
     * Update order status
     */
    @Transactional
    public Order updateOrderStatus(Long orderId, String status) {
        logger.info("Updating order {} status to: {}", orderId, status);
        
        Optional<Order> order = orderRepository.findByIdForUpdate(orderId);
        if (order.isPresent()) {
            Order o = order.get();
            String nextStatus = normalizeOrderStatus(status);
            if (!isValidTransition(o.getStatus(), nextStatus)) {
                throw new IllegalArgumentException("Invalid order status transition");
            }
            if (("rejected".equals(nextStatus) || "cancelled".equals(nextStatus))
                    && ("pending".equalsIgnoreCase(o.getStatus()) || "shifting".equalsIgnoreCase(o.getStatus()))) {
                restoreReservedStock(o);
            }
            o.setStatus(nextStatus);
            if ("delivered".equals(nextStatus)) {
                o.setDeliveryDate(LocalDateTime.now());
            }
            
            return orderRepository.save(o);
        }
        
        logger.warn("Order not found: {}", orderId);
        return null;
    }

    /**
     * Get monthly income for vendor
     */
    @Transactional(readOnly = true)
    public Double getMonthlyIncome(Long vendorId, int year, int month) {
        logger.info("Calculating monthly income for vendor: {} for {}/{}", vendorId, month, year);
        
        YearMonth yearMonth = YearMonth.of(year, month);
        LocalDateTime startDate = yearMonth.atDay(1).atStartOfDay();
        LocalDateTime endDate = yearMonth.atEndOfMonth().atTime(23, 59, 59);
        
        Double income = orderRepository.getMonthlyIncomeByVendor(vendorId, startDate, endDate);
        return income != null ? income : 0.0;
    }

    /**
     * Get total income for vendor
     */
    @Transactional(readOnly = true)
    public Double getTotalIncome(Long vendorId) {
        logger.info("Calculating total income for vendor: {}", vendorId);
        
        List<Order> deliveredOrders = orderRepository.getDeliveredOrdersByVendor(vendorId);
        return deliveredOrders.stream()
                .mapToDouble(Order::getTotalPrice)
                .sum();
    }

    /**
     * Get pending order count for vendor
     */
    @Transactional(readOnly = true)
    public Long getPendingOrderCount(Long vendorId) {
        logger.info("Fetching pending order count for vendor: {}", vendorId);
        return orderRepository.getPendingOrderCount(vendorId);
    }

    @Transactional
    public Map<String, Object> createOrdersFromCart(
            Long farmerId,
            String deliveryAddress,
            String paymentMethod,
            String customerName,
            String customerPhone) {
        logger.info("Creating orders from persisted cart for farmer: {}", farmerId);

        if (farmerId == null || deliveryAddress == null || deliveryAddress.isBlank()
                || customerName == null || customerName.isBlank()
                || customerPhone == null || !customerPhone.matches("\\d{10}")) {
            throw new IllegalArgumentException("Valid customer and delivery details are required");
        }
        String normalizedPaymentMethod = normalizePaymentMethod(paymentMethod);
        List<Cart> cartItems = cartRepository.findByFarmerIdForUpdate(farmerId);
        if (cartItems.isEmpty()) {
            throw new IllegalArgumentException("Your cart is empty");
        }

        Map<String, Object> result = new HashMap<>();
        List<Order> createdOrders = new ArrayList<>();

        for (Cart cartItem : cartItems) {
            if (cartItem.getQuantity() == null || cartItem.getQuantity() <= 0) {
                throw new IllegalArgumentException("Cart quantities must be positive");
            }
            VendorInventory offer = vendorInventoryRepository
                    .findActiveOfferForUpdate(cartItem.getVendorId(), cartItem.getProductId())
                    .orElseThrow(() -> new IllegalArgumentException("A cart seller no longer offers its product"));
            reserveStock(offer, cartItem.getQuantity());

            Product product = productRepository.findById(cartItem.getProductId())
                    .orElseThrow(() -> new IllegalArgumentException("A cart product no longer exists"));
            Order order = Order.builder()
                    .farmerId(farmerId)
                    .vendorId(cartItem.getVendorId())
                    .productId(product.getId())
                    .quantity(cartItem.getQuantity())
                    .totalPrice(offer.getVendorPrice() * cartItem.getQuantity())
                    .status("pending")
                    .deliveryAddress(deliveryAddress.trim())
                    .farmerName(customerName.trim())
                    .farmerPhone(customerPhone)
                    .paymentMethod(normalizedPaymentMethod)
                    .isPaid(false)
                    .build();
            populateOrderDisplayFields(order);
            createdOrders.add(orderRepository.save(order));
        }

        cartRepository.deleteAll(cartItems);
        
        result.put("success", true);
        result.put("ordersCount", createdOrders.size());
        result.put("orders", createdOrders);
        
        logger.info("Successfully created {} seller-assigned orders", createdOrders.size());
        return result;
    }

    /**
     * Cancel order
     */
    @Transactional
    public Order cancelOrder(Long farmerId, Long orderId) {
        logger.info("Cancelling order: {}", orderId);
        
        Optional<Order> order = orderRepository.findByIdForUpdate(orderId);
        if (order.isPresent()) {
            Order o = order.get();
            if (!farmerId.equals(o.getFarmerId())) {
                return null;
            }
            if (!"pending".equalsIgnoreCase(o.getStatus())) {
                throw new IllegalArgumentException("Only pending orders can be cancelled");
            }
            restoreReservedStock(o);
            o.setStatus("cancelled");
            return orderRepository.save(o);
        }
        
        return null;
    }

    /**
     * Get all undelivered orders (for admin tracking)
     */
    @Transactional(readOnly = true)
    public List<Order> getAllUndeliveredOrders() {
        logger.info("Fetching all undelivered orders");
        return orderRepository.getAllUndeliveredOrders();
    }

    /**
     * Update tracking number
     */
    @Transactional
    public Order updateTrackingNumber(Long orderId, String trackingNumber) {
        logger.info("Updating tracking number for order: {} to: {}", orderId, trackingNumber);
        
        Optional<Order> order = orderRepository.findByIdForUpdate(orderId);
        if (order.isPresent()) {
            Order o = order.get();
            o.setTrackingNumber(trackingNumber);
            o.setStatus("shifting");
            return orderRepository.save(o);
        }
        
        return null;
    }

    /**
     * Mark order as paid
     */
    @Transactional
    public Order markOrderAsPaid(Long orderId) {
        logger.info("Marking order {} as paid", orderId);
        
        Optional<Order> order = orderRepository.findById(orderId);
        if (order.isPresent()) {
            Order o = order.get();
            o.setIsPaid(true);
            return orderRepository.save(o);
        }
        
        return null;
    }

    /**
     * Get shifting orders for vendor
     */
    @Transactional(readOnly = true)
    public List<Order> getShiftingOrdersForVendor(Long vendorId) {
        logger.info("Fetching shifting orders for vendor: {}", vendorId);
        return orderRepository.getShiftingOrdersByVendor(vendorId);
    }

    /**
     * Vendor accepts order (claims it and updates status to shifting)
     */
    @Transactional
    public Order acceptOrderByVendor(Long orderId, Long vendorId) {
        logger.info("Vendor {} accepting order: {}", vendorId, orderId);
        
        Optional<Order> order = orderRepository.findByIdForUpdate(orderId);
        if (order.isPresent()) {
            Order o = order.get();
            if (!"pending".equalsIgnoreCase(o.getStatus())) {
                throw new IllegalArgumentException("Only pending orders can be accepted");
            }
            if (o.getVendorId() != null && !o.getVendorId().equals(vendorId)) {
                throw new IllegalArgumentException("This order is assigned to another seller");
            }
            if (o.getVendorId() == null) {
                VendorInventory offer = vendorInventoryRepository
                        .findActiveOfferForUpdate(vendorId, o.getProductId())
                        .orElseThrow(() -> new IllegalArgumentException("This seller does not offer the ordered product"));
                reserveStock(offer, o.getQuantity());
            }
            o.setVendorId(vendorId);
            o.setStatus("shifting");
            return orderRepository.save(o);
        }
        
        return null;
    }

    @Transactional
    public Order rejectOrderByVendor(Long orderId, Long vendorId) {
        Order order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        if (order == null) {
            return null;
        }
        if (!"pending".equalsIgnoreCase(order.getStatus())) {
            throw new IllegalArgumentException("Only pending orders can be rejected");
        }
        if (order.getVendorId() != null && !order.getVendorId().equals(vendorId)) {
            throw new IllegalArgumentException("This order is assigned to another seller");
        }
        if (order.getVendorId() == null
                && vendorInventoryRepository.findByVendorIdAndFertilizerIdAndIsActiveTrue(vendorId, order.getProductId()).isEmpty()) {
            throw new IllegalArgumentException("This seller does not offer the ordered product");
        }
        if (order.getVendorId() != null) {
            restoreReservedStock(order);
        }
        order.setStatus("rejected");
        return orderRepository.save(order);
    }

    @Transactional
    public Order updateTrackingNumber(Long orderId, Long vendorId, String trackingNumber) {
        Order order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        if (order == null) {
            return null;
        }
        if (!vendorId.equals(order.getVendorId())) {
            throw new IllegalArgumentException("This order is not assigned to this seller");
        }
        if (!"shifting".equalsIgnoreCase(order.getStatus())) {
            throw new IllegalArgumentException("Only dispatched orders can have tracking updated");
        }
        if (trackingNumber == null || trackingNumber.isBlank()) {
            throw new IllegalArgumentException("Tracking number is required");
        }
        order.setTrackingNumber(trackingNumber.trim());
        return orderRepository.save(order);
    }

    @Transactional
    public Order deliverOrderByVendor(Long orderId, Long vendorId) {
        Order order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        if (order == null) {
            return null;
        }
        if (!vendorId.equals(order.getVendorId())) {
            throw new IllegalArgumentException("This order is not assigned to this seller");
        }
        if (!"shifting".equalsIgnoreCase(order.getStatus())) {
            throw new IllegalArgumentException("Only dispatched orders can be marked delivered");
        }
        order.setStatus("delivered");
        order.setDeliveryDate(LocalDateTime.now());
        return orderRepository.save(order);
    }

    private String normalizeOrderStatus(String status) {
        if (status == null || status.isBlank()) {
            return "pending";
        }

        String normalized = status.toLowerCase(Locale.ROOT);
        if ("accepted".equals(normalized) || "shipped".equals(normalized)) {
            return "shifting";
        }

        return normalized;
    }

    private String normalizePaymentMethod(String paymentMethod) {
        if (paymentMethod == null || paymentMethod.isBlank()) {
            throw new IllegalArgumentException("Payment method is required");
        }
        String normalized = paymentMethod.trim().toLowerCase(Locale.ROOT);
        if (!List.of("cash", "cod", "cash_on_delivery").contains(normalized)) {
            throw new IllegalArgumentException("Only Cash on Delivery is currently supported");
        }
        return "cash";
    }

    private void reserveStock(VendorInventory offer, Integer quantity) {
        if (quantity == null || quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be greater than zero");
        }
        int available = offer.getQuantityInStock() == null ? 0 : offer.getQuantityInStock();
        if (quantity > available) {
            throw new IllegalArgumentException("Requested quantity exceeds this seller's available stock");
        }
        offer.setQuantityInStock(available - quantity);
        vendorInventoryRepository.save(offer);
    }

    private void restoreReservedStock(Order order) {
        if (order.getVendorId() == null || order.getQuantity() == null || order.getQuantity() <= 0) {
            return;
        }
        VendorInventory offer = vendorInventoryRepository
                .findOfferForUpdate(order.getVendorId(), order.getProductId())
                .orElseThrow(() -> new IllegalStateException("Reserved seller inventory is unavailable"));
        int currentStock = offer.getQuantityInStock() == null ? 0 : offer.getQuantityInStock();
        offer.setQuantityInStock(Math.addExact(currentStock, order.getQuantity()));
        vendorInventoryRepository.save(offer);
    }

    private boolean isValidTransition(String currentStatus, String nextStatus) {
        String current = normalizeOrderStatus(currentStatus);
        if (current.equals(nextStatus)) {
            return true;
        }
        return switch (current) {
            case "pending" -> List.of("shifting", "rejected", "cancelled").contains(nextStatus);
            case "shifting" -> "delivered".equals(nextStatus);
            default -> false;
        };
    }

    private void populateOrderDisplayFields(Order order) {
        Optional<Product> productOpt = productRepository.findById(order.getProductId());
        if (productOpt.isPresent()) {
            Product p = productOpt.get();
            if (order.getProductName() == null || order.getProductName().isBlank()) {
                order.setProductName(p.getName());
            }
            if (order.getProductQuantity() == null) {
                order.setProductQuantity(order.getQuantity());
            }
        }

        Optional<Farmer> farmerOpt = farmerRepository.findById(order.getFarmerId());
        if (farmerOpt.isPresent()) {
            Farmer f = farmerOpt.get();
            if (order.getFarmerName() == null || order.getFarmerName().isBlank()) {
                order.setFarmerName(f.getFullName());
            }
            if (order.getFarmerPhone() == null || order.getFarmerPhone().isBlank()) {
                order.setFarmerPhone(f.getPhone());
            }
            if (order.getFarmerAddress() == null || order.getFarmerAddress().isBlank()) {
                order.setFarmerAddress(f.getAddress());
            }
        }
    }

    /**
     * Get all orders
     */
    @Transactional(readOnly = true)
    public List<Order> getAllOrders() {
        logger.info("Fetching all orders");
        return orderRepository.findAll();
    }

    /**
     * Get orders by status
     */
    @Transactional(readOnly = true)
    public List<Order> getOrdersByStatus(String status) {
        logger.info("Fetching orders with status: {}", status);
        return orderRepository.findByStatus(status);
    }

    /**
     * Get order statistics
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getOrderStatistics() {
        logger.info("Calculating order statistics");
        
        Map<String, Object> stats = new HashMap<>();
        List<Order> allOrders = orderRepository.findAll();
        
        long totalOrders = allOrders.size();
        long pendingOrders = allOrders.stream().filter(o -> "pending".equals(o.getStatus())).count();
        long shiftingOrders = allOrders.stream().filter(o -> "shifting".equals(o.getStatus())).count();
        long deliveredOrders = allOrders.stream().filter(o -> "delivered".equals(o.getStatus())).count();
        long cancelledOrders = allOrders.stream().filter(o -> "cancelled".equals(o.getStatus())).count();
        
        double totalRevenue = allOrders.stream()
                .filter(o -> "delivered".equals(o.getStatus()))
                .mapToDouble(Order::getTotalPrice)
                .sum();
        
        stats.put("totalOrders", totalOrders);
        stats.put("pendingOrders", pendingOrders);
        stats.put("shiftingOrders", shiftingOrders);
        stats.put("deliveredOrders", deliveredOrders);
        stats.put("cancelledOrders", cancelledOrders);
        stats.put("totalRevenue", totalRevenue);
        
        return stats;
    }
}

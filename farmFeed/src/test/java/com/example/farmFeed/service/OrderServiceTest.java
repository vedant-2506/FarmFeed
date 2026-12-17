package com.example.farmFeed.service;

import com.example.farmFeed.entity.Cart;
import com.example.farmFeed.entity.Order;
import com.example.farmFeed.entity.Product;
import com.example.farmFeed.entity.VendorInventory;
import com.example.farmFeed.repository.CartRepository;
import com.example.farmFeed.repository.FarmerRepository;
import com.example.farmFeed.repository.OrderRepository;
import com.example.farmFeed.repository.ProductRepository;
import com.example.farmFeed.repository.VendorInventoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private FarmerRepository farmerRepository;
    @Mock
    private CartRepository cartRepository;
    @Mock
    private VendorInventoryRepository vendorInventoryRepository;

    @InjectMocks
    private OrderService orderService;

    private Cart cart;
    private VendorInventory offer;
    private Product product;

    @BeforeEach
    void setUp() {
        cart = Cart.builder()
                .farmerId(7L)
                .productId(11L)
                .vendorId(3L)
                .quantity(2)
                .build();
        offer = VendorInventory.builder()
                .vendorId(3L)
                .fertilizerId(11L)
                .vendorPrice(37.5)
                .quantityInStock(8)
                .isActive(true)
                .build();
        product = Product.builder()
                .id(11L)
                .name("Organic Fertilizer")
                .build();
    }

    @Test
    void checkoutUsesPersistedCartAndSellerPriceThenClearsCart() {
        when(cartRepository.findByFarmerIdForUpdate(7L)).thenReturn(List.of(cart));
        when(vendorInventoryRepository.findActiveOfferForUpdate(3L, 11L)).thenReturn(Optional.of(offer));
        when(productRepository.findById(11L)).thenReturn(Optional.of(product));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(vendorInventoryRepository.save(any(VendorInventory.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = orderService.createOrdersFromCart(
                7L, "12 Farm Road, Pune, Maharashtra 411001", "cash", "A Farmer", "9876543210");

        Order createdOrder = (Order) ((List<?>) result.get("orders")).getFirst();
        assertEquals(7L, createdOrder.getFarmerId());
        assertEquals(3L, createdOrder.getVendorId());
        assertEquals(75.0, createdOrder.getTotalPrice());
        assertEquals("A Farmer", createdOrder.getFarmerName());
        assertEquals("9876543210", createdOrder.getFarmerPhone());
        assertEquals(6, offer.getQuantityInStock());
        verify(cartRepository).deleteAll(List.of(cart));
    }

    @Test
    void checkoutRejectsQuantityAboveSellerStockWithoutCreatingOrder() {
        cart.setQuantity(9);
        when(cartRepository.findByFarmerIdForUpdate(7L)).thenReturn(List.of(cart));
        when(vendorInventoryRepository.findActiveOfferForUpdate(3L, 11L)).thenReturn(Optional.of(offer));

        assertThrows(IllegalArgumentException.class, () -> orderService.createOrdersFromCart(
                7L, "12 Farm Road, Pune, Maharashtra 411001", "cash", "A Farmer", "9876543210"));

        assertEquals(8, offer.getQuantityInStock());
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void checkoutRejectsUnsupportedPaymentBeforeReadingCart() {
        assertThrows(IllegalArgumentException.class, () -> orderService.createOrdersFromCart(
                7L, "12 Farm Road, Pune, Maharashtra 411001", "online", "A Farmer", "9876543210"));

        verify(cartRepository, never()).findByFarmerIdForUpdate(7L);
    }
}

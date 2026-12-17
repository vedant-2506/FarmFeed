package com.example.farmFeed.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.servlet.http.HttpServletRequest;
import com.example.farmFeed.config.SessionIdentity;
import com.example.farmFeed.entity.Vendor;
import com.example.farmFeed.service.VendorService;
import java.util.Optional;
import java.util.Map;
import java.util.HashMap;

@RestController
@CrossOrigin(origins = "*")
@RequestMapping("/api/shopkeeper")
public class VendorController {

    private static final Logger logger = LoggerFactory.getLogger(VendorController.class);

    @Autowired
    private VendorService service;

    @Autowired
    private SessionIdentity sessionIdentity;

    @ModelAttribute
    public void authorizeVendorData(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path.matches(".*/api/shopkeeper/\\d+")) {
            Long vendorId = Long.valueOf(path.substring(path.lastIndexOf('/') + 1));
            sessionIdentity.requireUser(request, "vendor", vendorId);
        } else if (path.endsWith("/api/shopkeeper/reset-password")) {
            sessionIdentity.requireRole(request, "vendor");
        }
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody Vendor vendor) {
        try {
            if (service.findByEmail(vendor.getEmail()).isPresent()) {
                return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", "Email already registered"));
            }

            if (service.findByLicenseNumber(vendor.getLicenseNumber()).isPresent()) {
                return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", "License number already registered"));
            }

            Vendor saved = service.register(vendor);

            return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "Registration successful",
                "shop_id", saved.getId(),
                "email", saved.getEmail(),
                "shop_name", saved.getShopName(),
                "owner_name", saved.getOwnerName(),
                "phone", saved.getPhone()
            ));
        } catch (Exception e) {
            logger.error("Registration failed with error: {}", e.getMessage(), e);
            return ResponseEntity.badRequest()
                .body(Map.of("success", false, "error", "Registration failed: " + e.getMessage()));
        }
    }

    /**
     * POST /api/shopkeeper/login - Login vendor with email and password
     */
    @PostMapping("/login")
    public ResponseEntity<?> login(
            @RequestBody Map<String, String> credentials,
            HttpServletRequest request) {
        try {
            String email = credentials.get("email");
            String password = credentials.get("password");

            logger.info("Login attempt for vendor email: {}", email);

            if (email == null || password == null) {
                logger.warn("Login attempt without email or password");
                return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", "Email and password required"));
            }

            Optional<Vendor> vendor = service.login(email, password);

            if (vendor.isPresent()) {
                Vendor v = vendor.get();
                sessionIdentity.establish(request, "vendor", v.getId());
                logger.info("Login successful for vendor email: {}", email);
                return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "Login successful",
                    "shop_id", v.getId(),
                    "email", v.getEmail(),
                    "shop_name", v.getShopName(),
                    "owner_name", v.getOwnerName(),
                    "licence_number", v.getLicenseNumber(),
                    "shop_address", v.getShopAddress()
                ));
            } else {
                logger.warn("Login failed - invalid credentials for vendor email: {}", email);
                return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", "Invalid email or password"));
            }
        } catch (Exception e) {
            logger.error("Login error: {}", e.getMessage(), e);
            return ResponseEntity.badRequest()
                .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * GET /api/shopkeeper/{id} - Get vendor details by ID
     */
    @GetMapping("/{id}")
    public ResponseEntity<?> getVendor(@PathVariable Long id) {
        try {
            Optional<Vendor> vendor = service.getVendorById(id);
            if (vendor.isPresent()) {
                logger.info("Vendor fetched: {}", id);
                Vendor v = vendor.get();
                Map<String, Object> response = new HashMap<>();
                response.put("success", true);
                response.put("shop_id", v.getId());
                response.put("shop_name", v.getShopName());
                response.put("owner_name", v.getOwnerName());
                response.put("email", v.getEmail());
                response.put("phone", v.getPhone());
                response.put("shop_address", v.getShopAddress());
                response.put("license_number", v.getLicenseNumber());
                return ResponseEntity.ok(response);
            } else {
                logger.warn("Vendor not found: {}", id);
                return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", "Vendor not found"));
            }
        } catch (Exception e) {
            logger.error("Error fetching vendor: {}", e.getMessage(), e);
            return ResponseEntity.badRequest()
                .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * POST /api/shopkeeper/reset-password - Reset vendor password
     */
    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(
            @RequestBody Map<String, String> request,
            HttpServletRequest httpRequest) {
        try {
            String email = request.get("email");
            String newPassword = request.get("password");

            if (email == null || newPassword == null) {
                return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", "Email and password required"));
            }

            long vendorId = sessionIdentity.authenticatedUserId(httpRequest, "vendor");
            Optional<Vendor> vendor = service.findById(vendorId);
            if (vendor.isEmpty()) {
                return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", "Vendor not found"));
            }

            Vendor v = vendor.get();
            if (email != null && !email.equalsIgnoreCase(v.getEmail())) {
                return ResponseEntity.status(403)
                    .body(Map.of("success", false, "error", "You can only change your own password"));
            }
            v.setPassword(newPassword);
            service.register(v);

            logger.info("Password reset successful for vendor email: {}", email);
            return ResponseEntity.ok(Map.of("success", true, "message", "Password reset successful"));
        } catch (Exception e) {
            logger.error("Password reset error: {}", e.getMessage(), e);
            return ResponseEntity.badRequest()
                .body(Map.of("success", false, "error", "Password reset failed: " + e.getMessage()));
        }
    }
}

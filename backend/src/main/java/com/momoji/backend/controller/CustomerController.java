package com.momoji.backend.controller;

import com.momoji.backend.exception.ApiException;
import com.momoji.backend.model.Category;
import com.momoji.backend.model.Geofence;
import com.momoji.backend.model.MenuItem;
import com.momoji.backend.model.Order;
import com.momoji.backend.model.Restaurant;
import com.momoji.backend.model.Session;
import com.momoji.backend.model.SessionStatus;
import com.momoji.backend.model.TableEntity;
import com.momoji.backend.repository.CategoryRepository;
import com.momoji.backend.repository.MenuItemRepository;
import com.momoji.backend.repository.OrderRepository;
import com.momoji.backend.repository.RestaurantRepository;
import com.momoji.backend.repository.SessionRepository;
import com.momoji.backend.repository.TableRepository;
import com.momoji.backend.service.GeofenceService;
import com.momoji.backend.service.SessionResolverService;
import com.momoji.backend.socket.SocketManager;
import org.bson.types.ObjectId;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class CustomerController {

    private final RestaurantRepository restaurantRepository;
    private final CategoryRepository categoryRepository;
    private final MenuItemRepository menuItemRepository;
    private final SessionRepository sessionRepository;
    private final OrderRepository orderRepository;
    private final TableRepository tableRepository;
    private final GeofenceService geofenceService;
    private final SessionResolverService sessionResolverService;
    private final SocketManager socketManager;
    private final ResponseMapper responseMapper;

    public CustomerController(
            RestaurantRepository restaurantRepository,
            CategoryRepository categoryRepository,
            MenuItemRepository menuItemRepository,
            SessionRepository sessionRepository,
            OrderRepository orderRepository,
            TableRepository tableRepository,
            GeofenceService geofenceService,
            SessionResolverService sessionResolverService,
            SocketManager socketManager,
            ResponseMapper responseMapper
    ) {
        this.restaurantRepository = restaurantRepository;
        this.categoryRepository = categoryRepository;
        this.menuItemRepository = menuItemRepository;
        this.sessionRepository = sessionRepository;
        this.orderRepository = orderRepository;
        this.tableRepository = tableRepository;
        this.geofenceService = geofenceService;
        this.sessionResolverService = sessionResolverService;
        this.socketManager = socketManager;
        this.responseMapper = responseMapper;
    }

    @GetMapping("/menu")
    public ResponseEntity<Map<String, Object>> getMenu(
            @RequestParam(name = "table", required = false) String qrToken
    ) {
        TableEntity table;
        Session activeSession;

        if (qrToken == null || qrToken.isBlank()) {
            table = tableRepository.findFirstByIsActiveTrueOrderByTableNumberAsc().orElse(null);
            if (table == null) {
                return error(HttpStatus.NOT_FOUND, "No active tables configured in the restaurant.");
            }
            activeSession = sessionRepository.findByTableIdAndStatus(table.getId(), SessionStatus.ACTIVE).orElse(null);
        } else {
            SessionResolverService.TableScanResult resolved = sessionResolverService.resolveTableScan(qrToken);
            table = resolved.table();
            activeSession = resolved.activeSession();
        }

        if (table == null) {
            return error(HttpStatus.NOT_FOUND, "Invalid or inactive table");
        }

        Restaurant restaurant = restaurantRepository.findAll().stream().findFirst().orElse(null);
        if (restaurant == null) {
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "Restaurant configuration not found");
        }

        boolean isHoursOpen = geofenceService.isWithinOperatingHours(
                restaurant.getOpeningTime(),
                restaurant.getClosingTime()
        );
        boolean orderingEnabled = Boolean.TRUE.equals(restaurant.getIsOpen()) && isHoursOpen;
        String reason = (!Boolean.TRUE.equals(restaurant.getIsOpen()) || !isHoursOpen)
                ? "Restaurant closed"
                : null;

        List<Category> categories = categoryRepository.findAllByOrderByDisplayOrderAsc();
        List<MenuItem> menuItems = menuItemRepository.findByIsAvailableTrue();

        Map<String, Object> restaurantMap = new LinkedHashMap<>();
        restaurantMap.put("name", restaurant.getName());
        restaurantMap.put("logoUrl", restaurant.getLogoUrl());
        restaurantMap.put("banners", restaurant.getBanners());
        restaurantMap.put("isOpen", restaurant.getIsOpen());
        restaurantMap.put("openingTime", restaurant.getOpeningTime());
        restaurantMap.put("closingTime", restaurant.getClosingTime());
        restaurantMap.put("geofence", restaurant.getGeofence());

        Map<String, Object> tableMap = new LinkedHashMap<>();
        tableMap.put("id", table.getId());
        tableMap.put("tableNumber", table.getTableNumber());
        tableMap.put("qrToken", table.getQrToken());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", true);
        body.put("restaurant", restaurantMap);
        body.put("table", tableMap);
        body.put("activeSessionId", activeSession != null ? activeSession.getId() : null);
        body.put("categories", categories);
        body.put("menuItems", menuItems);
        body.put("orderingEnabled", orderingEnabled);
        body.put("reason", reason);
        return ResponseEntity.ok(body);
    }

    @PostMapping("/orders")
    public ResponseEntity<Map<String, Object>> createOrder(@RequestBody(required = false) Map<String, Object> body) {
        try {
            if (body == null) {
                return error(HttpStatus.BAD_REQUEST, "Missing required order items");
            }

            Object rawItems = body.get("items");
            if (!(rawItems instanceof List<?> itemsList) || itemsList.isEmpty()) {
                return error(HttpStatus.BAD_REQUEST, "Missing required order items");
            }

            Double latitude = toDouble(body.get("latitude"));
            Double longitude = toDouble(body.get("longitude"));
            if (latitude == null || longitude == null) {
                return error(HttpStatus.BAD_REQUEST, "GPS coordinates are required to place an order");
            }

            String qrToken = body.get("qrToken") instanceof String s ? s : null;
            TableEntity table;
            if (qrToken == null || qrToken.isBlank()) {
                table = tableRepository.findFirstByIsActiveTrueOrderByTableNumberAsc().orElse(null);
            } else {
                table = tableRepository.findByQrTokenAndIsActiveTrue(qrToken).orElse(null);
            }
            if (table == null) {
                return error(HttpStatus.NOT_FOUND, "Invalid or inactive table");
            }

            Restaurant restaurant = restaurantRepository.findAll().stream().findFirst().orElse(null);
            if (restaurant == null) {
                return error(HttpStatus.INTERNAL_SERVER_ERROR, "Restaurant configuration not found");
            }

            boolean isHoursOpen = geofenceService.isWithinOperatingHours(
                    restaurant.getOpeningTime(),
                    restaurant.getClosingTime()
            );
            if (!Boolean.TRUE.equals(restaurant.getIsOpen()) || !isHoursOpen) {
                return error(HttpStatus.BAD_REQUEST, "Restaurant closed");
            }

            Geofence geofence = restaurant.getGeofence();
            if (geofence != null
                    && geofence.getLatitude() != null
                    && geofence.getLongitude() != null
                    && geofence.getRadiusMeters() != null) {
                boolean inGeofence = geofenceService.isWithinGeofence(
                        geofence.getLatitude(),
                        geofence.getLongitude(),
                        latitude,
                        longitude,
                        geofence.getRadiusMeters()
                );
                if (!inGeofence) {
                    return error(HttpStatus.BAD_REQUEST, "Outside delivery area");
                }
            }

            List<SessionResolverService.OrderItemInput> itemInputs = new ArrayList<>();
            for (Object entry : itemsList) {
                if (!(entry instanceof Map<?, ?> m)) {
                    return error(HttpStatus.BAD_REQUEST, "Invalid order item payload");
                }
                Object menuItemIdObj = m.get("menuItemId");
                Object qtyObj = m.get("quantity");
                if (menuItemIdObj == null) {
                    return error(HttpStatus.BAD_REQUEST, "Menu item ID is required");
                }
                int qty = qtyObj instanceof Number n ? n.intValue() : 1;
                itemInputs.add(new SessionResolverService.OrderItemInput(menuItemIdObj.toString(), qty));
            }

            SessionResolverService.PlaceOrderResult result = sessionResolverService.placeOrder(table.getId(), itemInputs);
            Map<String, Object> populatedOrder = responseMapper.toPopulatedOrder(result.order(), table);

            socketManager.emitToAdmin("order:new", populatedOrder);

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("success", true);
            res.put("order", populatedOrder);
            res.put("sessionId", result.session().getId());
            return ResponseEntity.status(HttpStatus.CREATED).body(res);
        } catch (ApiException ex) {
            return error(ex.getStatus(), ex.getMessage());
        } catch (Exception ex) {
            return error(HttpStatus.BAD_REQUEST, ex.getMessage() != null ? ex.getMessage() : "Failed to place order");
        }
    }

    @GetMapping("/session/{sessionId}")
    public ResponseEntity<Map<String, Object>> getSession(@PathVariable String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return error(HttpStatus.BAD_REQUEST, "Session ID is required");
        }
        if (!ObjectId.isValid(sessionId)) {
            return error(HttpStatus.NOT_FOUND, "Session not found");
        }

        Session session = sessionRepository.findById(sessionId).orElse(null);
        if (session == null) {
            return error(HttpStatus.NOT_FOUND, "Session not found");
        }

        TableEntity table = session.getTableId() != null
                ? tableRepository.findById(session.getTableId()).orElse(null)
                : null;
        Map<String, Object> populatedSession = responseMapper.toPopulatedSession(session, table);
        List<Order> orders = orderRepository.findBySessionIdOrderByCreatedAtAsc(sessionId);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("session", populatedSession);
        res.put("orders", orders);
        return ResponseEntity.ok(res);
    }

    private Double toDouble(Object val) {
        if (val instanceof Number n) {
            return n.doubleValue();
        }
        if (val instanceof String s && !s.isBlank()) {
            try {
                return Double.parseDouble(s);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private ResponseEntity<Map<String, Object>> error(HttpStatus status, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("error", message);
        return ResponseEntity.status(status).body(body);
    }
}

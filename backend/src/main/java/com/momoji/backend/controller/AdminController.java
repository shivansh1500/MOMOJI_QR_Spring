package com.momoji.backend.controller;

import com.momoji.backend.model.Category;
import com.momoji.backend.model.Geofence;
import com.momoji.backend.model.MenuItem;
import com.momoji.backend.model.Order;
import com.momoji.backend.model.OrderStatus;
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
import com.momoji.backend.service.CloudinaryService;
import com.momoji.backend.service.PdfService;
import com.momoji.backend.service.QrService;
import com.momoji.backend.socket.SocketManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final OrderRepository orderRepository;
    private final SessionRepository sessionRepository;
    private final TableRepository tableRepository;
    private final CategoryRepository categoryRepository;
    private final MenuItemRepository menuItemRepository;
    private final RestaurantRepository restaurantRepository;
    private final MongoTemplate mongoTemplate;
    private final SocketManager socketManager;
    private final QrService qrService;
    private final PdfService pdfService;
    private final CloudinaryService cloudinaryService;
    private final ResponseMapper responseMapper;

    public AdminController(
            OrderRepository orderRepository,
            SessionRepository sessionRepository,
            TableRepository tableRepository,
            CategoryRepository categoryRepository,
            MenuItemRepository menuItemRepository,
            RestaurantRepository restaurantRepository,
            MongoTemplate mongoTemplate,
            SocketManager socketManager,
            QrService qrService,
            PdfService pdfService,
            CloudinaryService cloudinaryService,
            ResponseMapper responseMapper
    ) {
        this.orderRepository = orderRepository;
        this.sessionRepository = sessionRepository;
        this.tableRepository = tableRepository;
        this.categoryRepository = categoryRepository;
        this.menuItemRepository = menuItemRepository;
        this.restaurantRepository = restaurantRepository;
        this.mongoTemplate = mongoTemplate;
        this.socketManager = socketManager;
        this.qrService = qrService;
        this.pdfService = pdfService;
        this.cloudinaryService = cloudinaryService;
        this.responseMapper = responseMapper;
    }

    // ---------------- ORDERS ----------------

    @GetMapping("/orders")
    public ResponseEntity<Map<String, Object>> getOrders(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int limit
    ) {
        int pageNum = Math.max(1, page);
        int limitNum = Math.max(1, limit);
        Pageable pageable = PageRequest.of(pageNum - 1, limitNum, Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<Order> orderPage;
        if (status != null && !status.isBlank()) {
            OrderStatus orderStatus = OrderStatus.valueOf(status);
            orderPage = orderRepository.findByStatus(orderStatus, pageable);
        } else {
            orderPage = orderRepository.findAll(pageable);
        }

        Map<String, TableEntity> tableMap = tableRepository.findAll().stream()
                .collect(Collectors.toMap(TableEntity::getId, Function.identity()));

        List<Map<String, Object>> orders = orderPage.getContent().stream()
                .map(o -> responseMapper.toPopulatedOrder(o, tableMap.get(o.getTableId())))
                .toList();

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("total", orderPage.getTotalElements());
        res.put("page", pageNum);
        res.put("limit", limitNum);
        res.put("orders", orders);
        return ResponseEntity.ok(res);
    }

    @PatchMapping("/orders/{id}/accept")
    public ResponseEntity<Map<String, Object>> acceptOrder(@PathVariable String id) {
        Order order = orderRepository.findById(id).orElse(null);
        if (order == null) {
            return error(HttpStatus.NOT_FOUND, "Order not found");
        }
        if (order.getStatus() != OrderStatus.ORDERED) {
            return error(HttpStatus.BAD_REQUEST, "Cannot accept order");
        }

        order.setStatus(OrderStatus.ACCEPTED);
        order.setAcceptedAt(Instant.now());
        order = orderRepository.save(order);

        TableEntity table = order.getTableId() != null
                ? tableRepository.findById(order.getTableId()).orElse(null)
                : null;
        Map<String, Object> populatedOrder = responseMapper.toPopulatedOrder(order, table);

        socketManager.emitToAdmin("order:updated", populatedOrder);
        return successWith("order", populatedOrder);
    }

    @PatchMapping("/orders/{id}/reject")
    public ResponseEntity<Map<String, Object>> rejectOrder(@PathVariable String id) {
        Order order = orderRepository.findById(id).orElse(null);
        if (order == null) {
            return error(HttpStatus.NOT_FOUND, "Order not found");
        }
        if (order.getStatus() != OrderStatus.ORDERED) {
            return error(HttpStatus.BAD_REQUEST, "Cannot reject order");
        }

        order.setStatus(OrderStatus.REJECTED);
        order = orderRepository.save(order);

        if (order.getSessionId() != null) {
            Session session = sessionRepository.findById(order.getSessionId()).orElse(null);
            if (session != null) {
                session.setTotalAmount(Math.max(0.0, session.getTotalAmount() - order.getTotalAmount()));
                sessionRepository.save(session);
            }
        }

        TableEntity table = order.getTableId() != null
                ? tableRepository.findById(order.getTableId()).orElse(null)
                : null;
        Map<String, Object> populatedOrder = responseMapper.toPopulatedOrder(order, table);

        socketManager.emitToAdmin("order:updated", populatedOrder);
        return successWith("order", populatedOrder);
    }

    @PatchMapping("/orders/{id}/paid")
    public ResponseEntity<Map<String, Object>> payOrder(@PathVariable String id) {
        Order order = orderRepository.findById(id).orElse(null);
        if (order == null) {
            return error(HttpStatus.NOT_FOUND, "Order not found");
        }

        order.setStatus(OrderStatus.PAID);
        order.setPaidAt(Instant.now());
        order = orderRepository.save(order);

        TableEntity table = order.getTableId() != null
                ? tableRepository.findById(order.getTableId()).orElse(null)
                : null;
        Map<String, Object> populatedOrder = responseMapper.toPopulatedOrder(order, table);

        socketManager.emitToAdmin("order:updated", populatedOrder);

        long unpaid = orderRepository.countBySessionIdAndStatusNot(order.getSessionId(), OrderStatus.PAID);
        if (unpaid == 0 && order.getSessionId() != null) {
            Session session = sessionRepository.findById(order.getSessionId()).orElse(null);
            if (session != null && session.getStatus() == SessionStatus.ACTIVE) {
                session.setStatus(SessionStatus.CLOSED);
                session.setClosedAt(Instant.now());
                session = sessionRepository.save(session);

                Map<String, Object> closedPayload = new LinkedHashMap<>();
                closedPayload.put("tableId", session.getTableId());
                closedPayload.put("sessionId", session.getId());
                socketManager.emitToAdmin("session:closed", closedPayload);
            }
        }

        return successWith("order", populatedOrder);
    }

    @PatchMapping("/sessions/{id}/close")
    public ResponseEntity<Map<String, Object>> closeSession(@PathVariable String id) {
        Session session = sessionRepository.findById(id).orElse(null);
        if (session == null) {
            return error(HttpStatus.NOT_FOUND, "Session not found");
        }

        Instant now = Instant.now();
        session.setStatus(SessionStatus.CLOSED);
        session.setClosedAt(now);
        session = sessionRepository.save(session);

        List<Order> pendingOrders = orderRepository.findBySessionIdAndStatusIn(
                session.getId(),
                List.of(OrderStatus.ORDERED, OrderStatus.ACCEPTED)
        );
        for (Order o : pendingOrders) {
            o.setStatus(OrderStatus.PAID);
            o.setPaidAt(now);
        }
        if (!pendingOrders.isEmpty()) {
            orderRepository.saveAll(pendingOrders);
        }

        Map<String, Object> closedPayload = new LinkedHashMap<>();
        closedPayload.put("tableId", session.getTableId());
        closedPayload.put("sessionId", session.getId());
        socketManager.emitToAdmin("session:closed", closedPayload);

        return successWith("session", session);
    }

    // ---------------- TABLES ----------------

    @GetMapping("/tables")
    public ResponseEntity<Map<String, Object>> getTables() {
        List<TableEntity> tables = tableRepository.findAllByOrderByTableNumberAsc();
        Set<String> activeTableIds = sessionRepository.findByStatus(SessionStatus.ACTIVE).stream()
                .map(Session::getTableId)
                .collect(Collectors.toSet());

        List<Map<String, Object>> tablesWithStatus = tables.stream()
                .map(t -> responseMapper.toTableWithStatus(t, activeTableIds.contains(t.getId())))
                .toList();

        return successWith("tables", tablesWithStatus);
    }

    @PostMapping("/tables")
    public ResponseEntity<Map<String, Object>> createTable(@RequestBody(required = false) Map<String, Object> body) {
        Integer tableNumber = body != null && body.get("tableNumber") instanceof Number n
                ? n.intValue()
                : null;
        if (tableNumber == null || tableNumber == 0) {
            return error(HttpStatus.BAD_REQUEST, "Table number is required");
        }

        if (tableRepository.findByTableNumber(tableNumber).isPresent()) {
            return error(HttpStatus.BAD_REQUEST, "Table number " + tableNumber + " already exists");
        }

        byte[] bytes = new byte[24];
        SECURE_RANDOM.nextBytes(bytes);
        String qrToken = HexFormat.of().formatHex(bytes);

        TableEntity table = tableRepository.save(new TableEntity(tableNumber, qrToken, true));

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("table", table);
        return ResponseEntity.status(HttpStatus.CREATED).body(res);
    }

    @PatchMapping("/tables/{id}")
    public ResponseEntity<Map<String, Object>> patchTable(
            @PathVariable String id,
            @RequestBody(required = false) Map<String, Object> body
    ) {
        TableEntity table = tableRepository.findById(id).orElse(null);
        if (table == null) {
            return error(HttpStatus.NOT_FOUND, "Table not found");
        }

        if (body != null && body.get("isActive") instanceof Boolean isActive) {
            table.setIsActive(isActive);
        }
        table = tableRepository.save(table);
        return successWith("table", table);
    }

    @GetMapping("/tables/{id}/qr")
    public ResponseEntity<?> getTableQR(@PathVariable String id) throws Exception {
        TableEntity table = tableRepository.findById(id).orElse(null);
        if (table == null) {
            return error(HttpStatus.NOT_FOUND, "Table not found");
        }

        byte[] qrBuffer = qrService.generateQRBuffer(table.getQrToken());
        byte[] pdfBytes = pdfService.createTableQRPDF(table.getTableNumber(), qrBuffer);

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=table_" + table.getTableNumber() + "_qr.pdf")
                .body(pdfBytes);
    }

    // ---------------- CATEGORIES ----------------

    @GetMapping("/categories")
    public ResponseEntity<Map<String, Object>> getCategories() {
        List<Category> categories = categoryRepository.findAllByOrderByDisplayOrderAsc();
        return successWith("categories", categories);
    }

    @PostMapping("/categories")
    public ResponseEntity<Map<String, Object>> createCategory(@RequestBody(required = false) Map<String, Object> body) {
        String name = body != null && body.get("name") instanceof String s ? s : null;
        if (name == null || name.isBlank()) {
            return error(HttpStatus.BAD_REQUEST, "Name is required");
        }
        int displayOrder = body.get("displayOrder") instanceof Number n ? n.intValue() : 0;

        Category category = categoryRepository.save(new Category(name, displayOrder));
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("category", category);
        return ResponseEntity.status(HttpStatus.CREATED).body(res);
    }

    @PatchMapping("/categories/{id}")
    public ResponseEntity<Map<String, Object>> patchCategory(
            @PathVariable String id,
            @RequestBody(required = false) Map<String, Object> body
    ) {
        Category category = categoryRepository.findById(id).orElse(null);
        if (category == null) {
            return error(HttpStatus.NOT_FOUND, "Category not found");
        }

        if (body != null) {
            if (body.get("name") instanceof String name) {
                category.setName(name);
            }
            if (body.get("displayOrder") instanceof Number order) {
                category.setDisplayOrder(order.intValue());
            }
        }
        category = categoryRepository.save(category);
        return successWith("category", category);
    }

    @DeleteMapping("/categories/{id}")
    public ResponseEntity<Map<String, Object>> deleteCategory(@PathVariable String id) {
        long count = menuItemRepository.countByCategoryId(id);
        if (count > 0) {
            return error(HttpStatus.BAD_REQUEST, "Cannot delete category containing menu items");
        }

        categoryRepository.deleteById(id);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("message", "Category deleted");
        return ResponseEntity.ok(res);
    }

    // ---------------- MENU ITEMS ----------------

    @GetMapping("/menu-items")
    public ResponseEntity<Map<String, Object>> getMenuItems(
            @RequestParam(required = false) String categoryId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int limit
    ) {
        int pageNum = Math.max(1, page);
        int limitNum = Math.max(1, limit);
        Pageable pageable = PageRequest.of(pageNum - 1, limitNum);

        Page<MenuItem> itemPage = (categoryId != null && !categoryId.isBlank())
                ? menuItemRepository.findByCategoryId(categoryId, pageable)
                : menuItemRepository.findAll(pageable);

        Map<String, Category> categoryMap = categoryRepository.findAll().stream()
                .collect(Collectors.toMap(Category::getId, Function.identity()));

        List<Map<String, Object>> items = itemPage.getContent().stream()
                .map(item -> responseMapper.toPopulatedMenuItem(item, categoryMap.get(item.getCategoryId())))
                .toList();

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("total", itemPage.getTotalElements());
        res.put("page", pageNum);
        res.put("limit", limitNum);
        res.put("menuItems", items);
        return ResponseEntity.ok(res);
    }

    @PostMapping("/menu-items")
    public ResponseEntity<Map<String, Object>> createMenuItem(@RequestBody(required = false) Map<String, Object> body) {
        if (body == null) {
            return error(HttpStatus.BAD_REQUEST, "Missing fields");
        }
        String categoryId = body.get("categoryId") instanceof String s ? s : null;
        String name = body.get("name") instanceof String s ? s : null;
        String description = body.get("description") instanceof String s ? s : null;
        Double price = body.get("price") instanceof Number n ? n.doubleValue() : null;

        if (categoryId == null || categoryId.isBlank()
                || name == null || name.isBlank()
                || description == null || description.isBlank()
                || price == null) {
            return error(HttpStatus.BAD_REQUEST, "Missing fields");
        }

        String imageUrl = body.get("imageUrl") instanceof String s ? s : null;
        String finalUrl = (imageUrl != null && !imageUrl.isEmpty())
                ? cloudinaryService.uploadImageToCloudinary(imageUrl)
                : "";
        boolean isAvailable = body.get("isAvailable") instanceof Boolean b ? b : true;

        MenuItem item = menuItemRepository.save(new MenuItem(
                categoryId,
                name,
                description,
                price,
                finalUrl,
                5.0,
                isAvailable
        ));

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("menuItem", item);
        return ResponseEntity.status(HttpStatus.CREATED).body(res);
    }

    @PatchMapping("/menu-items/{id}")
    public ResponseEntity<Map<String, Object>> patchMenuItem(
            @PathVariable String id,
            @RequestBody(required = false) Map<String, Object> body
    ) {
        MenuItem item = menuItemRepository.findById(id).orElse(null);
        if (item == null) {
            return error(HttpStatus.NOT_FOUND, "Item not found");
        }

        if (body != null) {
            if (body.get("categoryId") instanceof String categoryId) {
                item.setCategoryId(categoryId);
            }
            if (body.get("name") instanceof String name) {
                item.setName(name);
            }
            if (body.get("description") instanceof String description) {
                item.setDescription(description);
            }
            if (body.get("price") instanceof Number price) {
                item.setPrice(price.doubleValue());
            }
            if (body.get("isAvailable") instanceof Boolean isAvailable) {
                item.setIsAvailable(isAvailable);
            }
            if (body.get("rating") instanceof Number rating) {
                item.setRating(rating.doubleValue());
            }
            if (body.containsKey("imageUrl")) {
                String imageUrl = body.get("imageUrl") instanceof String s ? s : "";
                if (!imageUrl.equals(item.getImageUrl())) {
                    item.setImageUrl(cloudinaryService.uploadImageToCloudinary(imageUrl));
                }
            }
        }

        item = menuItemRepository.save(item);
        return successWith("menuItem", item);
    }

    @DeleteMapping("/menu-items/{id}")
    public ResponseEntity<Map<String, Object>> deleteMenuItem(@PathVariable String id) {
        menuItemRepository.deleteById(id);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("message", "Item deleted");
        return ResponseEntity.ok(res);
    }

    // ---------------- SETTINGS ----------------

    @GetMapping("/settings")
    public ResponseEntity<Map<String, Object>> getSettings() {
        Restaurant settings = restaurantRepository.findAll().stream().findFirst().orElseGet(() -> {
            Restaurant created = new Restaurant();
            created.setName("Momoji");
            created.setBanners(new ArrayList<>());
            created.setIsOpen(true);
            created.setOpeningTime("09:00");
            created.setClosingTime("22:00");
            created.setGeofence(new Geofence(28.6139, 77.2090, 100.0));
            return restaurantRepository.save(created);
        });
        return successWith("settings", settings);
    }

    @PatchMapping("/settings")
    public ResponseEntity<Map<String, Object>> patchSettings(@RequestBody(required = false) Map<String, Object> body) {
        Restaurant settings = restaurantRepository.findAll().stream().findFirst().orElseGet(Restaurant::new);

        if (body != null) {
            if (body.get("name") instanceof String name) {
                settings.setName(name);
            }
            if (body.get("isOpen") instanceof Boolean isOpen) {
                settings.setIsOpen(isOpen);
            }
            if (body.get("openingTime") instanceof String openingTime) {
                settings.setOpeningTime(openingTime);
            }
            if (body.get("closingTime") instanceof String closingTime) {
                settings.setClosingTime(closingTime);
            }
            if (body.get("geofence") instanceof Map<?, ?> geoMap) {
                Geofence current = settings.getGeofence() != null ? settings.getGeofence() : new Geofence();
                double lat = geoMap.get("latitude") instanceof Number n ? n.doubleValue() : current.getLatitude();
                double lng = geoMap.get("longitude") instanceof Number n ? n.doubleValue() : current.getLongitude();
                double rad = geoMap.get("radiusMeters") instanceof Number n ? n.doubleValue() : current.getRadiusMeters();
                settings.setGeofence(new Geofence(lat, lng, rad));
            }
            if (body.containsKey("logoUrl")) {
                String logoUrl = body.get("logoUrl") instanceof String s ? s : "";
                if (!logoUrl.equals(settings.getLogoUrl())) {
                    settings.setLogoUrl(cloudinaryService.uploadImageToCloudinary(logoUrl));
                }
            }
            if (body.get("banners") instanceof List<?> bannersRaw) {
                List<String> processed = new ArrayList<>();
                for (Object b : bannersRaw) {
                    if (b instanceof String bannerStr) {
                        processed.add(cloudinaryService.uploadImageToCloudinary(bannerStr));
                    }
                }
                settings.setBanners(processed);
            }
        }

        settings = restaurantRepository.save(settings);
        return successWith("settings", settings);
    }

    // ---------------- ANALYTICS ----------------

    @GetMapping("/analytics")
    public ResponseEntity<Map<String, Object>> getAnalytics(
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate
    ) {
        PdfService.AnalyticsReportData data = fetchAnalyticsData(startDate, endDate);

        Map<String, Object> dataMap = new LinkedHashMap<>();
        dataMap.put("totalRevenue", data.totalRevenue());
        dataMap.put("totalOrders", data.totalOrders());
        dataMap.put("totalSessions", data.totalSessions());
        dataMap.put("tableBreakdown", data.tableBreakdown());
        dataMap.put("startDate", data.startDate());
        dataMap.put("endDate", data.endDate());

        return successWith("data", dataMap);
    }

    @GetMapping("/analytics/export")
    public ResponseEntity<byte[]> exportAnalytics(
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate
    ) throws Exception {
        PdfService.AnalyticsReportData data = fetchAnalyticsData(startDate, endDate);
        byte[] pdfBytes = pdfService.createAnalyticsPDF(data);

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=momoji_analytics.pdf")
                .body(pdfBytes);
    }

    private PdfService.AnalyticsReportData fetchAnalyticsData(String startDateStr, String endDateStr) {
        Instant startInstant = parseDateParam(startDateStr);
        Instant endInstant = parseDateParam(endDateStr);

        Criteria orderCriteria = Criteria.where("status").is(OrderStatus.PAID.name());
        Criteria sessionCriteria = new Criteria();

        if (startInstant != null || endInstant != null) {
            Criteria dateRangeOrder = Criteria.where("createdAt");
            Criteria dateRangeSession = Criteria.where("createdAt");
            if (startInstant != null) {
                dateRangeOrder = dateRangeOrder.gte(startInstant);
                dateRangeSession = dateRangeSession.gte(startInstant);
            }
            if (endInstant != null) {
                dateRangeOrder = dateRangeOrder.lte(endInstant);
                dateRangeSession = dateRangeSession.lte(endInstant);
            }
            orderCriteria = new Criteria().andOperator(orderCriteria, dateRangeOrder);
            sessionCriteria = dateRangeSession;
        }

        List<Order> paidOrders = mongoTemplate.find(new Query(orderCriteria), Order.class);
        double totalRevenue = paidOrders.stream().mapToDouble(Order::getTotalAmount).sum();
        long totalOrders = paidOrders.size();

        Query sessionQuery = (startInstant != null || endInstant != null) ? new Query(sessionCriteria) : new Query();
        long totalSessions = mongoTemplate.count(sessionQuery, Session.class);

        List<TableEntity> tables = tableRepository.findAll();
        Map<String, double[]> statsByTable = new LinkedHashMap<>();
        Map<String, Integer> tableNumberById = new LinkedHashMap<>();

        for (TableEntity t : tables) {
            statsByTable.put(t.getId(), new double[]{0.0, 0.0});
            tableNumberById.put(t.getId(), t.getTableNumber());
        }

        for (Order o : paidOrders) {
            double[] entry = statsByTable.get(o.getTableId());
            if (entry != null) {
                entry[0] += o.getTotalAmount();
                entry[1] += 1;
            }
        }

        List<PdfService.TableBreakdownRow> tableBreakdown = statsByTable.entrySet().stream()
                .map(e -> new PdfService.TableBreakdownRow(
                        tableNumberById.get(e.getKey()),
                        e.getValue()[0],
                        (long) e.getValue()[1]
                ))
                .sorted(Comparator.comparingInt(PdfService.TableBreakdownRow::tableNumber))
                .toList();

        return new PdfService.AnalyticsReportData(
                totalRevenue,
                totalOrders,
                totalSessions,
                tableBreakdown,
                startDateStr,
                endDateStr
        );
    }

    private Instant parseDateParam(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) {
            return null;
        }
        String trimmed = dateStr.trim();
        if (trimmed.contains("T")) {
            return Instant.parse(trimmed);
        }
        return LocalDate.parse(trimmed).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    private ResponseEntity<Map<String, Object>> successWith(String key, Object value) {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put(key, value);
        return ResponseEntity.ok(res);
    }

    private ResponseEntity<Map<String, Object>> error(HttpStatus status, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("error", message);
        return ResponseEntity.status(status).body(body);
    }
}

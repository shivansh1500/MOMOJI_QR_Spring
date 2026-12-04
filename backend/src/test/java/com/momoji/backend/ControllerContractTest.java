package com.momoji.backend;

import com.momoji.backend.config.AppProperties;
import com.momoji.backend.config.SecurityConfig;
import com.momoji.backend.controller.AdminController;
import com.momoji.backend.controller.AuthController;
import com.momoji.backend.controller.CustomerController;
import com.momoji.backend.controller.HealthController;
import com.momoji.backend.controller.ResponseMapper;
import com.momoji.backend.model.Admin;
import com.momoji.backend.model.Category;
import com.momoji.backend.model.Geofence;
import com.momoji.backend.model.MenuItem;
import com.momoji.backend.model.Order;
import com.momoji.backend.model.OrderItem;
import com.momoji.backend.model.OrderStatus;
import com.momoji.backend.model.Restaurant;
import com.momoji.backend.model.Session;
import com.momoji.backend.model.SessionStatus;
import com.momoji.backend.model.TableEntity;
import com.momoji.backend.repository.AdminRepository;
import com.momoji.backend.repository.CategoryRepository;
import com.momoji.backend.repository.MenuItemRepository;
import com.momoji.backend.repository.OrderRepository;
import com.momoji.backend.repository.RestaurantRepository;
import com.momoji.backend.repository.SessionRepository;
import com.momoji.backend.repository.TableRepository;
import com.momoji.backend.security.JwtAuthenticationFilter;
import com.momoji.backend.security.JwtService;
import com.momoji.backend.security.RestAuthenticationEntryPoint;
import com.momoji.backend.service.CloudinaryService;
import com.momoji.backend.service.GeofenceService;
import com.momoji.backend.service.PdfService;
import com.momoji.backend.service.QrService;
import com.momoji.backend.service.SessionResolverService;
import com.momoji.backend.socket.SocketManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {
        HealthController.class,
        AuthController.class,
        CustomerController.class,
        AdminController.class
})
@Import({
        AppProperties.class,
        SecurityConfig.class,
        JwtService.class,
        JwtAuthenticationFilter.class,
        RestAuthenticationEntryPoint.class,
        GeofenceService.class,
        QrService.class,
        PdfService.class,
        ResponseMapper.class
})
class ControllerContractTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockBean
    private AdminRepository adminRepository;

    @MockBean
    private CategoryRepository categoryRepository;

    @MockBean
    private MenuItemRepository menuItemRepository;

    @MockBean
    private OrderRepository orderRepository;

    @MockBean
    private RestaurantRepository restaurantRepository;

    @MockBean
    private SessionRepository sessionRepository;

    @MockBean
    private TableRepository tableRepository;

    @MockBean
    private MongoTemplate mongoTemplate;

    @MockBean
    private SessionResolverService sessionResolverService;

    @MockBean
    private CloudinaryService cloudinaryService;

    @MockBean
    private SocketManager socketManager;

    @Test
    void healthReturnsOk() throws Exception {
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"));
    }

    @Test
    void adminEndpointsRejectUnauthenticatedWithNodeErrorFormat() throws Exception {
        mockMvc.perform(get("/api/admin/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").value("Unauthorized: Access token missing"));

        mockMvc.perform(get("/api/auth/me").cookie(new Cookie("token", "bad.jwt.token")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").value("Unauthorized: Invalid token"));
    }

    @Test
    void loginSetsHttpOnlyCookieAndReturnsAdminDto() throws Exception {
        String hash = new BCryptPasswordEncoder(10).encode("AdminMomoji123!");
        Admin admin = new Admin("Momoji Admin", "admin@momoji.com", hash, "admin");
        admin.setId("66c000000000000000000001");

        when(adminRepository.findByEmail("admin@momoji.com")).thenReturn(Optional.of(admin));

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@momoji.com\",\"password\":\"AdminMomoji123!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.admin.id").value("66c000000000000000000001"))
                .andExpect(jsonPath("$.admin.email").value("admin@momoji.com"))
                .andReturn();

        String setCookie = result.getResponse().getHeader("Set-Cookie");
        assertNotNull(setCookie);
        org.junit.jupiter.api.Assertions.assertTrue(setCookie.contains("token="));
        org.junit.jupiter.api.Assertions.assertTrue(setCookie.contains("HttpOnly"));
        org.junit.jupiter.api.Assertions.assertTrue(setCookie.contains("SameSite=Strict"));
    }

    @Test
    void customerMenuUsesUnderscoreIdAndTableId() throws Exception {
        TableEntity table = new TableEntity(1, "table1", true);
        table.setId("66c000000000000000000011");

        Restaurant restaurant = new Restaurant();
        restaurant.setName("Momoji Restaurant");
        restaurant.setIsOpen(true);
        restaurant.setOpeningTime("00:00");
        restaurant.setClosingTime("23:59");
        restaurant.setGeofence(new Geofence(28.6139, 77.2090, 50000.0));

        Category cat = new Category("Dim Sums", 1);
        cat.setId("66c000000000000000000021");

        MenuItem item = new MenuItem(cat.getId(), "Crystal Veg Dumpling", "Desc", 280.0, "https://img", 4.8, true);
        item.setId("66c000000000000000000031");

        when(tableRepository.findFirstByIsActiveTrueOrderByTableNumberAsc()).thenReturn(Optional.of(table));
        when(sessionRepository.findByTableIdAndStatus(table.getId(), SessionStatus.ACTIVE)).thenReturn(Optional.empty());
        when(restaurantRepository.findAll()).thenReturn(List.of(restaurant));
        when(categoryRepository.findAllByOrderByDisplayOrderAsc()).thenReturn(List.of(cat));
        when(menuItemRepository.findByIsAvailableTrue()).thenReturn(List.of(item));

        mockMvc.perform(get("/api/menu"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.table.id").value("66c000000000000000000011"))
                .andExpect(jsonPath("$.table.tableNumber").value(1))
                .andExpect(jsonPath("$.table.qrToken").value("table1"))
                .andExpect(jsonPath("$.categories[0]._id").value("66c000000000000000000021"))
                .andExpect(jsonPath("$.menuItems[0]._id").value("66c000000000000000000031"))
                .andExpect(jsonPath("$.orderingEnabled").value(true));
    }

    @Test
    void customerOrderValidatesGeofenceAndEmitsSocketEvent() throws Exception {
        TableEntity table = new TableEntity(1, "table1", true);
        table.setId("66c000000000000000000011");

        Restaurant restaurant = new Restaurant();
        restaurant.setIsOpen(true);
        restaurant.setOpeningTime("00:00");
        restaurant.setClosingTime("23:59");
        restaurant.setGeofence(new Geofence(28.6139, 77.2090, 100.0));

        when(tableRepository.findByQrTokenAndIsActiveTrue("table1")).thenReturn(Optional.of(table));
        when(restaurantRepository.findAll()).thenReturn(List.of(restaurant));

        // Outside geofence
        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrToken\":\"table1\",\"latitude\":28.9,\"longitude\":77.9,\"items\":[{\"menuItemId\":\"66c000000000000000000031\",\"quantity\":1}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").value("Outside delivery area"));

        // Inside geofence
        Session session = new Session(table.getId(), SessionStatus.ACTIVE, 280.0);
        session.setId("66c000000000000000000041");

        Order order = new Order();
        order.setId("66c000000000000000000051");
        order.setSessionId(session.getId());
        order.setTableId(table.getId());
        order.setItems(List.of(new OrderItem("66c000000000000000000031", "Crystal Veg Dumpling", 280.0, 1)));
        order.setTotalAmount(280.0);
        order.setStatus(OrderStatus.ORDERED);
        order.setCreatedAt(Instant.now());

        when(sessionResolverService.placeOrder(eq(table.getId()), any()))
                .thenReturn(new SessionResolverService.PlaceOrderResult(order, session));

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrToken\":\"table1\",\"latitude\":28.6139,\"longitude\":77.2090,\"items\":[{\"menuItemId\":\"66c000000000000000000031\",\"quantity\":1}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.sessionId").value("66c000000000000000000041"))
                .andExpect(jsonPath("$.order._id").value("66c000000000000000000051"))
                .andExpect(jsonPath("$.order.tableId.tableNumber").value(1));

        verify(socketManager).emitToAdmin(eq("order:new"), any());
    }

    @Test
    void adminOrderLifecycleAcceptPayAndAutoCloseSession() throws Exception {
        String token = jwtService.generateToken("66c000000000000000000001", "admin@momoji.com", "admin");
        Cookie authCookie = new Cookie("token", token);

        TableEntity table = new TableEntity(1, "table1", true);
        table.setId("66c000000000000000000011");

        Session session = new Session(table.getId(), SessionStatus.ACTIVE, 280.0);
        session.setId("66c000000000000000000041");

        Order order = new Order();
        order.setId("66c000000000000000000051");
        order.setSessionId(session.getId());
        order.setTableId(table.getId());
        order.setTotalAmount(280.0);
        order.setStatus(OrderStatus.ORDERED);

        when(orderRepository.findById(order.getId())).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(tableRepository.findById(table.getId())).thenReturn(Optional.of(table));
        when(sessionRepository.findById(session.getId())).thenReturn(Optional.of(session));
        when(sessionRepository.save(any(Session.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderRepository.countBySessionIdAndStatusNot(session.getId(), OrderStatus.PAID)).thenReturn(0L);

        // Accept
        mockMvc.perform(patch("/api/admin/orders/" + order.getId() + "/accept").cookie(authCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.order.status").value("ACCEPTED"));

        // Pay -> auto closes session when unpaid == 0
        mockMvc.perform(patch("/api/admin/orders/" + order.getId() + "/paid").cookie(authCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.order.status").value("PAID"));

        verify(socketManager, times(2)).emitToAdmin(eq("order:updated"), any());
        verify(socketManager).emitToAdmin(eq("session:closed"), any());
    }

    @Test
    void adminPdfExportsAndAnalyticsWork() throws Exception {
        String token = jwtService.generateToken("66c000000000000000000001", "admin@momoji.com", "admin");
        Cookie authCookie = new Cookie("token", token);

        TableEntity table = new TableEntity(1, "table1", true);
        table.setId("66c000000000000000000011");

        when(tableRepository.findById(table.getId())).thenReturn(Optional.of(table));
        when(tableRepository.findAll()).thenReturn(List.of(table));
        when(mongoTemplate.find(any(Query.class), eq(Order.class))).thenReturn(List.of());
        when(mongoTemplate.count(any(Query.class), eq(Session.class))).thenReturn(0L);
        when(orderRepository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        mockMvc.perform(get("/api/admin/tables/" + table.getId() + "/qr").cookie(authCookie))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));

        mockMvc.perform(get("/api/admin/analytics").cookie(authCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalRevenue").value(0.0));

        mockMvc.perform(get("/api/admin/analytics/export").cookie(authCookie))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));
    }

    @Test
    void customerOrderWithoutQrTokenDefaultsToFirstActiveTable() throws Exception {
        TableEntity table = new TableEntity(1, "table1", true);
        table.setId("66c000000000000000000011");

        Restaurant restaurant = new Restaurant();
        restaurant.setIsOpen(true);
        restaurant.setOpeningTime("00:00");
        restaurant.setClosingTime("23:59");

        Session session = new Session(table.getId(), SessionStatus.ACTIVE, 280.0);
        session.setId("66c000000000000000000041");

        Order order = new Order();
        order.setId("66c000000000000000000051");
        order.setSessionId(session.getId());
        order.setTableId(table.getId());
        order.setItems(List.of(new OrderItem("66c000000000000000000031", "Crystal Veg Dumpling", 280.0, 1)));
        order.setTotalAmount(280.0);
        order.setStatus(OrderStatus.ORDERED);
        order.setCreatedAt(Instant.now());

        when(tableRepository.findFirstByIsActiveTrueOrderByTableNumberAsc()).thenReturn(Optional.of(table));
        when(restaurantRepository.findAll()).thenReturn(List.of(restaurant));
        when(sessionResolverService.placeOrder(eq(table.getId()), any()))
                .thenReturn(new SessionResolverService.PlaceOrderResult(order, session));

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":28.6139,\"longitude\":77.2090,\"items\":[{\"menuItemId\":\"66c000000000000000000031\",\"quantity\":1}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.sessionId").value("66c000000000000000000041"))
                .andExpect(jsonPath("$.order.tableId.tableNumber").value(1));
    }

    private static void assertNotNull(Object o) {
        org.junit.jupiter.api.Assertions.assertNotNull(o);
    }
}

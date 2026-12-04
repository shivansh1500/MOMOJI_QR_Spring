package com.momoji.backend.service;

import com.momoji.backend.exception.ApiException;
import com.momoji.backend.model.MenuItem;
import com.momoji.backend.model.Order;
import com.momoji.backend.model.OrderItem;
import com.momoji.backend.model.OrderStatus;
import com.momoji.backend.model.Session;
import com.momoji.backend.model.SessionStatus;
import com.momoji.backend.model.TableEntity;
import com.momoji.backend.repository.MenuItemRepository;
import com.momoji.backend.repository.OrderRepository;
import com.momoji.backend.repository.SessionRepository;
import com.momoji.backend.repository.TableRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class SessionResolverService {

    public record OrderItemInput(String menuItemId, Integer quantity) {
    }

    public record TableScanResult(TableEntity table, Session activeSession) {
    }

    public record PlaceOrderResult(Order order, Session session) {
    }

    private final TableRepository tableRepository;
    private final SessionRepository sessionRepository;
    private final MenuItemRepository menuItemRepository;
    private final OrderRepository orderRepository;

    public SessionResolverService(
            TableRepository tableRepository,
            SessionRepository sessionRepository,
            MenuItemRepository menuItemRepository,
            OrderRepository orderRepository
    ) {
        this.tableRepository = tableRepository;
        this.sessionRepository = sessionRepository;
        this.menuItemRepository = menuItemRepository;
        this.orderRepository = orderRepository;
    }

    public TableScanResult resolveTableScan(String qrToken) {
        TableEntity table = tableRepository.findByQrTokenAndIsActiveTrue(qrToken).orElse(null);
        if (table == null) {
            return new TableScanResult(null, null);
        }
        Session activeSession = sessionRepository.findByTableIdAndStatus(table.getId(), SessionStatus.ACTIVE)
                .orElse(null);
        return new TableScanResult(table, activeSession);
    }

    public PlaceOrderResult placeOrder(String tableId, List<OrderItemInput> itemsInput) {
        Session session = sessionRepository.findByTableIdAndStatus(tableId, SessionStatus.ACTIVE)
                .orElseGet(() -> {
                    try {
                        return sessionRepository.save(new Session(tableId, SessionStatus.ACTIVE, 0.0));
                    } catch (DuplicateKeyException ex) {
                        return sessionRepository.findByTableIdAndStatus(tableId, SessionStatus.ACTIVE)
                                .orElseThrow(() -> ex);
                    }
                });

        List<String> itemIds = itemsInput.stream()
                .map(OrderItemInput::menuItemId)
                .toList();

        List<MenuItem> menuItems = menuItemRepository.findByIdIn(itemIds);
        Map<String, MenuItem> menuItemsMap = menuItems.stream()
                .collect(Collectors.toMap(MenuItem::getId, Function.identity()));

        double orderTotal = 0.0;
        List<OrderItem> orderItems = new ArrayList<>();

        for (OrderItemInput input : itemsInput) {
            MenuItem menuItem = menuItemsMap.get(input.menuItemId());
            if (menuItem == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Menu item not found: " + input.menuItemId());
            }
            if (!Boolean.TRUE.equals(menuItem.getIsAvailable())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Menu item is currently unavailable: " + menuItem.getName());
            }
            int qty = input.quantity() != null && input.quantity() >= 1 ? input.quantity() : 1;
            orderTotal += menuItem.getPrice() * qty;

            orderItems.add(new OrderItem(
                    menuItem.getId(),
                    menuItem.getName(),
                    menuItem.getPrice(),
                    qty
            ));
        }

        Order order = new Order();
        order.setSessionId(session.getId());
        order.setTableId(tableId);
        order.setItems(orderItems);
        order.setTotalAmount(orderTotal);
        order.setStatus(OrderStatus.ORDERED);
        order = orderRepository.save(order);

        session.setTotalAmount(session.getTotalAmount() + orderTotal);
        session = sessionRepository.save(session);

        return new PlaceOrderResult(order, session);
    }
}

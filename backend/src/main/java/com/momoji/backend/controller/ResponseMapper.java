package com.momoji.backend.controller;

import com.momoji.backend.model.Category;
import com.momoji.backend.model.MenuItem;
import com.momoji.backend.model.Order;
import com.momoji.backend.model.Session;
import com.momoji.backend.model.TableEntity;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class ResponseMapper {

    public Map<String, Object> toPopulatedOrder(Order order, TableEntity table) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("_id", order.getId());
        map.put("sessionId", order.getSessionId());
        if (table != null) {
            Map<String, Object> tableRef = new LinkedHashMap<>();
            tableRef.put("_id", table.getId());
            tableRef.put("tableNumber", table.getTableNumber());
            map.put("tableId", tableRef);
        } else {
            map.put("tableId", order.getTableId());
        }
        map.put("items", order.getItems());
        map.put("totalAmount", order.getTotalAmount());
        map.put("status", order.getStatus().name());
        if (order.getAcceptedAt() != null) {
            map.put("acceptedAt", order.getAcceptedAt());
        }
        if (order.getPaidAt() != null) {
            map.put("paidAt", order.getPaidAt());
        }
        map.put("createdAt", order.getCreatedAt());
        map.put("updatedAt", order.getUpdatedAt());
        return map;
    }

    public Map<String, Object> toPopulatedSession(Session session, TableEntity table) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("_id", session.getId());
        if (table != null) {
            Map<String, Object> tableRef = new LinkedHashMap<>();
            tableRef.put("_id", table.getId());
            tableRef.put("tableNumber", table.getTableNumber());
            map.put("tableId", tableRef);
        } else {
            map.put("tableId", session.getTableId());
        }
        map.put("status", session.getStatus().name());
        map.put("totalAmount", session.getTotalAmount());
        if (session.getClosedAt() != null) {
            map.put("closedAt", session.getClosedAt());
        }
        map.put("createdAt", session.getCreatedAt());
        map.put("updatedAt", session.getUpdatedAt());
        return map;
    }

    public Map<String, Object> toPopulatedMenuItem(MenuItem item, Category category) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("_id", item.getId());
        map.put("categoryId", category != null ? category : item.getCategoryId());
        map.put("name", item.getName());
        map.put("description", item.getDescription());
        map.put("price", item.getPrice());
        map.put("imageUrl", item.getImageUrl());
        map.put("rating", item.getRating());
        map.put("isAvailable", item.getIsAvailable());
        map.put("createdAt", item.getCreatedAt());
        map.put("updatedAt", item.getUpdatedAt());
        return map;
    }

    public Map<String, Object> toTableWithStatus(TableEntity table, boolean occupied) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("_id", table.getId());
        map.put("tableNumber", table.getTableNumber());
        map.put("qrToken", table.getQrToken());
        map.put("isActive", table.getIsActive());
        map.put("createdAt", table.getCreatedAt());
        map.put("updatedAt", table.getUpdatedAt());
        map.put("status", occupied ? "OCCUPIED" : "AVAILABLE");
        return map;
    }
}

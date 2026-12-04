package com.momoji.backend.config;

import com.momoji.backend.model.Admin;
import com.momoji.backend.model.Category;
import com.momoji.backend.model.Geofence;
import com.momoji.backend.model.MenuItem;
import com.momoji.backend.model.Restaurant;
import com.momoji.backend.model.TableEntity;
import com.momoji.backend.repository.AdminRepository;
import com.momoji.backend.repository.CategoryRepository;
import com.momoji.backend.repository.MenuItemRepository;
import com.momoji.backend.repository.RestaurantRepository;
import com.momoji.backend.repository.TableRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@Order(2)
public class SeedDatabase implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SeedDatabase.class);

    private final AdminRepository adminRepository;
    private final RestaurantRepository restaurantRepository;
    private final TableRepository tableRepository;
    private final CategoryRepository categoryRepository;
    private final MenuItemRepository menuItemRepository;
    private final PasswordEncoder passwordEncoder;

    public SeedDatabase(
            AdminRepository adminRepository,
            RestaurantRepository restaurantRepository,
            TableRepository tableRepository,
            CategoryRepository categoryRepository,
            MenuItemRepository menuItemRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.adminRepository = adminRepository;
        this.restaurantRepository = restaurantRepository;
        this.tableRepository = tableRepository;
        this.categoryRepository = categoryRepository;
        this.menuItemRepository = menuItemRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        seed();
    }

    public void seed() {
        try {
            // 1. Seed Admin
            if (adminRepository.count() == 0) {
                String passwordHash = passwordEncoder.encode("AdminMomoji123!");
                adminRepository.save(new Admin("Momoji Admin", "admin@momoji.com", passwordHash, "admin"));
                log.info("Seeded default admin: admin@momoji.com / AdminMomoji123!");
            }

            // 2. Seed Restaurant
            if (restaurantRepository.count() == 0) {
                Restaurant restaurant = new Restaurant();
                restaurant.setName("Momoji Restaurant");
                restaurant.setBanners(List.of(
                        "https://images.unsplash.com/photo-1552566626-52f8b828add9?auto=format&fit=crop&w=1200&q=80",
                        "https://images.unsplash.com/photo-1517248135467-4c7edcad34c4?auto=format&fit=crop&w=1200&q=80"
                ));
                restaurant.setLogoUrl("https://images.unsplash.com/photo-1555396273-367ea4eb4db5?auto=format&fit=crop&w=200&h=200&q=80");
                restaurant.setIsOpen(true);
                restaurant.setOpeningTime("00:00");
                restaurant.setClosingTime("23:59");
                restaurant.setGeofence(new Geofence(28.6139, 77.2090, 50000.0));
                restaurantRepository.save(restaurant);
                log.info("Seeded default Restaurant branding & configurations.");
            }

            // 3. Seed Tables
            if (tableRepository.count() == 0) {
                List<TableEntity> tables = List.of(
                        new TableEntity(1, "table1", true),
                        new TableEntity(2, "table2", true),
                        new TableEntity(3, "table3", true),
                        new TableEntity(4, "table4", true),
                        new TableEntity(5, "table5", true)
                );
                tableRepository.saveAll(tables);
                log.info("Seeded 5 active Tables with tokens: table1, table2, table3, table4, table5");
            }

            // 4. Seed Categories
            List<Category> seededCategories;
            if (categoryRepository.count() == 0) {
                seededCategories = categoryRepository.saveAll(List.of(
                        new Category("Dim Sums", 1),
                        new Category("Ramen", 2),
                        new Category("Sushi", 3),
                        new Category("Desserts", 4),
                        new Category("Beverages", 5)
                ));
                log.info("Seeded categories: Dim Sums, Ramen, Sushi, Desserts, Beverages");
            } else {
                seededCategories = categoryRepository.findAllByOrderByDisplayOrderAsc();
            }

            // 5. Seed Menu Items
            if (menuItemRepository.count() == 0 && !seededCategories.isEmpty()) {
                String dimSumCat = findCategoryId(seededCategories, "Dim Sums");
                String ramenCat = findCategoryId(seededCategories, "Ramen");
                String sushiCat = findCategoryId(seededCategories, "Sushi");
                String dessertCat = findCategoryId(seededCategories, "Desserts");
                String bevCat = findCategoryId(seededCategories, "Beverages");

                List<MenuItem> items = new ArrayList<>();

                if (dimSumCat != null) {
                    items.add(new MenuItem(
                            dimSumCat,
                            "Crystal Veg Dumpling",
                            "Translucent skins filled with crunchy water chestnuts and mushrooms.",
                            280.0,
                            "https://images.unsplash.com/photo-1563245372-f21724e3856d?auto=format&fit=crop&w=400&q=80",
                            4.8,
                            true
                    ));
                    items.add(new MenuItem(
                            dimSumCat,
                            "Chicken Gyoza",
                            "Pan-seared chicken dumplings served with a tangy soy dip.",
                            320.0,
                            "https://images.unsplash.com/photo-1541696432-82c6da8ce7bf?auto=format&fit=crop&w=400&q=80",
                            4.7,
                            true
                    ));
                }

                if (ramenCat != null) {
                    items.add(new MenuItem(
                            ramenCat,
                            "Spicy Miso Ramen",
                            "Rich chicken broth mixed with red miso paste, noodles, bamboo shoots, and soft boiled egg.",
                            490.0,
                            "https://images.unsplash.com/photo-1569718212165-3a8278d5f624?auto=format&fit=crop&w=400&q=80",
                            4.9,
                            true
                    ));
                    items.add(new MenuItem(
                            ramenCat,
                            "Tonkotsu Ramen",
                            "Creamy pork bone broth ramen served with pork belly chashu and nori sheets.",
                            520.0,
                            "https://images.unsplash.com/photo-1557872943-16a5ac26437e?auto=format&fit=crop&w=400&q=80",
                            4.9,
                            true
                    ));
                }

                if (sushiCat != null) {
                    items.add(new MenuItem(
                            sushiCat,
                            "Salmon Maki Roll",
                            "Fresh salmon wrapped in seasoned sushi rice and nori sheet.",
                            450.0,
                            "https://images.unsplash.com/photo-1579871494447-9811cf80d66c?auto=format&fit=crop&w=400&q=80",
                            4.6,
                            true
                    ));
                }

                if (dessertCat != null) {
                    items.add(new MenuItem(
                            dessertCat,
                            "Matcha Lava Cake",
                            "Warm matcha chocolate cake with a molten matcha chocolate center.",
                            220.0,
                            "https://images.unsplash.com/photo-1606313564200-e75d5e30476c?auto=format&fit=crop&w=400&q=80",
                            4.8,
                            true
                    ));
                }

                if (bevCat != null) {
                    items.add(new MenuItem(
                            bevCat,
                            "Boba Milk Tea",
                            "Classic black milk tea served with sweet brown sugar tapioca pearls.",
                            180.0,
                            "https://images.unsplash.com/photo-1541658016709-82535e94bc69?auto=format&fit=crop&w=400&q=80",
                            4.5,
                            true
                    ));
                }

                menuItemRepository.saveAll(items);
                log.info("Seeded menu items.");
            }
        } catch (Exception ex) {
            log.error("Seeding database failed:", ex);
        }
    }

    private String findCategoryId(List<Category> categories, String name) {
        return categories.stream()
                .filter(c -> name.equals(c.getName()))
                .map(Category::getId)
                .findFirst()
                .orElse(null);
    }
}

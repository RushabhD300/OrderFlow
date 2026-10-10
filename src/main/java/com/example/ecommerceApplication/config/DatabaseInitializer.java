package com.example.ecommerceApplication.config;


import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class DatabaseInitializer implements CommandLineRunner {
    
    @Autowired
    private com.example.ecommerceApplication.dao.UserDAO userDAO;
    
    @Override
    public void run(String... args) throws Exception {
        // Check if admin exists, if not create one
        com.example.ecommerceApplication.model.User existingAdmin = userDAO.findByUsername("admin");
        
        if (existingAdmin == null) {
            com.example.ecommerceApplication.model.User admin = new com.example.ecommerceApplication.model.User();
            admin.setUserName("admin");
            admin.setEmail("admin@example.com");
            admin.setPassword("admin123"); // In a real app, use password hashing
            admin.setRole(com.example.ecommerceApplication.model.Role.ADMIN);
            
            userDAO.save(admin);
            
            System.out.println("Admin user created successfully");
        }
    }
}

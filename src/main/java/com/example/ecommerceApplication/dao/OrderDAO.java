package com.example.ecommerceApplication.dao;

import com.example.ecommerceApplication.model.DeliveryStatus;
import com.example.ecommerceApplication.model.Order;
import com.example.ecommerceApplication.model.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Repository
public class OrderDAO {
    
    @PersistenceContext
    private EntityManager entityManager;
    
    @Transactional
    public void save(Order order) {
        if (order.getId() == null) {
            entityManager.persist(order);
        } else {
            entityManager.merge(order);
        }
    }
    
    public Order findById(Long id) {
        return entityManager.find(Order.class, id);
    }
    
    public List<Order> findByCustomer(User customer) {
        return entityManager.createQuery("SELECT o FROM Order o WHERE o.customer = :customer ORDER BY o.orderDate DESC", Order.class)
            .setParameter("customer", customer)
            .getResultList();
    }
    
    public List<Order> findAll() {
        return entityManager.createQuery("SELECT o FROM Order o ORDER BY o.orderDate DESC", Order.class)
            .getResultList();
    }
    
    // New method to support filtering orders
    public List<Order> findWithFilters(String statusStr, String customerName, String dateFromStr, String dateToStr) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Order> cq = cb.createQuery(Order.class);
        Root<Order> order = cq.from(Order.class);
        
        List<Predicate> predicates = new ArrayList<>();
        
        // Filter by status
        if (statusStr != null && !statusStr.isEmpty()) {
            try {
                DeliveryStatus status = DeliveryStatus.valueOf(statusStr);
                predicates.add(cb.equal(order.get("status"), status));
            } catch (IllegalArgumentException e) {
                // Invalid status value, ignore this filter
            }
        }
        
        // Filter by customer name
        if (customerName != null && !customerName.isEmpty()) {
            predicates.add(cb.like(cb.lower(order.get("customer").get("userName")), "%" + customerName.toLowerCase() + "%"));
        }
        
        // Filter by date range
        DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
        
        if (dateFromStr != null && !dateFromStr.isEmpty()) {
            try {
                LocalDate dateFrom = LocalDate.parse(dateFromStr, dateFormatter);
                LocalDateTime dateTimeFrom = dateFrom.atStartOfDay();
                predicates.add(cb.greaterThanOrEqualTo(order.get("orderDate"), dateTimeFrom));
            } catch (Exception e) {
                // Invalid date format, ignore this filter
            }
        }
        
        if (dateToStr != null && !dateToStr.isEmpty()) {
            try {
                LocalDate dateTo = LocalDate.parse(dateToStr, dateFormatter);
                LocalDateTime dateTimeTo = dateTo.atTime(LocalTime.MAX);
                predicates.add(cb.lessThanOrEqualTo(order.get("orderDate"), dateTimeTo));
            } catch (Exception e) {
                // Invalid date format, ignore this filter
            }
        }
        
        // Apply all predicates
        if (!predicates.isEmpty()) {
            cq.where(cb.and(predicates.toArray(new Predicate[0])));
        }
        
        // Order by date (newest first)
        cq.orderBy(cb.desc(order.get("orderDate")));
        
        return entityManager.createQuery(cq).getResultList();
    }
}
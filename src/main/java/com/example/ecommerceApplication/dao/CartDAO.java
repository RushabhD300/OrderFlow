package com.example.ecommerceApplication.dao;

import org.springframework.stereotype.Repository;

import com.example.ecommerceApplication.model.Cart;
import com.example.ecommerceApplication.model.User;

import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

@Repository
public class CartDAO {
	@PersistenceContext
    private EntityManager entityManager;
    
    public Cart findByCustomer(User customer) {
        try {
            return entityManager.createQuery("SELECT c FROM Cart c WHERE c.customer = :customer", Cart.class)
                .setParameter("customer", customer)
                .getSingleResult();
        } catch (NoResultException e) {
            return null;
        }
    }
    
    @Transactional
    public void save(Cart cart) {
        if (cart.getId() == null) {
            entityManager.persist(cart);
        } else {
            entityManager.merge(cart);
        }
    }
    
    public Cart findById(Long id) {
        return entityManager.find(Cart.class, id);
    }
    
    @Transactional
    public void delete(Long id) {
        Cart cart = findById(id);
        if (cart != null) {
            entityManager.remove(cart);
        }
    }
}

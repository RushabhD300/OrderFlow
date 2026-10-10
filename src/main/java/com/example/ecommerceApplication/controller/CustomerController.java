package com.example.ecommerceApplication.controller;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.ecommerceApplication.dao.CartDAO;
import com.example.ecommerceApplication.dao.OrderDAO;
import com.example.ecommerceApplication.dao.ProductDAO;
import com.example.ecommerceApplication.dao.UserDAO;
import com.example.ecommerceApplication.model.Cart;
import com.example.ecommerceApplication.model.CartItems;
import com.example.ecommerceApplication.model.DeliveryStatus;
import com.example.ecommerceApplication.model.Order;
import com.example.ecommerceApplication.model.OrderItem;
import com.example.ecommerceApplication.model.Product;
import com.example.ecommerceApplication.model.Role;
import com.example.ecommerceApplication.model.User;

import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/customer")
public class CustomerController {
	@Autowired
    private ProductDAO productDAO;
    
    @Autowired
    private UserDAO userDAO;
    
    @Autowired
    private CartDAO cartDAO;
    
    @Autowired
    private OrderDAO orderDAO;
    
    @GetMapping("/dashboard")
    public String dashboard(HttpSession session, Model model) {
        // Check if user is logged in and is a customer
        Long userId = (Long) session.getAttribute("userId");
        Role role = (Role) session.getAttribute("role");
        
        if (userId == null || role != Role.CUSTOMER) {
            return "redirect:/users/login";
        }
        
        List<Product> products = productDAO.findAll();
        model.addAttribute("products", products);
        
        return "customer/dashboard";
    }
    
    @GetMapping("/cart")
    public String viewCart(HttpSession session, Model model) {
        // Check if user is logged in and is a customer
        Long userId = (Long) session.getAttribute("userId");
        Role role = (Role) session.getAttribute("role");
        
        if (userId == null || role != Role.CUSTOMER) {
            return "redirect:/users/login";
        }
        
        User customer = userDAO.findById(userId);
        Cart cart = cartDAO.findByCustomer(customer);
        
        model.addAttribute("cart", cart);
        
        // Calculate total
        BigDecimal total = BigDecimal.ZERO;
        for (CartItems item : cart.getItems()) {
            total = total.add(item.getProduct().getPrice().multiply(new BigDecimal(item.getQuantity())));
        }
        model.addAttribute("total", total);
        
        return "customer/cart";
    }
    
 // Add to cart
    @PostMapping("/cart/add")
    public String addToCart(
            @RequestParam Long productId,
            @RequestParam Integer quantity,
            HttpSession session,
            RedirectAttributes redirectAttributes) {
        
        // Check if user is logged in and is a customer
        Long userId = (Long) session.getAttribute("userId");
        Role role = (Role) session.getAttribute("role");
        
        if (userId == null || role != Role.CUSTOMER) {
            return "redirect:/users/login";
        }
        
        User customer = userDAO.findById(userId);
        Cart cart = cartDAO.findByCustomer(customer);
        Product product = productDAO.findById(productId);
        
        // Check if product exists
        if (product == null) {
            redirectAttributes.addFlashAttribute("error", "Product not found!");
            return "redirect:/customer/dashboard";
        }
        
        // Check if requested quantity is valid
        if (quantity <= 0) {
            redirectAttributes.addFlashAttribute("error", "Quantity must be greater than zero!");
            return "redirect:/customer/dashboard";
        }
        
        // Check if product has enough stock
        if (product.getQuantity() < quantity) {
            redirectAttributes.addFlashAttribute("error", 
                "Sorry! The maximum available quantity for " + product.getName() + " is " + product.getQuantity());
            return "redirect:/customer/dashboard";
        }
        
        // Check if product already in cart
        boolean productFound = false;
        for (CartItems item : cart.getItems()) {
            if (item.getProduct().getId().equals(productId)) {
                int newQuantity = item.getQuantity() + quantity;
                
                // Check if new quantity exceeds stock
                if (newQuantity > product.getQuantity()) {
                    redirectAttributes.addFlashAttribute("error", 
                        "Sorry! You can't add more. The maximum available quantity for " + 
                        product.getName() + " is " + product.getQuantity());
                    return "redirect:/customer/dashboard";
                }
                
                item.setQuantity(newQuantity);
                productFound = true;
                break;
            }
        }
        
        // If product not in cart yet, add new cart item
        if (!productFound) {
            CartItems cartItem = new CartItems();
            cartItem.setProduct(product);
            cartItem.setQuantity(quantity);
            cartItem.setCart(cart);
            cart.getItems().add(cartItem);
        }
        
        cartDAO.save(cart);
        
        redirectAttributes.addFlashAttribute("success", 
            product.getName() + " has been added to your cart.");
        return "redirect:/customer/cart";
    }
    
 // Update cart item quantity
    @PostMapping("/cart/update")
    public String updateCartItem(
            @RequestParam Long itemId,
            @RequestParam Integer quantity,
            HttpSession session) {
        
        // Check if user is logged in and is a customer
        Long userId = (Long) session.getAttribute("userId");
        Role role = (Role) session.getAttribute("role");
        
        if (userId == null || role != Role.CUSTOMER) {
            return "redirect:/users/login";
        }
        
        User customer = userDAO.findById(userId);
        Cart cart = cartDAO.findByCustomer(customer);
        
        // Find the cart item and update quantity
        for (CartItems item : cart.getItems()) {
            if (item.getId().equals(itemId)) {
                // Check if new quantity exceeds stock
                if (quantity > item.getProduct().getQuantity()) {
                    return "redirect:/customer/cart?error=notEnoughStock";
                }
                
                if (quantity <= 0) {
                    cart.removeItem(item);
                } else {
                    item.setQuantity(quantity);
                }
                
                cartDAO.save(cart);
                break;
            }
        }
        
        return "redirect:/customer/cart";
    }
    
    @GetMapping("/cart/remove/{itemId}")
    public String removeCartItem(@PathVariable Long itemId, HttpSession session) {
        // Check if user is logged in and is a customer
        Long userId = (Long) session.getAttribute("userId");
        Role role = (Role) session.getAttribute("role");
        
        if (userId == null || role != Role.CUSTOMER) {
            return "redirect:/users/login";
        }
        
        User customer = userDAO.findById(userId);
        Cart cart = cartDAO.findByCustomer(customer);
        
        // Find the cart item and remove it
        CartItems itemToRemove = null;
        for (CartItems item : cart.getItems()) {
            if (item.getId().equals(itemId)) {
                itemToRemove = item;
                break;
            }
        }
        
        if (itemToRemove != null) {
            cart.removeItem(itemToRemove);
            cartDAO.save(cart);
        }
        
        return "redirect:/customer/cart";
    }
    
    @PostMapping("/checkout")
    public String checkout(HttpSession session, Model model) {
        // Check if user is logged in and is a customer
        Long userId = (Long) session.getAttribute("userId");
        Role role = (Role) session.getAttribute("role");
        
        if (userId == null || role != Role.CUSTOMER) {
            return "redirect:/users/login";
        }
        
        User customer = userDAO.findById(userId);
        Cart cart = cartDAO.findByCustomer(customer);
        
        // Check if cart is empty
        if (cart.getItems().isEmpty()) {
            return "redirect:/customer/cart?error=emptyCart";
        }
        
        // Check stock availability and calculate total
        BigDecimal total = BigDecimal.ZERO;
        for (CartItems item : cart.getItems()) {
            Product product = item.getProduct();
            
            if (product.getQuantity() < item.getQuantity()) {
                return "redirect:/customer/cart?error=notEnoughStock";
            }
            
            total = total.add(product.getPrice().multiply(new BigDecimal(item.getQuantity())));
        }
        
        // Create order
        Order order = new Order();
        order.setCustomer(customer);
        order.setOrderDate(LocalDateTime.now());
        order.setStatus(DeliveryStatus.PENDING);
        order.setTotalAmount(total);
        
        // Create and save order first to get its ID
        orderDAO.save(order);
        
        // Add order items and update product stock
        for (CartItems cartItem : cart.getItems()) {
            Product product = cartItem.getProduct();
            
            // Create order item
            OrderItem orderItem = new OrderItem();
            orderItem.setProduct(product);
            orderItem.setQuantity(cartItem.getQuantity());
            orderItem.setPriceAtOrder(product.getPrice());
            orderItem.setOrder(order);  // Set the order reference
            
            // Add to order's collection 
            order.getItems().add(orderItem);
            
            // Update product stock
            product.setQuantity(product.getQuantity() - cartItem.getQuantity());
            productDAO.save(product);
        }
        
        // Update the order with its items
        orderDAO.save(order);
        
        // Clear cart
        cart.getItems().clear();
        cartDAO.save(cart);
        
        return "redirect:/customer/orders?success=orderPlaced";
    }
    
    @GetMapping("/orders")
    public String viewOrders(HttpSession session, Model model) {
        // Check if user is logged in and is a customer
        Long userId = (Long) session.getAttribute("userId");
        Role role = (Role) session.getAttribute("role");
        
        if (userId == null || role != Role.CUSTOMER) {
            return "redirect:/users/login";
        }
        
        User customer = userDAO.findById(userId);
        List<Order> orders = orderDAO.findByCustomer(customer);
        
        model.addAttribute("orders", orders);
        
        return "customer/orders";
    }
}

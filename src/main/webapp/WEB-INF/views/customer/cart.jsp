<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8"%>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!DOCTYPE html>
<html>
<head>
    <meta charset="UTF-8">
    <title>Shopping Cart - Ecommerce Application</title>
    <style>
        body {
            font-family: Arial, sans-serif;
            margin: 0;
            padding: 20px;
            background-color: #f4f4f4;
        }
        .container {
            max-width: 1000px;
            margin: 20px auto;
            padding: 20px;
            background-color: #fff;
            border-radius: 5px;
            box-shadow: 0 0 10px rgba(0, 0, 0, 0.1);
        }
        h1, h2 {
            color: #333;
        }
        .header {
            display: flex;
            justify-content: space-between;
            align-items: center;
            margin-bottom: 20px;
        }
        .nav {
            display: flex;
            gap: 15px;
        }
        .nav a {
            text-decoration: none;
            color: #333;
        }
        table {
            width: 100%;
            border-collapse: collapse;
            margin-top: 20px;
        }
        th, td {
            padding: 10px;
            text-align: left;
            border-bottom: 1px solid #ddd;
        }
        th {
            background-color: #f2f2f2;
        }
        .quantity-form {
            display: flex;
            align-items: center;
        }
        input[type="number"] {
            width: 60px;
            padding: 5px;
            margin-right: 10px;
        }
        button {
            padding: 8px 12px;
            background-color: #4CAF50;
            color: white;
            border: none;
            border-radius: 3px;
            cursor: pointer;
        }
        button:hover {
            background-color: #45a049;
        }
        .remove-button {
            color: #f44336;
            text-decoration: none;
        }
        .error {
            color: red;
            margin-bottom: 15px;
        }
        .total {
            font-size: 18px;
            font-weight: bold;
            margin-top: 20px;
            text-align: right;
        }
        .checkout-button {
            display: block;
            width: 200px;
            padding: 10px;
            background-color: #4CAF50;
            color: white;
            text-align: center;
            text-decoration: none;
            border-radius: 3px;
            margin: 20px 0 0 auto;
        }
        .checkout-button:hover {
            background-color: #45a049;
        }
        .empty-cart {
            text-align: center;
            margin: 50px 0;
            color: #666;
        }
    </style>
</head>
<body>
    <div class="container">
        <div class="header">
            <h1>Shopping Cart</h1>
            <div class="nav">
                <a href="/customer/dashboard">Continue Shopping</a>
                <a href="/customer/orders">My Orders</a>
                <a href="/users/logout">Logout</a>
            </div>
        </div>
        
        <% if (request.getParameter("error") != null) { %>
            <div class="error">
                <% if (request.getParameter("error").equals("notEnoughStock")) { %>
                    Not enough stock available for the selected product.
                <% } else if (request.getParameter("error").equals("emptyCart")) { %>
                    Your cart is empty. Please add products before checkout.
                <% } %>
            </div>
        <% } %>
        
        <c:if test="${empty cart.items}">
            <div class="empty-cart">
                <h2>Your cart is empty</h2>
                <p>Browse products and add items to your cart.</p>
                <a href="/customer/dashboard">Continue Shopping</a>
            </div>
        </c:if>
        
        <c:if test="${not empty cart.items}">
            <table>
                <thead>
                    <tr>
                        <th>Product</th>
                        <th>Price</th>
                        <th>Quantity</th>
                        <th>Subtotal</th>
                        <th>Actions</th>
                    </tr>
                </thead>
                <tbody>
                    <c:forEach items="${cart.items}" var="item">
                        <tr>
                            <td>${item.product.name}</td>
                            <td>${item.product.price}</td>
                            <td>
                                <form action="/customer/cart/update" method="post" class="quantity-form">
                                    <input type="hidden" name="itemId" value="${item.id}">
                                    <input type="number" name="quantity" value="${item.quantity}" min="1" max="${item.product.quantity}">
                                    <button type="submit">Update</button>
                                </form>
                            </td>
                            <td>${item.product.price * item.quantity}</td>
                            <td>
                                <a href="/customer/cart/remove/${item.id}" class="remove-button">Remove</a>
                            </td>
                        </tr>
                    </c:forEach>
                </tbody>
            </table>
            
            <div class="total">Total: ${total}</div>
            
            <form action="/customer/checkout" method="post">
                <button type="submit" class="checkout-button">Checkout</button>
            </form>
        </c:if>
    </div>
</body>
</html>
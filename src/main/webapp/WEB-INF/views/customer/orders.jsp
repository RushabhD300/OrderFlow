<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8"%>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="fmt" uri="http://java.sun.com/jsp/jstl/fmt" %>
<!DOCTYPE html>
<html>
<head>
    <meta charset="UTF-8">
    <title>My Orders - Ecommerce Application</title>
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
        .order {
            margin-bottom: 30px;
            border: 1px solid #ddd;
            border-radius: 5px;
            overflow: hidden;
        }
        .order-header {
            background-color: #f2f2f2;
            padding: 10px 15px;
            display: flex;
            justify-content: space-between;
            align-items: center;
        }
        .order-id {
            font-weight: bold;
        }
        .order-date {
            color: #666;
        }
        .order-status {
            padding: 3px 8px;
            border-radius: 3px;
            font-size: 14px;
        }
        .status-pending {
            background-color: #FFC107;
            color: #856404;
        }
        .status-processing {
            background-color: #17A2B8;
            color: white;
        }
        .status-shipped {
            background-color: #007BFF;
            color: white;
        }
        .status-delivered {
            background-color: #28A745;
            color: white;
        }
        .status-cancelled {
            background-color: #DC3545;
            color: white;
        }
        .order-items {
            padding: 15px;
        }
        table {
            width: 100%;
            border-collapse: collapse;
        }
        th, td {
            padding: 10px;
            text-align: left;
            border-bottom: 1px solid #ddd;
        }
        .order-total {
            text-align: right;
            padding: 10px 15px;
            font-weight: bold;
            border-top: 1px solid #ddd;
        }
        .success-message {
            background-color: #d4edda;
            color: #155724;
            padding: 10px 15px;
            border-radius: 5px;
            margin-bottom: 20px;
        }
        .empty-orders {
            text-align: center;
            margin: 50px 0;
            color: #666;
        }
        .payment-badge {
            padding: 3px 8px;
            border-radius: 3px;
            font-size: 12px;
            font-weight: bold;
            margin-left: 8px;
        }
        .payment-paid { background-color: #d4edda; color: #155724; }
        .payment-pending { background-color: #fff3cd; color: #856404; }
        .payment-failed { background-color: #f8d7da; color: #721c24; }
        .payment-refunded { background-color: #e2e3e5; color: #383d41; }
        .inline-form {
            display: inline;
            margin: 0;
        }
        .link-button, .link-button:hover {
            background: none;
            border: none;
            padding: 0;
            width: auto;
            color: inherit;
            font: inherit;
            cursor: pointer;
        }
        .flash-error {
            color: #721c24;
            background-color: #f8d7da;
            padding: 10px;
            border-radius: 3px;
            margin-bottom: 15px;
        }
        .flash-success {
            color: #155724;
            background-color: #d4edda;
            padding: 10px;
            border-radius: 3px;
            margin-bottom: 15px;
        }
    </style>
</head>
<body>
    <div class="container">
        <div class="header">
            <h1>My Orders</h1>
            <div class="nav">
                <a href="/customer/dashboard">Continue Shopping</a>
                <a href="/customer/cart">View Cart</a>
                <form action="/users/logout" method="post" class="inline-form"><input type="hidden" name="${_csrf.parameterName}" value="${_csrf.token}"><button type="submit" class="link-button">Logout</button></form>
            </div>
        </div>
        
        <c:if test="${not empty success}">
            <div class="flash-success"><c:out value="${success}"/></div>
        </c:if>
        
        <c:if test="${empty orders}">
            <div class="empty-orders">
                <h2>You have no orders yet</h2>
                <p>Start shopping and place your first order.</p>
                <a href="/customer/dashboard">Continue Shopping</a>
            </div>
        </c:if>
        
        <c:if test="${not empty orders}">
            <c:forEach items="${orders}" var="order">
                <div class="order">
                    <div class="order-header">
                        <div class="order-id">Order #${order.id}</div>
                        <div class="order-date">
                            <fmt:parseDate value="${order.orderDate}" pattern="yyyy-MM-dd'T'HH:mm" var="parsedDate" type="both" />
                            <fmt:formatDate value="${parsedDate}" pattern="MMM dd, yyyy HH:mm" />
                        </div>
                        <div>
                            <span class="order-status status-${order.deliveryStatus.toString().toLowerCase()}">${order.deliveryStatus}</span>
                            <span class="payment-badge payment-${order.paymentStatus.toString().toLowerCase()}">${order.paymentStatus}</span>
                        </div>
                    </div>
                    
                    <div class="order-items">
                        <table>
                            <thead>
                                <tr>
                                    <th>Product</th>
                                    <th>Price</th>
                                    <th>Quantity</th>
                                    <th>Subtotal</th>
                                </tr>
                            </thead>
                            <tbody>
                                <c:forEach items="${order.items}" var="item">
                                    <tr>
                                        <td><c:out value="${item.product.name}"/></td>
                                        <td>${item.priceAtOrder}</td>
                                        <td>${item.quantity}</td>
                                        <td>${item.priceAtOrder * item.quantity}</td>
                                    </tr>
                                </c:forEach>
                            </tbody>
                        </table>
                    </div>
                    
                    <div class="order-total">Total: ${order.totalAmount}</div>
                </div>
            </c:forEach>
        </c:if>
    </div>
</body>
</html>
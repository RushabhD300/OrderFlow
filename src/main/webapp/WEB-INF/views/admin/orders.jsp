<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8"%>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="fmt" uri="http://java.sun.com/jsp/jstl/fmt" %>
<!DOCTYPE html>
<html>
<head>
    <meta charset="UTF-8">
    <title>Order Management - Ecommerce Application</title>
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
            flex-wrap: wrap;
        }
        .order-id {
            font-weight: bold;
            min-width: 100px;
        }
        .customer-info {
            display: flex;
            flex-direction: column;
            min-width: 200px;
        }
        .order-date {
            color: #666;
            min-width: 180px;
        }
        .order-status {
            padding: 3px 8px;
            border-radius: 3px;
            font-size: 14px;
            min-width: 100px;
            text-align: center;
        }
        .status-pending {
            background-color: #FFC107;
            color: #856404;
        }
        .status-shipped {
            background-color: #007BFF;
            color: white;
        }
        .status-cancelled {
            background-color: #DC3545;
            color: white;
        }
        .status-delivered {
            background-color: #28A745;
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
        .order-actions {
            padding: 15px;
            border-top: 1px solid #ddd;
            display: flex;
            justify-content: flex-end;
            gap: 10px;
        }
        .update-btn {
            padding: 8px 15px;
            background-color: #4CAF50;
            color: white;
            border: none;
            border-radius: 3px;
            cursor: pointer;
        }
        .cancel-btn {
            background-color: #DC3545;
        }
        .update-btn:hover {
            background-color: #45a049;
        }
        .filter-container {
            margin-bottom: 20px;
            padding: 15px;
            background-color: #f9f9f9;
            border-radius: 5px;
            border: 1px solid #ddd;
        }
        .filter-form {
            display: flex;
            gap: 15px;
            align-items: center;
            flex-wrap: wrap;
        }
        .filter-group {
            display: flex;
            flex-direction: column;
            gap: 5px;
            min-width: 150px;
        }
        .filter-btn {
            padding: 8px 15px;
            background-color: #007BFF;
            color: white;
            border: none;
            border-radius: 3px;
            cursor: pointer;
            margin-top: auto;
        }
        .filter-btn:hover {
            background-color: #0069d9;
        }
        .reset-btn {
            padding: 8px 15px;
            background-color: #6c757d;
            color: white;
            border: none;
            border-radius: 3px;
            cursor: pointer;
            margin-top: auto;
        }
        .reset-btn:hover {
            background-color: #5a6268;
        }
        .success-message {
            background-color: #d4edda;
            color: #155724;
            padding: 12px 15px;
            margin: 15px 0;
            border: 1px solid #c3e6cb;
            border-radius: 4px;
            font-weight: 500;
        }
        .date-error {
            color: #dc3545;
            font-size: 14px;
            margin-top: 5px;
            display: none;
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
    <script>
        // Date validation for filters
        function validateDates() {
            const fromDate = document.getElementById('dateFrom').value;
            const toDate = document.getElementById('dateTo').value;
            const dateError = document.getElementById('dateError');
            
            if (fromDate && toDate && fromDate > toDate) {
                dateError.style.display = 'block';
                return false;
            }
            
            dateError.style.display = 'none';
            return true;
        }
    </script>
</head>
<body>
    <div class="container">
        <div class="header">
            <h1>Order Management</h1>
            <div class="nav">
                <a href="/admin/dashboard">Dashboard</a>
                <form action="/users/logout" method="post" class="inline-form"><input type="hidden" name="${_csrf.parameterName}" value="${_csrf.token}"><button type="submit" class="link-button">Logout</button></form>
            </div>
        </div>
        
        <c:if test="${not empty error}">
            <div class="flash-error"><c:out value="${error}"/></div>
        </c:if>
        <c:if test="${not empty success}">
            <div class="success-message">
                <c:out value="${success}"/>
            </div>
        </c:if>
        
        <div class="filter-container">
            <form action="/admin/orders" method="get" class="filter-form" onsubmit="return validateDates()">
                <div class="filter-group">
                    <label for="status">Status:</label>
                    <select id="status" name="status" class="status-select">
                        <option value="">All Statuses</option>
                        <c:forEach items="${deliveryStatuses}" var="s">
                            <option value="${s}" ${param.status == s ? 'selected' : ''}>${s}</option>
                        </c:forEach>
                    </select>
                </div>
                <div class="filter-group">
                    <label for="paymentStatus">Payment:</label>
                    <select id="paymentStatus" name="paymentStatus" class="status-select">
                        <option value="">All Payments</option>
                        <c:forEach items="${paymentStatuses}" var="s">
                            <option value="${s}" ${param.paymentStatus == s ? 'selected' : ''}>${s}</option>
                        </c:forEach>
                    </select>
                </div>
                <div class="filter-group">
                    <label for="customer">Customer:</label>
                    <input type="text" id="customer" name="customer" value="<c:out value="${param.customer}"/>" placeholder="Customer name" />
                </div>
                <div class="filter-group">
                    <label for="dateFrom">Date From:</label>
                    <input type="date" id="dateFrom" name="dateFrom" value="<c:out value="${param.dateFrom}"/>" />
                </div>
                <div class="filter-group">
                    <label for="dateTo">Date To:</label>
                    <input type="date" id="dateTo" name="dateTo" value="<c:out value="${param.dateTo}"/>" />
                    <div id="dateError" class="date-error">To date cannot be earlier than From date</div>
                </div>
                <button type="submit" class="filter-btn">Filter</button>
                <a href="/admin/orders" class="reset-btn">Reset</a>
            </form>
        </div>
        
        <h2>All Orders</h2>
        
        <c:if test="${empty orders}">
            <p>No orders found.</p>
        </c:if>
        
        <c:if test="${not empty orders}">
            <c:forEach items="${orders}" var="order">
                <div class="order">
                    <div class="order-header">
                        <div class="order-id">Order #${order.id}</div>
                        <div class="customer-info">
                            <div>Customer: <c:out value="${order.customer.userName}"/></div>
                            <div>Email: <c:out value="${order.customer.email}"/></div>
                        </div>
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
                                        <td>$${item.priceAtOrder}</td>
                                        <td>${item.quantity}</td>
                                        <td>$${item.priceAtOrder * item.quantity}</td>
                                    </tr>
                                </c:forEach>
                            </tbody>
                        </table>
                    </div>
                    
                    <div class="order-total">Total: $${order.totalAmount}</div>
                    
                    <%-- Only moves allowed by DeliveryStatus.canTransitionTo; shipping requires a paid order --%>
                    <c:if test="${order.deliveryStatus == 'PENDING' or order.deliveryStatus == 'SHIPPED'}">
                        <div class="order-actions">
                            <c:if test="${order.deliveryStatus == 'PENDING' and order.paymentStatus == 'PAID'}">
                            <form action="/admin/orders/update-status" method="post">
                                <input type="hidden" name="${_csrf.parameterName}" value="${_csrf.token}">
                                <input type="hidden" name="orderId" value="${order.id}">
                                <input type="hidden" name="status" value="SHIPPED">
                                <button type="submit" class="update-btn">Mark as Shipped</button>
                            </form>
                            </c:if>
                            <c:if test="${order.paymentStatus == 'PAID'}">
                            <form action="/admin/orders/update-status" method="post">
                                <input type="hidden" name="${_csrf.parameterName}" value="${_csrf.token}">
                                <input type="hidden" name="orderId" value="${order.id}">
                                <input type="hidden" name="status" value="DELIVERED">
                                <button type="submit" class="update-btn">Mark as Delivered</button>
                            </form>
                            </c:if>
                            <c:if test="${order.deliveryStatus == 'PENDING'}">
                            <form action="/admin/orders/update-status" method="post">
                                <input type="hidden" name="${_csrf.parameterName}" value="${_csrf.token}">
                                <input type="hidden" name="orderId" value="${order.id}">
                                <input type="hidden" name="status" value="CANCELLED">
                                <button type="submit" class="update-btn cancel-btn" onclick="return confirm('Cancel this order? Stock is restocked and a paid order is refunded.')">Cancel Order</button>
                            </form>
                            </c:if>
                        </div>
                    </c:if>
                </div>
            </c:forEach>
        </c:if>
    </div>
</body>
</html>
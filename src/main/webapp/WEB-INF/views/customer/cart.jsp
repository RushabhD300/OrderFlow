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
            width: 100%;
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
        .payment-form {
            margin-top: 30px;
            padding: 15px;
            border: 1px solid #ddd;
            border-radius: 5px;
            max-width: 420px;
            margin-left: auto;
        }
        .payment-form label {
            display: block;
            font-weight: bold;
            margin: 8px 0 4px;
        }
        .payment-form input[type="text"], .payment-form input[type="number"] {
            width: 100%;
            padding: 8px;
            box-sizing: border-box;
        }
        .payment-row {
            display: flex;
            gap: 10px;
        }
        .test-cards {
            color: #666;
            font-size: 13px;
        }
        .empty-cart {
            text-align: center;
            margin: 50px 0;
            color: #666;
        }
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
            <h1>Shopping Cart</h1>
            <div class="nav">
                <a href="/customer/dashboard">Continue Shopping</a>
                <a href="/customer/orders">My Orders</a>
                <form action="/users/logout" method="post" class="inline-form"><input type="hidden" name="${_csrf.parameterName}" value="${_csrf.token}"><button type="submit" class="link-button">Logout</button></form>
            </div>
        </div>
        
        <c:if test="${not empty error}">
            <div class="flash-error"><c:out value="${error}"/></div>
        </c:if>
        <c:if test="${not empty success}">
            <div class="flash-success"><c:out value="${success}"/></div>
        </c:if>
        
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
                            <td><c:out value="${item.product.name}"/></td>
                            <td>${item.product.price}</td>
                            <td>
                                <form action="/customer/cart/update" method="post" class="quantity-form">
                                    <input type="hidden" name="${_csrf.parameterName}" value="${_csrf.token}">
                                    <input type="hidden" name="itemId" value="${item.id}">
                                    <input type="number" name="quantity" value="${item.quantity}" min="1" max="${item.product.quantity}">
                                    <button type="submit">Update</button>
                                </form>
                            </td>
                            <td>${item.product.price * item.quantity}</td>
                            <td>
                                <form action="/customer/cart/remove/${item.id}" method="post" class="inline-form">
                                    <input type="hidden" name="${_csrf.parameterName}" value="${_csrf.token}">
                                    <button type="submit" class="link-button remove-button">Remove</button>
                                </form>
                            </td>
                        </tr>
                    </c:forEach>
                </tbody>
            </table>
            
            <div class="total">Total: ${total}</div>
            
            <form action="/customer/checkout" method="post" class="payment-form" onsubmit="return lockCheckout(this)">
                <input type="hidden" name="${_csrf.parameterName}" value="${_csrf.token}">
                <%-- Same key on every resubmit of this page, so a double-click or retry cannot create a second order --%>
                <input type="hidden" name="idempotencyKey" value="${idempotencyKey}">
                <h3>Payment</h3>
                <p class="test-cards">Test mode: 4242 4242 4242 4242 succeeds, 4000 0000 0000 0002 is declined.</p>
                <label for="cardNumber">Card number</label>
                <input type="text" id="cardNumber" name="cardNumber" inputmode="numeric" autocomplete="cc-number"
                       pattern="[0-9 \-]{12,23}" placeholder="4242 4242 4242 4242" required>
                <div class="payment-row">
                    <div>
                        <label for="expMonth">Exp. month</label>
                        <input type="number" id="expMonth" name="expMonth" min="1" max="12" placeholder="MM" required>
                    </div>
                    <div>
                        <label for="expYear">Exp. year</label>
                        <input type="number" id="expYear" name="expYear" min="2000" max="2100" placeholder="YYYY" required>
                    </div>
                    <div>
                        <label for="cvc">CVC</label>
                        <input type="text" id="cvc" name="cvc" inputmode="numeric" autocomplete="cc-csc"
                               pattern="[0-9]{3,4}" placeholder="123" required>
                    </div>
                </div>
                <button type="submit" class="checkout-button">Pay ${total} and place order</button>
            </form>
            <script>
                function lockCheckout(form) {
                    form.querySelector('button[type="submit"]').disabled = true;
                    return true;
                }
            </script>
        </c:if>
    </div>
</body>
</html>
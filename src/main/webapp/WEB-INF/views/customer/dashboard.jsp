<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8"%>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!DOCTYPE html>
<html>
<head>
    <meta charset="UTF-8">
    <title>Customer Dashboard - Ecommerce Application</title>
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
        .product-grid {
            display: grid;
            grid-template-columns: repeat(auto-fill, minmax(250px, 1fr));
            gap: 20px;
            margin-top: 20px;
        }
        .product-card {
            border: 1px solid #ddd;
            border-radius: 5px;
            padding: 15px;
            transition: transform 0.3s ease;
        }
        .product-card:hover {
            transform: translateY(-5px);
            box-shadow: 0 5px 15px rgba(0, 0, 0, 0.1);
        }
        .product-name {
            font-weight: bold;
            font-size: 18px;
            margin-bottom: 5px;
        }
        .product-brand {
            color: #666;
            margin-bottom: 10px;
        }
        .product-price {
            font-weight: bold;
            color: #4CAF50;
            margin-bottom: 10px;
        }
        .product-stock {
            margin-bottom: 15px;
            font-size: 14px;
        }
        form {
            margin-top: 10px;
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
        .error {
            color: red;
            margin-bottom: 15px;
        }
		
		.error-message {
		    background-color: #f8d7da;
		    color: #721c24;
		    padding: 12px 15px;
		    margin: 15px 0;
		    border: 1px solid #f5c6cb;
		    border-radius: 4px;
		    font-weight: 500;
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
		
    </style>
</head>
<body>
    <div class="container">
		<div class="header">
		    <h1>Welcome, ${username}!</h1>
		    <div class="nav">
		        <a href="/customer/cart">View Cart</a>
		        <a href="/customer/orders">My Orders</a>
		        <a href="/users/logout">Logout</a>
		    </div>
		</div>

		<%-- Flash messages --%>
		<c:if test="${not empty error}">
		    <div class="error-message">
		        ${error}
		    </div>
		</c:if>

		<c:if test="${not empty success}">
		    <div class="success-message">
		        ${success}
		    </div>
		</c:if>

		<%-- URL parameter messages --%>
		<c:if test="${param.error != null}">
		    <div class="error-message">
		        <c:choose>
		            <c:when test="${param.error eq 'notEnoughStock'}">
		                Sorry! The requested quantity exceeds available stock.
		            </c:when>
		            <c:otherwise>
		                An error occurred. Please try again.
		            </c:otherwise>
		        </c:choose>
		    </div>
		</c:if>

        
        <h2>Available Products</h2>
        
        <div class="product-grid">
            <c:forEach items="${products}" var="product">
                <div class="product-card">
                    <div class="product-name">${product.name}</div>
                    <div class="product-brand">${product.brandName}</div>
                    <div class="product-price">${product.price}</div>
                    <div class="product-stock">In Stock: ${product.quantity}</div>
                    <p>${product.description}</p>
                    
                    <c:if test="${product.quantity > 0}">
                        <form action="/customer/cart/add" method="post">
                            <input type="hidden" name="productId" value="${product.id}">
                            <input type="number" name="quantity" value="1" min="1" max="${product.quantity}">
                            <button type="submit">Add to Cart</button>
                        </form>
                    </c:if>
                    <c:if test="${product.quantity <= 0}">
                        <div class="out-of-stock">Out of Stock</div>
                    </c:if>
                </div>
            </c:forEach>
        </div>
    </div>
</body>
</html>

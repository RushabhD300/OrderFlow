<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8"%>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!DOCTYPE html>
<html>
<head>
    <meta charset="UTF-8">
    <title>${empty product ? "Add" : "Edit"} Product - Ecommerce Application</title>
    <style>
        body {
            font-family: Arial, sans-serif;
            margin: 0;
            padding: 20px;
            background-color: #f4f4f4;
        }
        .container {
            max-width: 600px;
            margin: 20px auto;
            padding: 20px;
            background-color: #fff;
            border-radius: 5px;
            box-shadow: 0 0 10px rgba(0, 0, 0, 0.1);
        }
        h1 {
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
        form {
            margin-top: 20px;
        }
        label {
            display: block;
            margin-bottom: 5px;
            font-weight: bold;
        }
        input[type="text"], input[type="number"], textarea, select {
            width: 100%;
            padding: 10px;
            margin-bottom: 15px;
            border: 1px solid #ddd;
            border-radius: 3px;
        }
        button {
            padding: 10px 15px;
            background-color: #4CAF50;
            color: white;
            border: none;
            border-radius: 3px;
            cursor: pointer;
        }
        button:hover {
            background-color: #45a049;
        }
        .back-link {
            margin-top: 15px;
            display: inline-block;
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
            <h1>${empty product ? "Add New Product" : "Edit Product"}</h1>
            <div class="nav">
                <a href="/admin/dashboard">Dashboard</a>
                <form action="/users/logout" method="post" class="inline-form"><input type="hidden" name="${_csrf.parameterName}" value="${_csrf.token}"><button type="submit" class="link-button">Logout</button></form>
            </div>
        </div>
        
        <c:if test="${not empty error}">
            <div class="flash-error"><c:out value="${error}"/></div>
        </c:if>

        <form action="${empty product ? '/admin/products/add' : '/admin/products/' += product.id += '/edit'}" method="post">
            <input type="hidden" name="${_csrf.parameterName}" value="${_csrf.token}">
            <c:if test="${not empty product}">
                <%-- Lets the server reject the save if someone else edited the product meanwhile --%>
                <input type="hidden" name="version" value="${product.version}">
            </c:if>
            <div>
                <label for="name">Product Name:</label>
                <input type="text" id="name" name="name" value="<c:out value="${product.name}"/>" maxlength="255" required>
            </div>
            
            <div>
                <label for="description">Description:</label>
                <textarea id="description" name="description" rows="4" maxlength="255" required><c:out value="${product.description}"/></textarea>
            </div>
            
            <div>
                <label for="type">Product Type:</label>
                <select id="type" name="type" required>
                    <c:forEach items="${productTypes}" var="productType">
                        <option value="${productType}" ${product.type == productType ? 'selected' : ''}>${productType}</option>
                    </c:forEach>
                </select>
            </div>
            
            <div>
                <label for="quantity">Quantity:</label>
                <input type="number" id="quantity" name="quantity" value="${product.quantity}" min="0" required>
            </div>
            
            <div>
                <label for="price">Price:</label>
                <input type="number" id="price" name="price" value="${product.price}" min="0.01" step="0.01" required>
            </div>
            
            <div>
                <label for="brandName">Brand Name:</label>
                <input type="text" id="brandName" name="brandName" value="<c:out value="${product.brandName}"/>" maxlength="255" required>
            </div>
            
            <button type="submit">${empty product ? "Add Product" : "Save Changes"}</button>
        </form>
        
        <a href="/admin/dashboard" class="back-link">Back to Dashboard</a>
    </div>
</body>
</html>
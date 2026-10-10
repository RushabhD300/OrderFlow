<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8"%>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!DOCTYPE html>
<html>
<head>
    <meta charset="UTF-8">
    <title>Main Page - Ecommerce Application</title>
    <style>
        body {
            font-family: Arial, sans-serif;
            margin: 0;
            padding: 20px;
            background-color: #f4f4f4;
        }
        .container {
            max-width: 800px;
            margin: 20px auto;
            padding: 20px;
            background-color: #fff;
            border-radius: 5px;
            box-shadow: 0 0 10px rgba(0, 0, 0, 0.1);
        }
        h1 {
            color: #333;
        }
        p {
            margin-bottom: 15px;
        }
        .logout {
            text-align: right;
            margin-bottom: 15px;
        }
        .logout a {
            color: #f44336;
            text-decoration: none;
        }
    </style>
</head>
<body>
    <div class="container">
        <div class="logout">
            <a href="/users/logout">Logout</a>
        </div>
        
        <h1>Welcome, ${username}!</h1>
        
        <p>This is the main page of the Ecommerce Application.</p>
        
        <c:if test="${role == 'ADMIN'}">
            <p><a href="/admin/dashboard">Go to Admin Dashboard</a></p>
        </c:if>
    </div>
</body>
</html>
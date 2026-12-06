package com.payroll;
import java.sql.*;
public final class DB {
 private DB(){}
 public static Connection connect() throws SQLException {
  // Tomcat may initialize DriverManager before web app drivers are visible.
  try {
   Class.forName("com.mysql.cj.jdbc.Driver");
  } catch (ClassNotFoundException e) {
   throw new SQLException("MySQL Connector/J is missing from the application.", e);
  }
  String url=System.getenv().getOrDefault("PAYROLL_DB_URL","jdbc:mysql://localhost:3306/payrollpro");
  String user=System.getenv().getOrDefault("PAYROLL_DB_USER","root");
  String pass=System.getenv().getOrDefault("PAYROLL_DB_PASSWORD","");
  return DriverManager.getConnection(url,user,pass);
 }
}

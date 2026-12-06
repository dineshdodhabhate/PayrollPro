CREATE DATABASE IF NOT EXISTS payrollpro CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE payrollpro;

CREATE TABLE IF NOT EXISTS admins (
 id INT AUTO_INCREMENT PRIMARY KEY,
 username VARCHAR(80) NOT NULL UNIQUE,
 password_hash VARCHAR(256) NOT NULL,
 password_salt VARCHAR(128) NOT NULL,
 iterations INT NOT NULL,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS employees (
 id INT AUTO_INCREMENT PRIMARY KEY,
 full_name VARCHAR(120) NOT NULL,
 email VARCHAR(180) NOT NULL UNIQUE,
 department VARCHAR(80) NOT NULL,
 designation VARCHAR(100) NOT NULL,
 base_salary DECIMAL(12,2) NOT NULL,
 joining_date DATE NOT NULL,
 active BOOLEAN NOT NULL DEFAULT TRUE,
 CHECK (base_salary >= 0)
);
CREATE TABLE IF NOT EXISTS payroll (
 id INT AUTO_INCREMENT PRIMARY KEY,
 employee_id INT NOT NULL,
 pay_month CHAR(7) NOT NULL,
 working_days INT NOT NULL,
 present_days INT NOT NULL,
 allowance DECIMAL(12,2) NOT NULL DEFAULT 0,
 deduction DECIMAL(12,2) NOT NULL DEFAULT 0,
 earned_base DECIMAL(12,2) NOT NULL,
 gross DECIMAL(12,2) NOT NULL,
 net DECIMAL(12,2) NOT NULL,
 status VARCHAR(12) NOT NULL DEFAULT 'PENDING',
 created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
 UNIQUE KEY unique_payroll (employee_id, pay_month),
 FOREIGN KEY (employee_id) REFERENCES employees(id),
 CHECK (working_days BETWEEN 1 AND 31),
 CHECK (present_days BETWEEN 0 AND working_days),
 CHECK (allowance >= 0), CHECK (deduction >= 0), CHECK (net >= 0)
);
-- Do not store real payroll details until you've reviewed security and statutory requirements.
-- The application prompts you to create the first admin account on initial launch.

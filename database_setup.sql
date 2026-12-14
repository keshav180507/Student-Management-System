CREATE DATABASE IF NOT EXISTS student_management;
USE student_management;
CREATE TABLE IF NOT EXISTS students (
 id INT PRIMARY KEY,
 name VARCHAR(100) NOT NULL,
 course VARCHAR(50) NOT NULL,
 marks DOUBLE NOT NULL
);

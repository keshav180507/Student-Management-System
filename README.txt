STUDENT MANAGEMENT & PERFORMANCE SYSTEM - CA-4 MYSQL EDITION

IMPORTANT REQUIREMENTS
1. JDK 17 or later (or a compatible JDK).
2. MySQL Server installed and running.
3. MySQL Workbench is recommended for running the setup script.
4. Internet connection on first run to download MySQL Connector/J 9.5.0.

ONE-TIME MYSQL SETUP
1. Open MySQL Workbench and connect to your local MySQL Server.
2. Open database_setup.sql from this project folder.
3. Execute the full script. It creates database student_management and table students.
4. Open db.properties in Notepad or VS Code.
5. Set db.username and db.password to your own MySQL username and password.
   Example:
     db.username=root
     db.password=your_actual_mysql_password
   If your MySQL root account has no password, leave db.password blank.
6. Save db.properties.

RUN THE PROJECT
1. Double-click Run Project.bat.
2. On first launch, the script downloads MySQL Connector/J into the lib folder.
3. It compiles the Java source and launches the Swing application.
4. Use Database & Data > Test Connection to verify the database connection.

DATABASE DETAILS
Database: student_management
Table: students
Columns: id (primary key), name, course, marks

HOW IT WORKS
- Java connects to MySQL using JDBC.
- PreparedStatement is used for SELECT, INSERT and DELETE operations.
- The application loads existing student rows at startup.
- Add, update and delete operations are saved to MySQL.
- The application creates the students table if it does not already exist (the database itself must first be created by database_setup.sql).
- If the table is empty, three demo records are inserted automatically.
- The Sync Records to MySQL button saves the current collection in a transaction.
- Reload from MySQL refreshes the table from the database.

TROUBLESHOOTING
- Communications link failure: ensure MySQL Server is running.
- Access denied: correct username/password in db.properties.
- Unknown database: execute database_setup.sql in MySQL Workbench.
- Connector download failed: check internet, then run Run Project.bat again.

This version uses MySQL for persistent application data; CSV is no longer used as the database.

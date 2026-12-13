import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.stream.Collectors;

// Model class: represents one student record.
class Student implements Comparable<Student> {
    private int id;
    private String name;
    private String course;
    private double marks;

    public Student(int id, String name, String course, double marks) {
        this.id = id;
        this.name = name;
        this.course = course;
        this.marks = marks;
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public String getCourse() { return course; }
    public double getMarks() { return marks; }
    public void setId(int id) { this.id = id; }
    public void setName(String name) { this.name = name; }
    public void setCourse(String course) { this.course = course; }
    public void setMarks(double marks) { this.marks = marks; }
    public String getResult() { return marks >= 40 ? "Pass" : "Needs Support"; }

    // Natural ordering: lowest marks to highest marks.
    @Override
    public int compareTo(Student other) {
        return Double.compare(this.marks, other.marks);
    }
}

// Custom exception used for invalid student input.
class StudentValidationException extends Exception {
    public StudentValidationException(String message) { super(message); }
}

// Generic repository interface: T represents the stored object type.
interface DataRepository<T> { List<T> load() throws Exception; void save(List<T> records) throws Exception; }

// JDBC repository backed by MySQL.
class MySqlStudentRepository implements DataRepository<Student> {
    private final String url, username, password;
    MySqlStudentRepository(String url, String username, String password) { this.url=url; this.username=username; this.password=password; }
    private java.sql.Connection connect() throws java.sql.SQLException { return java.sql.DriverManager.getConnection(url, username, password); }
    public void initializeDatabase() throws java.sql.SQLException {
        String sql = "CREATE TABLE IF NOT EXISTS students (id INT PRIMARY KEY, name VARCHAR(100) NOT NULL, course VARCHAR(100) NOT NULL, marks DECIMAL(5,2) NOT NULL)";
        try (java.sql.Connection c=connect(); java.sql.Statement st=c.createStatement()) { st.executeUpdate(sql); }
    }
    public boolean testConnection() { try (java.sql.Connection c=connect()) { return c.isValid(3); } catch (java.sql.SQLException e) { return false; } }
    public List<Student> load() throws java.sql.SQLException {
        List<Student> rows=new ArrayList<>();
        try (java.sql.Connection c=connect(); java.sql.PreparedStatement ps=c.prepareStatement("SELECT id,name,course,marks FROM students ORDER BY id"); java.sql.ResultSet rs=ps.executeQuery()) {
            while(rs.next()) rows.add(new Student(rs.getInt("id"),rs.getString("name"),rs.getString("course"),rs.getDouble("marks")));
        } return rows;
    }
    // Transaction keeps a complete save atomic. PreparedStatement prevents SQL injection.
    public synchronized void save(List<Student> rows) throws java.sql.SQLException {
        try (java.sql.Connection c=connect()) {
            c.setAutoCommit(false);
            try (java.sql.PreparedStatement del=c.prepareStatement("DELETE FROM students"); java.sql.PreparedStatement ins=c.prepareStatement("INSERT INTO students(id,name,course,marks) VALUES(?,?,?,?)")) {
                del.executeUpdate();
                for(Student st:rows) { ins.setInt(1,st.getId()); ins.setString(2,st.getName()); ins.setString(3,st.getCourse()); ins.setDouble(4,st.getMarks()); ins.addBatch(); }
                ins.executeBatch(); c.commit();
            } catch(java.sql.SQLException e) { c.rollback(); throw e; } finally { c.setAutoCommit(true); }
        }
    }
}

class DatabaseConfig {
    static MySqlStudentRepository createRepository() {
        Properties p=new Properties();
        try(java.io.FileInputStream in=new java.io.FileInputStream("db.properties")) { p.load(in); } catch(java.io.IOException ignored) {}
        String url=p.getProperty("db.url","jdbc:mysql://localhost:3306/student_management?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC").trim();
        String user=p.getProperty("db.username","root").trim(); String pass=p.getProperty("db.password","");
        return new MySqlStudentRepository(url,user,pass);
    }
}

public class StudentManagementPro extends JFrame {
    private final ArrayList<Student> students = new ArrayList<>();
    private final HashSet<Integer> ids = new HashSet<>();
    private final HashMap<Integer, Student> studentMap = new HashMap<>();
    private final MySqlStudentRepository repository = DatabaseConfig.createRepository();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private final CardLayout cards = new CardLayout();
    private final JPanel content = new JPanel(cards);
    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"Student ID", "Name", "Course", "Marks", "Result"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable table = new JTable(model);
    private final JLabel totalValue = metricValue();
    private final JLabel averageValue = metricValue();
    private final JLabel passValue = metricValue();
    private final JLabel supportValue = metricValue();
    private final JLabel status = new JLabel("Ready | MySQL database");
    private final JTextField searchField = new JTextField(18);
    private final JTextArea reportArea = new JTextArea();
    private final Color navy = new Color(25, 43, 72);
    private final Color blue = new Color(45, 105, 180);
    private final Color background = new Color(241, 245, 250);

    public StudentManagementPro() {
        setTitle("Student Management & Performance System | CA-4 Edition");
        setSize(1180, 760);
        setMinimumSize(new Dimension(980, 650));
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent e) { executor.shutdown(); }
        });
        setLocationRelativeTo(null);
        getContentPane().setLayout(new BorderLayout());
        getContentPane().setBackground(background);

        add(buildSidebar(), BorderLayout.WEST);
        JPanel main = new JPanel(new BorderLayout());
        main.setBackground(background);
        main.add(buildHeader(), BorderLayout.NORTH);
        content.add(buildDashboard(), "Dashboard");
        content.add(buildStudents(), "Students");
        content.add(buildPerformance(), "Performance");
        content.add(buildBackup(), "Backup");
        main.add(content, BorderLayout.CENTER);
        main.add(buildStatusBar(), BorderLayout.SOUTH);
        add(main, BorderLayout.CENTER);

        loadStartupData();
        refreshAll();
    }

    private JLabel metricValue() {
        JLabel label = new JLabel("0");
        label.setFont(new Font("SansSerif", Font.BOLD, 30));
        label.setForeground(navy);
        return label;
    }

    private JPanel buildSidebar() {
        JPanel panel = new JPanel();
        panel.setPreferredSize(new Dimension(210, 0));
        panel.setBackground(navy);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        JLabel brand = new JLabel("  CAMPUS MANAGER");
        brand.setForeground(Color.WHITE);
        brand.setFont(new Font("SansSerif", Font.BOLD, 19));
        brand.setBorder(BorderFactory.createEmptyBorder(30, 10, 42, 5));
        panel.add(brand);
        addNav(panel, "Dashboard", "Dashboard");
        addNav(panel, "Student Management", "Students");
        addNav(panel, "Performance & Reports", "Performance");
        addNav(panel, "Backup & Data", "Backup");
        panel.add(Box.createVerticalGlue());
        JLabel footer = new JLabel("  JAVA SWING | CA-4");
        footer.setForeground(new Color(180, 195, 215));
        footer.setBorder(BorderFactory.createEmptyBorder(15, 8, 20, 5));
        panel.add(footer);
        return panel;
    }

    private void addNav(JPanel panel, String text, String page) {
        JButton button = new JButton(text);
        button.setMaximumSize(new Dimension(200, 48));
        button.setAlignmentX(Component.CENTER_ALIGNMENT);
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setForeground(Color.WHITE);
        button.setBackground(new Color(39, 61, 96));
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createEmptyBorder(12, 17, 12, 5));
        button.setFont(new Font("SansSerif", Font.BOLD, 12));
        button.addActionListener(e -> {
            cards.show(content, page);
            if (page.equals("Dashboard") || page.equals("Performance")) refreshAll();
        });
        panel.add(button);
        panel.add(Box.createVerticalStrut(9));
    }

    private JPanel buildHeader() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createEmptyBorder(17, 25, 17, 25));
        JLabel title = new JLabel("Student Management & Performance System");
        title.setFont(new Font("SansSerif", Font.BOLD, 22));
        title.setForeground(navy);
        JLabel subtitle = new JLabel("Manage student records, monitor results and generate academic reports");
        subtitle.setForeground(Color.GRAY);
        JPanel labels = new JPanel(new GridLayout(2, 1, 0, 5));
        labels.setOpaque(false);
        labels.add(title);
        labels.add(subtitle);
        panel.add(labels, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildStatusBar() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 15, 8, 15));
        status.setForeground(new Color(70, 85, 105));
        panel.add(status, BorderLayout.WEST);
        return panel;
    }

    private JPanel page(String title, String subtitle) {
        JPanel panel = new JPanel(new BorderLayout(15, 18));
        panel.setBackground(background);
        panel.setBorder(BorderFactory.createEmptyBorder(23, 25, 20, 25));
        JLabel heading = new JLabel(title);
        heading.setFont(new Font("SansSerif", Font.BOLD, 24));
        heading.setForeground(navy);
        JLabel description = new JLabel(subtitle);
        description.setForeground(Color.GRAY);
        JPanel labels = new JPanel(new GridLayout(2, 1, 0, 5));
        labels.setOpaque(false);
        labels.add(heading);
        labels.add(description);
        panel.add(labels, BorderLayout.NORTH);
        return panel;
    }

    private JPanel buildDashboard() {
        JPanel panel = page("Dashboard", "Live overview calculated from the current student records");
        JPanel body = new JPanel(new BorderLayout(15, 18));
        body.setOpaque(false);
        JPanel metrics = new JPanel(new GridLayout(1, 4, 13, 13));
        metrics.setOpaque(false);
        metrics.add(metricCard("TOTAL STUDENTS", totalValue));
        metrics.add(metricCard("AVERAGE MARKS", averageValue));
        metrics.add(metricCard("PASSED (40+)", passValue));
        metrics.add(metricCard("NEED SUPPORT", supportValue));
        JPanel info = new JPanel(new GridLayout(0, 1, 0, 12));
        info.setBackground(Color.WHITE);
        info.setBorder(BorderFactory.createEmptyBorder(25, 25, 25, 25));
        JLabel welcome = new JLabel("Welcome to Campus Manager");
        welcome.setFont(new Font("SansSerif", Font.BOLD, 20));
        JLabel detail = new JLabel("Use Student Management to maintain records and Performance to review class results.");
        JLabel tech = new JLabel("Core Java | OOP | Collections | Generics | Streams | Concurrency | JDBC + MySQL");
        detail.setForeground(Color.DARK_GRAY);
        tech.setForeground(new Color(45, 105, 180));
        info.add(welcome); info.add(detail); info.add(tech);
        body.add(metrics, BorderLayout.NORTH);
        body.add(info, BorderLayout.CENTER);
        panel.add(body, BorderLayout.CENTER);
        return panel;
    }

    private JPanel metricCard(String title, JLabel value) {
        JPanel card = new JPanel(new GridLayout(2, 1, 0, 9));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(220, 228, 238)),
                BorderFactory.createEmptyBorder(17, 16, 17, 16)));
        JLabel label = new JLabel(title);
        label.setForeground(Color.GRAY);
        label.setFont(new Font("SansSerif", Font.BOLD, 10));
        card.add(label); card.add(value);
        return card;
    }

    private JPanel buildStudents() {
        JPanel panel = page("Student Management", "Add, search, update, delete and filter student records");
        JPanel body = new JPanel(new BorderLayout(10, 12));
        body.setOpaque(false);
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 5));
        toolbar.setOpaque(false);
        JButton add = action("Add Student", blue);
        JButton edit = action("Update", navy);
        JButton delete = action("Delete", new Color(180, 65, 65));
        JButton showAll = action("Show All", navy);
        JButton search = action("Search", blue);
        toolbar.add(add); toolbar.add(edit); toolbar.add(delete); toolbar.add(showAll);
        toolbar.add(new JLabel("Search ID / Name / Course:"));
        toolbar.add(searchField); toolbar.add(search);
        styleTable();
        table.setAutoCreateRowSorter(true);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(215, 225, 237)));
        body.add(toolbar, BorderLayout.NORTH);
        body.add(scroll, BorderLayout.CENTER);
        panel.add(body, BorderLayout.CENTER);

        add.addActionListener(e -> studentDialog(null));
        edit.addActionListener(e -> { Student s = selectedStudent(); if (s != null) studentDialog(s); });
        delete.addActionListener(e -> deleteSelected());
        showAll.addActionListener(e -> { refreshTable(students); searchField.setText(""); setStatus("Showing all student records."); });
        search.addActionListener(e -> searchStudents());
        searchField.addActionListener(e -> searchStudents());
        return panel;
    }

    private JPanel buildPerformance() {
        JPanel panel = page("Performance & Reports", "Sort academic results, filter pass/fail records and generate a class report");
        JPanel body = new JPanel(new BorderLayout(12, 12));
        body.setOpaque(false);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        actions.setOpaque(false);
        JButton sort = action("Sort by Marks", navy);
        JButton passed = action("Show Passed", new Color(55, 135, 105));
        JButton support = action("Show Needs Support", new Color(180, 110, 45));
        JButton report = action("Generate Report", blue);
        JButton export = action("Export Report TXT", new Color(115, 90, 160));
        actions.add(sort); actions.add(passed); actions.add(support); actions.add(report); actions.add(export);
        reportArea.setEditable(false);
        reportArea.setFont(new Font("Monospaced", Font.PLAIN, 13));
        reportArea.setText("Select Generate Report to calculate the class summary.\n");
        JScrollPane output = new JScrollPane(reportArea);
        output.setBorder(BorderFactory.createTitledBorder("Class Report Output"));
        body.add(actions, BorderLayout.NORTH); body.add(output, BorderLayout.CENTER);
        panel.add(body, BorderLayout.CENTER);

        sort.addActionListener(e -> {
            List<Student> sorted = new ArrayList<>(students);
            Collections.sort(sorted); // Comparable implementation
            refreshTable(sorted);
            setStatus("Sorted students by marks using Comparable.");
        });
        passed.addActionListener(e -> refreshTable(students.stream().filter(s -> s.getMarks() >= 40).collect(Collectors.toList())));
        support.addActionListener(e -> refreshTable(students.stream().filter(s -> s.getMarks() < 40).collect(Collectors.toList())));
        report.addActionListener(e -> generateReportAsync());
        export.addActionListener(e -> exportReport());
        return panel;
    }

    private JPanel buildBackup() {
        JPanel panel = page("Database & Data", "Manage persistent student records using JDBC and MySQL");
        JPanel body = new JPanel(new BorderLayout(12, 12));
        body.setOpaque(false);
        JPanel card = new JPanel(new GridLayout(0, 1, 0, 14));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createEmptyBorder(25, 25, 25, 25));
        JLabel title = new JLabel("MySQL Database Storage");
        title.setFont(new Font("SansSerif", Font.BOLD, 19));
        JLabel detail = new JLabel("Student records are stored in the student_management database, in the students table.");
        detail.setForeground(Color.GRAY);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        buttons.setOpaque(false);
        JButton save = action("Sync Records to MySQL", new Color(115, 90, 160));
        JButton load = action("Reload from MySQL", blue);
        JButton test = action("Test Connection", new Color(55, 135, 105));
        buttons.add(save); buttons.add(load); buttons.add(test);
        JLabel note = new JLabel("JDBC PreparedStatement + MySQL | Records remain saved after closing the application.");
        note.setForeground(new Color(70, 85, 105));
        card.add(title); card.add(detail); card.add(buttons); card.add(note);
        body.add(card, BorderLayout.NORTH);
        panel.add(body, BorderLayout.CENTER);
        save.addActionListener(e -> saveBackupAsync());
        load.addActionListener(e -> reloadFromDatabase());
        test.addActionListener(e -> testDatabaseConnection());
        return panel;
    }

    private JButton action(String text, Color color) {
        JButton button = new JButton(text);
        button.setBackground(color); button.setForeground(Color.WHITE);
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createEmptyBorder(9, 13, 9, 13));
        button.setFont(new Font("SansSerif", Font.BOLD, 11));
        return button;
    }

    private void styleTable() {
        table.setRowHeight(29);
        table.setFont(new Font("SansSerif", Font.PLAIN, 13));
        table.getTableHeader().setFont(new Font("SansSerif", Font.BOLD, 12));
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    }

    private void studentDialog(Student existing) {
        JTextField idField = new JTextField(existing == null ? "" : String.valueOf(existing.getId()));
        JTextField nameField = new JTextField(existing == null ? "" : existing.getName());
        JTextField courseField = new JTextField(existing == null ? "" : existing.getCourse());
        JTextField marksField = new JTextField(existing == null ? "" : String.valueOf(existing.getMarks()));
        Object[] fields = {"Student ID:", idField, "Name:", nameField, "Course:", courseField, "Marks (0-100):", marksField};
        int choice = JOptionPane.showConfirmDialog(this, fields,
                existing == null ? "Add Student" : "Update Student", JOptionPane.OK_CANCEL_OPTION);
        if (choice != JOptionPane.OK_OPTION) return;
        try {
            int id = Integer.parseInt(idField.getText().trim());
            String name = nameField.getText().trim();
            String course = courseField.getText().trim();
            double marks = Double.parseDouble(marksField.getText().trim());
            validateStudent(id, name, course, marks);
            if (existing == null) {
                if (ids.contains(id)) throw new StudentValidationException("Student ID already exists.");
                addStudent(new Student(id, name, course, marks));
                setStatus("Student added successfully.");
            } else {
                if (id != existing.getId() && ids.contains(id))
                    throw new StudentValidationException("Another student already uses this ID.");
                ids.remove(existing.getId()); studentMap.remove(existing.getId());
                existing.setId(id); existing.setName(name); existing.setCourse(course); existing.setMarks(marks);
                ids.add(id); studentMap.put(id, existing);
                setStatus("Student record updated successfully.");
            }
            refreshAll();
            persistCurrentRecords();
        } catch (NumberFormatException ex) {
            showError("ID must be a whole number and marks must be numeric.");
        } catch (StudentValidationException ex) {
            showError(ex.getMessage());
        }
    }

    private void validateStudent(int id, String name, String course, double marks)
            throws StudentValidationException {
        if (id <= 0) throw new StudentValidationException("Student ID must be greater than zero.");
        if (name.isEmpty()) throw new StudentValidationException("Student name cannot be empty.");
        if (course.isEmpty()) throw new StudentValidationException("Course cannot be empty.");
        if (marks < 0 || marks > 100) throw new StudentValidationException("Marks must be between 0 and 100.");
    }

    private void addStudent(Student student) {
        students.add(student);
        ids.add(student.getId());
        studentMap.put(student.getId(), student);
    }

    private Student selectedStudent() {
        int selectedRow = table.getSelectedRow();
        if (selectedRow < 0) { showError("Please select a student row first."); return null; }
        int modelRow = table.convertRowIndexToModel(selectedRow);
        int id = ((Number) model.getValueAt(modelRow, 0)).intValue();
        return studentMap.get(id);
    }

    private void deleteSelected() {
        Student student = selectedStudent();
        if (student == null) return;
        int choice = JOptionPane.showConfirmDialog(this, "Delete " + student.getName() + "?",
                "Confirm Delete", JOptionPane.YES_NO_OPTION);
        if (choice == JOptionPane.YES_OPTION) {
            students.remove(student); ids.remove(student.getId()); studentMap.remove(student.getId());
            refreshAll(); persistCurrentRecords(); setStatus("Student deleted successfully.");
        }
    }

    private void searchStudents() {
        String query = searchField.getText().trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) { refreshTable(students); return; }
        List<Student> matches = students.stream().filter(s ->
                String.valueOf(s.getId()).contains(query) ||
                s.getName().toLowerCase(Locale.ROOT).contains(query) ||
                s.getCourse().toLowerCase(Locale.ROOT).contains(query))
                .collect(Collectors.toList());
        refreshTable(matches);
        setStatus(matches.size() + " matching student record(s) found.");
    }

    private void refreshTable(List<Student> records) {
        model.setRowCount(0);
        for (Student s : records) model.addRow(new Object[]{s.getId(), s.getName(), s.getCourse(),
                String.format(Locale.US, "%.2f", s.getMarks()), s.getResult()});
    }

    private void refreshAll() {
        refreshTable(students);
        totalValue.setText(String.valueOf(students.size()));
        double average = students.stream().mapToDouble(Student::getMarks).average().orElse(0.0);
        long passed = students.stream().filter(s -> s.getMarks() >= 40).count();
        averageValue.setText(String.format(Locale.US, "%.1f", average));
        passValue.setText(String.valueOf(passed));
        supportValue.setText(String.valueOf(students.size() - passed));
    }

    private String buildReport() {
        double average = students.stream().mapToDouble(Student::getMarks).average().orElse(0.0);
        long passed = students.stream().filter(s -> s.getMarks() >= 40).count();
        Map<String, Long> courseCounts = students.stream().collect(Collectors.groupingBy(
                Student::getCourse, TreeMap::new, Collectors.counting()));
        StringBuilder report = new StringBuilder();
        report.append("STUDENT MANAGEMENT - CLASS PERFORMANCE REPORT\n");
        report.append("==============================================\n\n");
        report.append("Total students : ").append(students.size()).append('\n');
        report.append("Average marks  : ").append(String.format(Locale.US, "%.2f", average)).append('\n');
        report.append("Passed         : ").append(passed).append('\n');
        report.append("Needs support  : ").append(students.size() - passed).append("\n\n");
        report.append("COURSE-WISE STUDENT COUNT\n-------------------------\n");
        for (Map.Entry<String, Long> entry : courseCounts.entrySet())
            report.append(entry.getKey()).append(" : ").append(entry.getValue()).append('\n');
        report.append("\nSTUDENT DETAILS\n---------------\n");
        for (Student s : students)
            report.append(s.getId()).append(" | ").append(s.getName()).append(" | ")
                    .append(s.getCourse()).append(" | ").append(s.getMarks()).append(" | ")
                    .append(s.getResult()).append('\n');
        return report.toString();
    }

    private void generateReportAsync() {
        reportArea.setText("Generating report in background...\n");
        List<Student> snapshot = new ArrayList<>(students);
        Future<String> future = executor.submit(() -> buildReportFrom(snapshot));
        executor.submit(() -> {
            try {
                String result = future.get();
                SwingUtilities.invokeLater(() -> { reportArea.setText(result); setStatus("Report generated using ExecutorService and Future."); });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> showError("Report generation failed: " + ex.getMessage()));
            }
        });
    }

    private String buildReportFrom(List<Student> records) {
        double average = records.stream().mapToDouble(Student::getMarks).average().orElse(0.0);
        long passed = records.stream().filter(s -> s.getMarks() >= 40).count();
        Map<String, Long> courseCounts = records.stream().collect(Collectors.groupingBy(Student::getCourse, TreeMap::new, Collectors.counting()));
        StringBuilder out = new StringBuilder("STUDENT MANAGEMENT - CLASS PERFORMANCE REPORT\n==============================================\n\n");
        out.append("Total students : ").append(records.size()).append('\n');
        out.append("Average marks  : ").append(String.format(Locale.US, "%.2f", average)).append('\n');
        out.append("Passed         : ").append(passed).append('\n');
        out.append("Needs support  : ").append(records.size() - passed).append("\n\nCOURSE-WISE COUNT\n-----------------\n");
        courseCounts.forEach((course, count) -> out.append(course).append(" : ").append(count).append('\n'));
        out.append("\nSTUDENT DETAILS\n---------------\n");
        for (Student s : records) out.append(s.getId()).append(" | ").append(s.getName()).append(" | ")
                .append(s.getCourse()).append(" | ").append(s.getMarks()).append(" | ").append(s.getResult()).append('\n');
        return out.toString();
    }

    private void exportReport() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("Class_Performance_Report.txt"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try (Writer writer = new OutputStreamWriter(new FileOutputStream(chooser.getSelectedFile()), StandardCharsets.UTF_8)) {
            writer.write(reportArea.getText());
            setStatus("Report exported to " + chooser.getSelectedFile().getName());
        } catch (IOException ex) { showError("Could not export report: " + ex.getMessage()); }
    }

    private void saveBackupAsync() {
        List<Student> snapshot=new ArrayList<>(students); setStatus("Saving records to MySQL...");
        executor.submit(() -> { try { repository.save(snapshot); SwingUtilities.invokeLater(() -> setStatus("Records saved successfully in MySQL.")); }
            catch(Exception ex) { SwingUtilities.invokeLater(() -> showError("MySQL save failed: "+ex.getMessage())); } });
    }
    private void persistCurrentRecords() {
        try { repository.save(new ArrayList<>(students)); setStatus("Changes saved to MySQL database."); }
        catch(Exception ex) { setStatus("Database save failed."); showError("Could not save changes to MySQL: "+ex.getMessage()); }
    }
    private void reloadFromDatabase() {
        try { List<Student> loaded=repository.load(); replaceAllStudents(loaded); refreshAll(); setStatus("Reloaded "+loaded.size()+" student record(s) from MySQL."); }
        catch(Exception ex) { showError("Could not load data from MySQL: "+ex.getMessage()); }
    }
    private void testDatabaseConnection() {
        if(repository.testConnection()) { JOptionPane.showMessageDialog(this,"MySQL connection successful!","Database Status",JOptionPane.INFORMATION_MESSAGE); setStatus("MySQL connection is active."); }
        else { showError("Could not connect. Start MySQL Server and check db.properties username/password."); setStatus("MySQL connection failed."); }
    }
    private void loadStartupData() {
        try { repository.initializeDatabase(); List<Student> loaded=repository.load();
            if(loaded.isEmpty()) { addSampleData(); repository.save(new ArrayList<>(students)); setStatus("Connected to MySQL. Demo records inserted into empty table."); }
            else { replaceAllStudents(loaded); setStatus("Connected to MySQL. Loaded "+loaded.size()+" records."); }
        } catch(Exception ex) { setStatus("MySQL unavailable. Configure db.properties.");
            SwingUtilities.invokeLater(() -> showError("Unable to connect to MySQL.\n\n1. Start MySQL Server.\n2. Run database_setup.sql in MySQL Workbench.\n3. Set username/password in db.properties.\n\nDetails: "+ex.getMessage())); }
    }
    private void replaceAllStudents(List<Student> records) throws Exception {
        Set<Integer> unique=new HashSet<>();
        for(Student st:records) { try { validateStudent(st.getId(),st.getName(),st.getCourse(),st.getMarks()); }
            catch(StudentValidationException ex) { throw new Exception("Invalid student record: "+ex.getMessage(),ex); }
            if(!unique.add(st.getId())) throw new Exception("Duplicate student ID: "+st.getId()); }
        students.clear(); ids.clear(); studentMap.clear(); for(Student st:records) addStudent(st);
    }

    private void addSampleData() {
        addStudent(new Student(101, "Aisha", "CSE", 85));
        addStudent(new Student(102, "Rahul", "CSE", 72));
        addStudent(new Student(103, "Meera", "IT", 38));
    }

    private void setStatus(String message) { status.setText(message); }
    private void showError(String message) { JOptionPane.showMessageDialog(this, message, "Notice", JOptionPane.ERROR_MESSAGE); }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new StudentManagementPro().setVisible(true));
    }
}

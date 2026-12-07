package com.payroll;

import com.google.gson.*;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

@WebServlet("/api/*")
public class ApiServlet extends HttpServlet {
    private final Gson gson = new Gson();
    private static final String CSRF = "csrf";

    private void send(HttpServletResponse r, int status, Object data) throws IOException {
        r.setStatus(status);
        r.setContentType("application/json;charset=UTF-8");
        r.setHeader("Cache-Control", "no-store");
        r.setHeader("X-Content-Type-Options", "nosniff");
        r.getWriter().write(gson.toJson(data));
    }
    private Map<String, Object> error(String message) { return Map.of("error", message); }
    private JsonObject read(HttpServletRequest q) throws IOException {
        try {
            JsonElement element = JsonParser.parseReader(q.getReader());
            if (!element.isJsonObject()) throw new IllegalArgumentException("Expected a JSON object");
            return element.getAsJsonObject();
        } catch (JsonParseException e) { throw new IllegalArgumentException("Invalid JSON request"); }
    }
    private String str(JsonObject o, String key) {
        if (!o.has(key) || o.get(key).isJsonNull()) throw new IllegalArgumentException("Missing: " + key);
        return o.get(key).getAsString().trim();
    }
    private int num(JsonObject o, String key) { return Integer.parseInt(str(o, key)); }
    private BigDecimal amount(JsonObject o, String key) { return new BigDecimal(str(o, key)); }
    private String path(HttpServletRequest q) { return q.getPathInfo() == null ? "" : q.getPathInfo(); }
    private List<Map<String,Object>> rows(ResultSet rs) throws SQLException {
        List<Map<String,Object>> result = new ArrayList<>();
        ResultSetMetaData m = rs.getMetaData();
        while (rs.next()) {
            Map<String,Object> item = new LinkedHashMap<>();
            for (int i=1; i<=m.getColumnCount(); i++) { Object value = rs.getObject(i); if (value instanceof java.sql.Date) value = value.toString(); item.put(m.getColumnLabel(i), value); }
            result.add(item);
        }
        return result;
    }
    private boolean authenticated(HttpServletRequest q) {
        HttpSession s = q.getSession(false);
        return s != null && s.getAttribute("admin") != null;
    }
    private boolean validCsrf(HttpServletRequest q) {
        HttpSession s=q.getSession(false);
        return s!=null && s.getAttribute(CSRF)!=null &&
            Objects.equals(s.getAttribute(CSRF),q.getHeader("X-CSRF-Token"));
    }
    private Map<String,Object> sessionInfo(HttpServletRequest q) {
        HttpSession s=q.getSession(false);
        if (s==null || s.getAttribute("admin")==null) return Map.of("authenticated",false);
        return Map.of("authenticated",true,"username",s.getAttribute("admin"),"csrf",s.getAttribute(CSRF));
    }
    private void startSession(HttpServletRequest q, String username) {
        HttpSession prior=q.getSession(false); if(prior!=null)prior.invalidate();
        HttpSession s=q.getSession(true);s.setMaxInactiveInterval(30*60);
        s.setAttribute("admin",username);s.setAttribute(CSRF,UUID.randomUUID().toString());
    }
    private void checkText(String s, int length, String field) {
        if(s.isBlank() || s.length()>length)throw new IllegalArgumentException("Invalid " + field);
    }
    private void checkMoney(BigDecimal money, String field) {
        if(money.signum()<0 || money.scale()>2 || money.compareTo(new BigDecimal("9999999999.99"))>0)
            throw new IllegalArgumentException("Invalid " + field);
    }
    // Keep the existing email format check without regex backtracking.
    private static boolean validEmployeeEmail(String email) {
        int length = email.length();
        if (length > 180) return false;

        int at = email.indexOf('@');
        if (at <= 0 || email.indexOf('@', at + 1) >= 0) return false;

        int dot = email.lastIndexOf('.', length - 2);
        if (dot <= at + 1) return false;

        for (int i = 0; i < length; i++) {
            char ch = email.charAt(i);
            if (ch == ' ' || (ch >= '\t' && ch <= '\r')) return false;
        }
        return true;
    }
    private void employeeSave(Connection c, JsonObject o, Integer id) throws SQLException {
        String name=str(o,"full_name"), email=str(o,"email"), dept=str(o,"department"), title=str(o,"designation");
        BigDecimal salary=amount(o,"base_salary"); LocalDate joined=LocalDate.parse(str(o,"joining_date"));
        checkText(name,120,"name");checkText(dept,80,"department");checkText(title,100,"designation");
        if (!validEmployeeEmail(email)) throw new IllegalArgumentException("Invalid email address");
        checkMoney(salary,"base salary");
        String sql=id==null ? "INSERT INTO employees(full_name,email,department,designation,base_salary,joining_date) VALUES(?,?,?,?,?,?)"
          : "UPDATE employees SET full_name=?,email=?,department=?,designation=?,base_salary=?,joining_date=? WHERE id=?";
        try(PreparedStatement s=c.prepareStatement(sql)) {
            s.setString(1,name);s.setString(2,email);s.setString(3,dept);s.setString(4,title);
            s.setBigDecimal(5,salary);s.setDate(6,java.sql.Date.valueOf(joined));
            if(id!=null)s.setInt(7,id);
            if(s.executeUpdate()!=1)throw new IllegalArgumentException("Employee not found");
        }
    }
    private boolean hasAdmin(Connection c) throws SQLException {
        try(Statement s=c.createStatement();ResultSet rs=s.executeQuery("SELECT COUNT(*) FROM admins")){
            rs.next();return rs.getInt(1)>0;
        }
    }
    private void setup(HttpServletRequest q, HttpServletResponse r, JsonObject o) throws Exception {
        String user=str(o,"username"), pass=str(o,"password");
        if(!user.matches("[a-zA-Z0-9_.-]{4,80}") || pass.length()<12 || pass.length()>128)
            throw new IllegalArgumentException("Username must be 4+ characters; password must be 12–128 characters");
        try(Connection c=DB.connect()) {
            c.setAutoCommit(false);
            try {
                // Lock the bootstrap path so two concurrent requests cannot create multiple first admins.
                try(Statement lock=c.createStatement(); ResultSet acquired=lock.executeQuery("SELECT GET_LOCK('payrollpro_admin_setup', 10)")) {
                    if(!acquired.next() || acquired.getInt(1)!=1)throw new IllegalStateException("Could not lock initial setup");
                }
                if(hasAdmin(c)) { send(r,409,error("Admin account already exists"));return; }
                String salt=PasswordUtil.newSalt();
                String hash=PasswordUtil.hash(pass.toCharArray(),salt,PasswordUtil.ITERATIONS);
                try(PreparedStatement s=c.prepareStatement("INSERT INTO admins(username,password_hash,password_salt,iterations) VALUES(?,?,?,?)")){
                    s.setString(1,user);s.setString(2,hash);s.setString(3,salt);s.setInt(4,PasswordUtil.ITERATIONS);s.executeUpdate();
                }
                c.commit(); startSession(q,user);send(r,201,sessionInfo(q));
            } finally {
                try(Statement unlock=c.createStatement()){unlock.execute("SELECT RELEASE_LOCK('payrollpro_admin_setup')");}
                c.setAutoCommit(true);
            }
        }
    }
    private void login(HttpServletRequest q, HttpServletResponse r, JsonObject o) throws Exception {
        String user=str(o,"username"),pass=str(o,"password");
        if(user.length()>80 || pass.length()>128)throw new IllegalArgumentException("Invalid credentials");
        try(Connection c=DB.connect();PreparedStatement s=c.prepareStatement("SELECT password_hash,password_salt,iterations FROM admins WHERE username=?")){
            s.setString(1,user);
            try(ResultSet rs=s.executeQuery()){
                if(!rs.next() || !PasswordUtil.verify(pass.toCharArray(),rs.getString(2),rs.getInt(3),rs.getString(1))) {
                    send(r,401,error("Invalid username or password"));return;
                }
            }
        }
        startSession(q,user);send(r,200,sessionInfo(q));
    }
    @Override protected void doGet(HttpServletRequest q,HttpServletResponse r)throws IOException {
        String p=path(q);
        try {
            if(p.equals("/session")){send(r,200,sessionInfo(q));return;}
            if(p.equals("/setup-status")){try(Connection c=DB.connect()){send(r,200,Map.of("needsSetup",!hasAdmin(c)));}return;}
            if(!authenticated(q)){send(r,401,error("Please log in"));return;}
            try(Connection c=DB.connect()){
                if(p.equals("/employees")){
                    try(PreparedStatement s=c.prepareStatement("SELECT id,full_name,email,department,designation,base_salary,joining_date,active FROM employees ORDER BY id DESC");ResultSet rs=s.executeQuery()) {send(r,200,rows(rs));}return;
                }
                if(p.equals("/payroll")){
                    try(PreparedStatement s=c.prepareStatement("SELECT p.*,e.full_name,e.email,e.department,e.designation FROM payroll p JOIN employees e ON p.employee_id=e.id ORDER BY p.pay_month DESC,p.id DESC");ResultSet rs=s.executeQuery()){send(r,200,rows(rs));}return;
                }
                if(p.equals("/dashboard")){
                    String sql="SELECT (SELECT COUNT(*) FROM employees WHERE active=1) employees,"
                      +"(SELECT COALESCE(SUM(net),0) FROM payroll WHERE pay_month=DATE_FORMAT(CURRENT_DATE(),'%Y-%m')) monthly_total,"
                      +"(SELECT COUNT(*) FROM payroll WHERE pay_month=DATE_FORMAT(CURRENT_DATE(),'%Y-%m') AND status='PAID') paid_count,"
                      +"(SELECT COUNT(*) FROM payroll WHERE pay_month=DATE_FORMAT(CURRENT_DATE(),'%Y-%m') AND status='PENDING') pending_count";
                    try(Statement s=c.createStatement();ResultSet rs=s.executeQuery(sql)){send(r,200,rows(rs).get(0));}return;
                }
                send(r,404,error("Unknown endpoint"));
            }
        } catch(Exception ex){getServletContext().log("GET failed",ex);send(r,500,error("Server or database error; check Tomcat logs"));}
    }
    @Override protected void doPost(HttpServletRequest q,HttpServletResponse r)throws IOException {
        String p=path(q);
        try {
            if(p.equals("/setup")){setup(q,r,read(q));return;}
            if(p.equals("/login")){login(q,r,read(q));return;}
            if(!authenticated(q)){send(r,401,error("Please log in"));return;}
            if(!validCsrf(q)){send(r,403,error("Security token invalid; refresh the page"));return;}
            if(p.equals("/logout")){q.getSession(false).invalidate();send(r,200,Map.of("message","Logged out"));return;}
            JsonObject o=read(q);
            try(Connection c=DB.connect()){
                if(p.equals("/employees")){employeeSave(c,o,null);send(r,201,Map.of("message","Employee added"));return;}
                if(p.equals("/payroll")){
                    int emp=num(o,"employee_id"),working=num(o,"working_days"),present=num(o,"present_days");
                    String month=str(o,"pay_month");YearMonth ym=YearMonth.parse(month);
                    if(!ym.toString().equals(month) || working<1 || working>ym.lengthOfMonth() || present<0 || present>working)
                        throw new IllegalArgumentException("Invalid payroll days or month");
                    BigDecimal allowance=amount(o,"allowance"),deduction=amount(o,"deduction");
                    checkMoney(allowance,"allowance");checkMoney(deduction,"deduction");
                    BigDecimal base;
                    try(PreparedStatement s=c.prepareStatement("SELECT base_salary FROM employees WHERE id=? AND active=1")) {
                        s.setInt(1,emp);try(ResultSet rs=s.executeQuery()){
                            if(!rs.next())throw new IllegalArgumentException("Active employee not found");base=rs.getBigDecimal(1);
                        }
                    }
                    BigDecimal earned=PayrollMath.earnedBase(base,working,present);
                    BigDecimal gross=earned.add(allowance),net=PayrollMath.net(gross,deduction);
                    if(net.signum()<0)throw new IllegalArgumentException("Deductions exceed earnings");
                    try(PreparedStatement s=c.prepareStatement("INSERT INTO payroll(employee_id,pay_month,working_days,present_days,allowance,deduction,earned_base,gross,net) VALUES(?,?,?,?,?,?,?,?,?)")){
                        s.setInt(1,emp);s.setString(2,month);s.setInt(3,working);s.setInt(4,present);s.setBigDecimal(5,allowance);
                        s.setBigDecimal(6,deduction);s.setBigDecimal(7,earned);s.setBigDecimal(8,gross);s.setBigDecimal(9,net);s.executeUpdate();
                    }
                    send(r,201,Map.of("message","Payroll generated","net",net));return;
                }
                send(r,404,error("Unknown endpoint"));
            }
        } catch(IllegalArgumentException ex){send(r,400,error(ex.getMessage()));}
        catch(SQLIntegrityConstraintViolationException ex){send(r,409,error("Duplicate employee email or payroll month"));}
        catch(Exception ex){getServletContext().log("POST failed",ex);send(r,500,error("Server or database error; check Tomcat logs"));}
    }
    @Override protected void doPut(HttpServletRequest q,HttpServletResponse r)throws IOException {
        if(!authenticated(q)){send(r,401,error("Please log in"));return;}
        if(!validCsrf(q)){send(r,403,error("Security token invalid"));return;}
        if(!path(q).matches("/employees/\\d+")){send(r,404,error("Unknown endpoint"));return;}
        try(Connection c=DB.connect()){
            int id=Integer.parseInt(path(q).substring("/employees/".length()));
            employeeSave(c,read(q),id);send(r,200,Map.of("message","Employee updated"));
        } catch(IllegalArgumentException ex){send(r,400,error(ex.getMessage()));}
        catch(SQLIntegrityConstraintViolationException ex){send(r,409,error("Email already in use"));}
        catch(Exception ex){getServletContext().log("PUT failed",ex);send(r,500,error("Update failed"));}
    }
    // Servlet 6.0 lacks automatic PATCH dispatch.
    @Override protected void service(HttpServletRequest q,HttpServletResponse r)
            throws jakarta.servlet.ServletException, IOException {
        String requestPath = path(q);
        if ("PATCH".equals(q.getMethod()) &&
                ("/payroll".equals(requestPath) ||
                 requestPath.matches("/employees/\\d+/status"))) {
            handlePayrollPatch(q,r);
            return;
        }
        super.service(q,r);
    }
    private void handlePayrollPatch(HttpServletRequest q,HttpServletResponse r)throws IOException {
        if(!authenticated(q)){send(r,401,error("Please log in"));return;}
        if(!validCsrf(q)){send(r,403,error("Security token invalid"));return;}
        String p=path(q);
        try(Connection c=DB.connect()){
            JsonObject o=read(q);
            if(p.matches("/employees/\\d+/status")){
                int id=Integer.parseInt(p.split("/")[2]);
                boolean active=o.get("active").getAsBoolean();
                try(PreparedStatement s=c.prepareStatement("UPDATE employees SET active=? WHERE id=?")){
                    s.setBoolean(1,active);s.setInt(2,id);
                    if(s.executeUpdate()<1){send(r,404,error("Employee not found"));return;}
                }
                send(r,200,Map.of("message","Employee status updated"));return;
            }
            if(p.equals("/payroll")){
                int id=num(o,"id");
                try(PreparedStatement s=c.prepareStatement("UPDATE payroll SET status='PAID' WHERE id=? AND status='PENDING'")){
                    s.setInt(1,id);
                    if(s.executeUpdate()<1){send(r,404,error("Pending payroll not found"));return;}
                }
                send(r,200,Map.of("message","Payroll marked paid"));return;
            }
            send(r,404,error("Unknown endpoint"));
        } catch(IllegalArgumentException ex){send(r,400,error(ex.getMessage()));}
        catch(Exception ex){getServletContext().log("PATCH failed",ex);send(r,500,error("Update failed"));}
    }
}

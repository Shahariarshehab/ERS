package com.emergency;

import com.emergency.security.PasswordHasher;
import java.sql.SQLException;
import java.util.List;
import static com.emergency.Database.check;

final class Accounts {
    static final String PUBLIC = "PUBLIC_USER", OPERATOR = "CALL_OPERATOR";
    static final String CREW = "AMBULANCE_PERSONNEL", ADMIN = "ADMIN";
    static final List<String> ROLES = List.of(PUBLIC, OPERATOR, CREW, ADMIN);
    private final Database db;
    private long id;
    private String role;
    private String name;

    Accounts(Database db) { this.db = db; }

    long id() { return id; }
    String name() { return name; }
    String role() { return role; }
    boolean is(String value) { return value.equals(role); }

    void login(String identifier, String password) throws SQLException {
        logout();
        var matches = db.rows("""
                SELECT u.*, r.role_name FROM users u JOIN roles r USING(role_id)
                WHERE (u.email=? OR u.phone=?) AND u.account_status='ACTIVE'
                """, identifier.trim(), identifier.trim());
        check(matches.size() == 1 && ROLES.contains(matches.getFirst().text("role_name"))
                && PasswordHasher.verify(password, matches.getFirst().text("password_hash")),
                "Invalid login or inactive account.");
        var user = matches.getFirst();
        id = user.id("user_id");
        role = user.text("role_name");
        name = user.text("full_name");
    }

    void logout() {
        id = 0;
        name = role = null;
    }

    void require(String... allowed) throws SQLException {
        check(role != null && List.of(allowed).contains(role) && db.exists("""
                SELECT 1 FROM users JOIN roles USING(role_id)
                WHERE user_id=? AND role_name=? AND account_status='ACTIVE'
                """, id, role), "Access denied. Please sign in again.");
    }

    static String phone(String value) {
        check(value != null && value.matches("(\\+?88)?01[3-9][0-9]{8}"), "Enter a valid Bangladesh mobile number.");
        return value.substring(value.length() - 11);
    }

    static String required(String value, int limit) {
        check(value != null && !value.isBlank() && value.length() <= limit,
                "Please complete all required fields (maximum " + limit + " characters).");
        return value.trim();
    }

    void create(String fullName, String mobile, String email, String password,
                String type, String employee, String qualification) throws SQLException {
        check(ROLES.contains(type), "Unknown role.");
        check(password.length() >= 8 && password.length() <= 72, "Use 8 to 72 password characters.");
        check(email.isBlank() || email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"), "Invalid email.");
        String hash = PasswordHasher.hash(password);
        db.write(() -> {
            if (!PUBLIC.equals(type)) require(ADMIN);
            long roleId = db.one("SELECT role_id FROM roles WHERE role_name=?", type).id("role_id");
            String number = phone(mobile);
            check(!db.exists("SELECT 1 FROM users WHERE phone=? OR email=?", number, email),
                    "This phone or email is already registered.");
            long user = db.execute("""
                    INSERT INTO users(full_name,phone,email,password_hash,role_id) VALUES(?,?,?,?,?)
                    """, required(fullName,120), number, email.isBlank() ? null : email, hash, roleId);
            if (CREW.equals(type)) {
                db.execute("""
                        INSERT INTO ambulance_personnel(user_id,employee_code,contact_number,qualification_level)
                        VALUES(?,?,?,?)
                        """, user, required(employee,30), number, qualification);
            }
            if (PUBLIC.equals(type)) db.execute("INSERT INTO account_risk(user_id) VALUES(?)", user);
            db.audit(id == 0 ? user : id, "CREATE", "USER", user, type);
        });
    }

    void profile(String fullName, String mobile, String email, String zone, String address,
                 String landmark, String contact, String emergencyPhone) throws SQLException {
        db.write(() -> {
            require(PUBLIC);
            check(email.isBlank() || email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"), "Invalid email.");
            db.execute("UPDATE users SET full_name=?, phone=?, email=? WHERE user_id=?",
                    required(fullName,120), phone(mobile), email.isBlank() ? null : email, id);
            db.execute("""
                    INSERT INTO user_profiles(user_id,default_zone,address_line,landmark_note,
                        emergency_contact_name,emergency_contact_phone) VALUES(?,?,?,?,?,?)
                    ON DUPLICATE KEY UPDATE default_zone=VALUES(default_zone),address_line=VALUES(address_line),
                        landmark_note=VALUES(landmark_note),emergency_contact_name=VALUES(emergency_contact_name),
                        emergency_contact_phone=VALUES(emergency_contact_phone)
                    """, id, zone, address, landmark, contact, emergencyPhone.isBlank() ? null : phone(emergencyPhone));
            db.audit(id, "PROFILE", "USER", id, "Contact details updated");
        });
        name = fullName;
    }
}

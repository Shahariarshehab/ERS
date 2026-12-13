-- ============================================================================
-- Emergency Response & Ambulance Dispatch Management System (Dhaka Control Center)
-- Database Schema (MySQL 8.0+ / MariaDB 10.11+ InnoDB Compatible)
-- Database: ers_control_center
-- ============================================================================

CREATE DATABASE IF NOT EXISTS ers_control_center
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE ers_control_center;

-- ----------------------------------------------------------------------------
-- 1. roles
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS roles (
    role_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    role_name VARCHAR(40) NOT NULL,
    description VARCHAR(200) NOT NULL,
    CONSTRAINT uk_roles_role_name UNIQUE (role_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 2. users
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS users (
    user_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    phone VARCHAR(25) NOT NULL,
    email VARCHAR(160) NULL,
    password_hash VARCHAR(100) NOT NULL,
    role_id BIGINT NOT NULL,
    account_status ENUM('ACTIVE', 'SUSPENDED', 'DEACTIVATED') NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_users_phone UNIQUE (phone),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT fk_users_role FOREIGN KEY (role_id) REFERENCES roles (role_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT,
    CONSTRAINT chk_users_email_nonempty CHECK (email IS NULL OR CHAR_LENGTH(TRIM(email)) > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 3. user_profiles
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS user_profiles (
    user_id BIGINT PRIMARY KEY,
    default_zone ENUM('DHAKA_METRO', 'MIRPUR', 'SAVAR') NULL,
    address_line VARCHAR(255) NULL,
    landmark_note VARCHAR(255) NULL,
    emergency_contact_name VARCHAR(120) NULL,
    emergency_contact_phone VARCHAR(25) NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_user_profiles_user FOREIGN KEY (user_id) REFERENCES users (user_id)
        ON UPDATE RESTRICT ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 4. hospitals
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hospitals (
    hospital_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    hospital_name VARCHAR(160) NOT NULL,
    operational_zone ENUM('DHAKA_METRO', 'MIRPUR', 'SAVAR') NOT NULL,
    address VARCHAR(255) NOT NULL,
    contact_number VARCHAR(25) NOT NULL,
    hospital_type ENUM('GOVERNMENT', 'PRIVATE', 'TRAUMA_CENTER', 'CARDIAC_SPECIALTY', 'GENERAL') NOT NULL,
    active_status BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_hospitals_name UNIQUE (hospital_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 5. road_nodes (Dhaka Control Center Road Graph Vertices for Dijkstra)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS road_nodes (
    node_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    node_code VARCHAR(32) NOT NULL,
    node_name VARCHAR(120) NOT NULL,
    operational_zone ENUM('DHAKA_METRO', 'MIRPUR', 'SAVAR') NOT NULL,
    node_type ENUM('ZONE_HUB', 'INTERSECTION', 'HOSPITAL_GATE') NOT NULL,
    hospital_id BIGINT NULL,
    CONSTRAINT uk_road_nodes_code UNIQUE (node_code),
    CONSTRAINT fk_road_nodes_hospital FOREIGN KEY (hospital_id) REFERENCES hospitals (hospital_id)
        ON UPDATE RESTRICT ON DELETE SET NULL,
    CONSTRAINT chk_road_nodes_code_nonempty CHECK (CHAR_LENGTH(TRIM(node_code)) > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 6. road_edges (Directed Weighted Road Segments for Dijkstra Shortest Path)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS road_edges (
    edge_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    from_node_id BIGINT NOT NULL,
    to_node_id BIGINT NOT NULL,
    road_name VARCHAR(120) NOT NULL,
    distance_km DECIMAL(6,2) NOT NULL,
    travel_time_minutes DECIMAL(6,2) NOT NULL,
    traffic_status ENUM('CLEAR', 'MODERATE', 'CONGESTED', 'BLOCKED') NOT NULL DEFAULT 'CLEAR',
    CONSTRAINT uk_road_edge_pair UNIQUE (from_node_id, to_node_id),
    CONSTRAINT fk_road_edges_from FOREIGN KEY (from_node_id) REFERENCES road_nodes (node_id)
        ON UPDATE RESTRICT ON DELETE CASCADE,
    CONSTRAINT fk_road_edges_to FOREIGN KEY (to_node_id) REFERENCES road_nodes (node_id)
        ON UPDATE RESTRICT ON DELETE CASCADE,
    CONSTRAINT chk_road_edges_distinct CHECK (from_node_id <> to_node_id),
    CONSTRAINT chk_road_edges_positive CHECK (distance_km > 0 AND travel_time_minutes > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 7. ambulance_personnel
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS ambulance_personnel (
    personnel_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    employee_code VARCHAR(30) NOT NULL,
    contact_number VARCHAR(25) NOT NULL,
    qualification_level ENUM('BASIC_EMT', 'PARAMEDIC', 'CRITICAL_CARE') NOT NULL DEFAULT 'PARAMEDIC',
    employment_status ENUM('ACTIVE', 'ON_LEAVE', 'INACTIVE') NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_personnel_user UNIQUE (user_id),
    CONSTRAINT uk_personnel_employee_code UNIQUE (employee_code),
    CONSTRAINT fk_personnel_user FOREIGN KEY (user_id) REFERENCES users (user_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 8. ambulances
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS ambulances (
    ambulance_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    registration_number VARCHAR(30) NOT NULL,
    ambulance_type ENUM('BASIC_LIFE_SUPPORT', 'ADVANCED_LIFE_SUPPORT', 'ICU_CARDIAC', 'PATIENT_TRANSPORT') NOT NULL,
    operational_zone ENUM('DHAKA_METRO', 'MIRPUR', 'SAVAR') NOT NULL,
    operational_status ENUM('AVAILABLE', 'ASSIGNED', 'EN_ROUTE', 'AT_SCENE', 'TRANSPORTING_PATIENT', 'OUT_OF_SERVICE') NOT NULL DEFAULT 'AVAILABLE',
    assigned_personnel_id BIGINT NULL,
    base_node_id BIGINT NULL,
    notes VARCHAR(500) NULL,
    active_status BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_ambulances_reg_number UNIQUE (registration_number),
    CONSTRAINT fk_ambulances_personnel FOREIGN KEY (assigned_personnel_id) REFERENCES ambulance_personnel (personnel_id)
        ON UPDATE RESTRICT ON DELETE SET NULL,
    CONSTRAINT fk_ambulances_base_node FOREIGN KEY (base_node_id) REFERENCES road_nodes (node_id)
        ON UPDATE RESTRICT ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 9. emergency_cases
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS emergency_cases (
    case_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    case_code VARCHAR(32) NOT NULL,
    requester_user_id BIGINT NULL,
    operator_user_id BIGINT NULL,
    source_type ENUM('APP', 'PHONE') NOT NULL,
    caller_name VARCHAR(120) NOT NULL,
    caller_phone VARCHAR(25) NOT NULL,
    patient_name VARCHAR(120) NOT NULL,
    patient_age SMALLINT NULL,
    requested_for_other BOOLEAN NOT NULL DEFAULT FALSE,
    emergency_category ENUM('CARDIAC', 'TRAUMA_ACCIDENT', 'RESPIRATORY', 'STROKE_NEURO', 'MATERNITY', 'PEDIATRIC', 'BURN', 'GENERAL_MEDICAL') NOT NULL,
    condition_description VARCHAR(1000) NOT NULL,
    severity_level TINYINT NOT NULL,
    operational_zone ENUM('DHAKA_METRO', 'MIRPUR', 'SAVAR') NOT NULL,
    location VARCHAR(255) NOT NULL,
    landmark VARCHAR(255) NOT NULL,
    nearest_node_id BIGINT NULL,
    case_status ENUM('SUBMITTED', 'UNDER_REVIEW', 'AMBULANCE_ASSIGNED', 'EN_ROUTE', 'ARRIVED', 'PATIENT_PICKED_UP', 'HOSPITAL_ARRIVAL', 'COMPLETED', 'CANCELLED', 'UNAVAILABLE') NOT NULL DEFAULT 'SUBMITTED',
    destination_hospital_id BIGINT NULL,
    suspicious_flagged BOOLEAN NOT NULL DEFAULT FALSE,
    suspicious_flag_reason VARCHAR(500) NULL,
    cancellation_reason VARCHAR(500) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_cases_code UNIQUE (case_code),
    CONSTRAINT fk_cases_requester FOREIGN KEY (requester_user_id) REFERENCES users (user_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT,
    CONSTRAINT fk_cases_operator FOREIGN KEY (operator_user_id) REFERENCES users (user_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT,
    CONSTRAINT fk_cases_hospital FOREIGN KEY (destination_hospital_id) REFERENCES hospitals (hospital_id)
        ON UPDATE RESTRICT ON DELETE SET NULL,
    CONSTRAINT fk_cases_nearest_node FOREIGN KEY (nearest_node_id) REFERENCES road_nodes (node_id)
        ON UPDATE RESTRICT ON DELETE SET NULL,
    CONSTRAINT chk_cases_severity CHECK (severity_level BETWEEN 1 AND 5),
    CONSTRAINT chk_cases_age CHECK (patient_age IS NULL OR (patient_age >= 0 AND patient_age <= 130)),
    CONSTRAINT chk_cases_source_actor CHECK (
        (source_type = 'APP' AND requester_user_id IS NOT NULL)
        OR
        (source_type = 'PHONE' AND operator_user_id IS NOT NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 10. case_status_history
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS case_status_history (
    history_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    case_id BIGINT NOT NULL,
    from_status VARCHAR(40) NULL,
    to_status VARCHAR(40) NOT NULL,
    from_severity TINYINT NULL,
    to_severity TINYINT NULL,
    changed_by_user_id BIGINT NOT NULL,
    change_note VARCHAR(500) NULL,
    changed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_case_history_case FOREIGN KEY (case_id) REFERENCES emergency_cases (case_id)
        ON UPDATE RESTRICT ON DELETE CASCADE,
    CONSTRAINT fk_case_history_actor FOREIGN KEY (changed_by_user_id) REFERENCES users (user_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 11. ambulance_assignments
--     Virtual generated columns enforce at DB level that neither an ambulance
--     nor a case can have more than one active (released_at IS NULL) assignment.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS ambulance_assignments (
    assignment_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    case_id BIGINT NOT NULL,
    ambulance_id BIGINT NOT NULL,
    dispatcher_id BIGINT NOT NULL,
    personnel_id BIGINT NULL,
    destination_hospital_id BIGINT NULL,
    assigned_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    acknowledged_at TIMESTAMP NULL,
    released_at TIMESTAMP NULL,
    assignment_status ENUM(
        'ASSIGNED',
        'ACKNOWLEDGED',
        'EN_ROUTE',
        'ARRIVED',
        'PATIENT_PICKED_UP',
        'HOSPITAL_ARRIVAL',
        'COMPLETED',
        'REASSIGNED',
        'ABORTED',
        'CANCELLED'
    ) NOT NULL DEFAULT 'ASSIGNED',
    release_reason VARCHAR(500) NULL,
    active_ambulance_id BIGINT GENERATED ALWAYS AS (
        CASE WHEN released_at IS NULL THEN ambulance_id ELSE NULL END
    ) VIRTUAL,
    active_case_id BIGINT GENERATED ALWAYS AS (
        CASE WHEN released_at IS NULL THEN case_id ELSE NULL END
    ) VIRTUAL,
    CONSTRAINT uk_active_ambulance_assignment UNIQUE (active_ambulance_id),
    CONSTRAINT uk_active_case_assignment UNIQUE (active_case_id),
    CONSTRAINT fk_assign_case FOREIGN KEY (case_id) REFERENCES emergency_cases (case_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT,
    CONSTRAINT fk_assign_ambulance FOREIGN KEY (ambulance_id) REFERENCES ambulances (ambulance_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT,
    CONSTRAINT fk_assign_dispatcher FOREIGN KEY (dispatcher_id) REFERENCES users (user_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT,
    CONSTRAINT fk_assign_personnel FOREIGN KEY (personnel_id) REFERENCES ambulance_personnel (personnel_id)
        ON UPDATE RESTRICT ON DELETE SET NULL,
    CONSTRAINT fk_assign_hospital FOREIGN KEY (destination_hospital_id) REFERENCES hospitals (hospital_id)
        ON UPDATE RESTRICT ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 12. dispatch_routes (Persisted Dijkstra Shortest Path per Assignment)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS dispatch_routes (
    route_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    assignment_id BIGINT NOT NULL,
    origin_node_id BIGINT NOT NULL,
    scene_node_id BIGINT NOT NULL,
    hospital_node_id BIGINT NULL,
    total_distance_km DECIMAL(7,2) NOT NULL,
    estimated_minutes DECIMAL(7,2) NOT NULL,
    computed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_dispatch_route_assignment UNIQUE (assignment_id),
    CONSTRAINT fk_route_assignment FOREIGN KEY (assignment_id) REFERENCES ambulance_assignments (assignment_id)
        ON UPDATE RESTRICT ON DELETE CASCADE,
    CONSTRAINT fk_route_origin_node FOREIGN KEY (origin_node_id) REFERENCES road_nodes (node_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT,
    CONSTRAINT fk_route_scene_node FOREIGN KEY (scene_node_id) REFERENCES road_nodes (node_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT,
    CONSTRAINT fk_route_hospital_node FOREIGN KEY (hospital_node_id) REFERENCES road_nodes (node_id)
        ON UPDATE RESTRICT ON DELETE SET NULL,
    CONSTRAINT chk_dispatch_routes_positive CHECK (total_distance_km >= 0 AND estimated_minutes >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 13. dispatch_route_steps (1NF/2NF/3NF Atomic Ordered Route Nodes)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS dispatch_route_steps (
    route_id BIGINT NOT NULL,
    step_order SMALLINT NOT NULL,
    leg_type ENUM('TO_SCENE', 'TO_HOSPITAL') NOT NULL,
    node_id BIGINT NOT NULL,
    cumulative_distance_km DECIMAL(7,2) NOT NULL,
    cumulative_minutes DECIMAL(7,2) NOT NULL,
    PRIMARY KEY (route_id, step_order),
    CONSTRAINT fk_route_steps_route FOREIGN KEY (route_id) REFERENCES dispatch_routes (route_id)
        ON UPDATE RESTRICT ON DELETE CASCADE,
    CONSTRAINT fk_route_steps_node FOREIGN KEY (node_id) REFERENCES road_nodes (node_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT,
    CONSTRAINT chk_route_steps_nonnegative CHECK (
        step_order >= 1 AND cumulative_distance_km >= 0 AND cumulative_minutes >= 0
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 14. assignment_status_history
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS assignment_status_history (
    history_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    assignment_id BIGINT NOT NULL,
    from_status VARCHAR(40) NULL,
    to_status VARCHAR(40) NOT NULL,
    changed_by_user_id BIGINT NOT NULL,
    notes VARCHAR(500) NULL,
    changed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_assign_history_assignment FOREIGN KEY (assignment_id) REFERENCES ambulance_assignments (assignment_id)
        ON UPDATE RESTRICT ON DELETE CASCADE,
    CONSTRAINT fk_assign_history_actor FOREIGN KEY (changed_by_user_id) REFERENCES users (user_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 15. account_risk
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS account_risk (
    user_id BIGINT PRIMARY KEY,
    risk_level ENUM('GREEN', 'YELLOW', 'RED', 'SUSPENDED') NOT NULL DEFAULT 'GREEN',
    confirmed_misuse_count INT NOT NULL DEFAULT 0,
    review_status ENUM('NONE', 'PENDING_REVIEW', 'UNDER_INVESTIGATION', 'RESOLVED') NOT NULL DEFAULT 'NONE',
    last_reviewed_by BIGINT NULL,
    restriction_reason VARCHAR(500) NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT chk_account_risk_count CHECK (confirmed_misuse_count >= 0),
    CONSTRAINT fk_account_risk_user FOREIGN KEY (user_id) REFERENCES users (user_id)
        ON UPDATE RESTRICT ON DELETE CASCADE,
    CONSTRAINT fk_account_risk_reviewer FOREIGN KEY (last_reviewed_by) REFERENCES users (user_id)
        ON UPDATE RESTRICT ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 16. misuse_records
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS misuse_records (
    misuse_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    case_id BIGINT NULL,
    reported_by_user_id BIGINT NULL,
    reason VARCHAR(255) NOT NULL,
    evidence_notes TEXT NOT NULL,
    reviewed_by BIGINT NULL,
    decision ENUM('PENDING', 'CONFIRMED_MISUSE', 'UNCONFIRMED', 'CLEARED', 'SUSPEND_APP') NOT NULL DEFAULT 'PENDING',
    review_date TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_misuse_user FOREIGN KEY (user_id) REFERENCES users (user_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT,
    CONSTRAINT fk_misuse_case FOREIGN KEY (case_id) REFERENCES emergency_cases (case_id)
        ON UPDATE RESTRICT ON DELETE SET NULL,
    CONSTRAINT fk_misuse_reporter FOREIGN KEY (reported_by_user_id) REFERENCES users (user_id)
        ON UPDATE RESTRICT ON DELETE SET NULL,
    CONSTRAINT fk_misuse_reviewer FOREIGN KEY (reviewed_by) REFERENCES users (user_id)
        ON UPDATE RESTRICT ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 17. audit_logs
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS audit_logs (
    audit_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    actor_user_id BIGINT NULL,
    action_type VARCHAR(60) NOT NULL,
    entity_type VARCHAR(60) NOT NULL,
    entity_id BIGINT NULL,
    old_value VARCHAR(1000) NULL,
    new_value VARCHAR(1000) NULL,
    details VARCHAR(1000) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_audit_actor FOREIGN KEY (actor_user_id) REFERENCES users (user_id)
        ON UPDATE RESTRICT ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 18. user_preferences (Per-User UI Theme & Shell Preferences)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS user_preferences (
    user_id BIGINT PRIMARY KEY,
    theme_name ENUM('SOFT_TEAL', 'DEEP_OCEAN', 'SAGE_MIST') NOT NULL DEFAULT 'SOFT_TEAL',
    sidebar_collapsed BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_user_prefs_user FOREIGN KEY (user_id) REFERENCES users (user_id)
        ON UPDATE RESTRICT ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

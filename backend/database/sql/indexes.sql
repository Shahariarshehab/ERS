-- ============================================================================
-- Emergency Response & Ambulance Dispatch Management System
-- Secondary Performance Indexes (MySQL 8.0+ / MariaDB 10.11+ Compatible)
-- ============================================================================

USE ers_control_center;

-- Users & roles lookup
CREATE INDEX idx_users_role_status ON users (role_id, account_status);

-- Hospitals filtering by zone and active status
CREATE INDEX idx_hospitals_zone_active ON hospitals (operational_zone, active_status);

-- Road graph lookups & shortest-path loading
CREATE INDEX idx_road_nodes_zone_type ON road_nodes (operational_zone, node_type);
CREATE INDEX idx_road_nodes_hospital ON road_nodes (hospital_id);
CREATE INDEX idx_road_edges_from ON road_edges (from_node_id, traffic_status);
CREATE INDEX idx_road_edges_to ON road_edges (to_node_id, traffic_status);

-- Ambulance fleet availability and zone matching
CREATE INDEX idx_ambulances_status_zone_active ON ambulances (operational_status, operational_zone, active_status);
CREATE INDEX idx_ambulances_personnel ON ambulances (assigned_personnel_id);
CREATE INDEX idx_ambulances_base_node ON ambulances (base_node_id);

-- Shared emergency queue ordering (severity DESC, created_at ASC) & lookups
CREATE INDEX idx_cases_queue_priority ON emergency_cases (case_status, severity_level, created_at);
CREATE INDEX idx_cases_requester ON emergency_cases (requester_user_id, created_at);
CREATE INDEX idx_cases_operator ON emergency_cases (operator_user_id, created_at);
CREATE INDEX idx_cases_caller_phone_created ON emergency_cases (caller_phone, created_at);
CREATE INDEX idx_cases_zone_status ON emergency_cases (operational_zone, case_status);
CREATE INDEX idx_cases_nearest_node ON emergency_cases (nearest_node_id);

-- Case history timeline
CREATE INDEX idx_case_history_case_time ON case_status_history (case_id, changed_at);

-- Assignments & active dispatch queries
CREATE INDEX idx_assign_case_status ON ambulance_assignments (case_id, assignment_status);
CREATE INDEX idx_assign_ambulance_released ON ambulance_assignments (ambulance_id, released_at);
CREATE INDEX idx_assign_personnel_released ON ambulance_assignments (personnel_id, released_at);
CREATE INDEX idx_assign_status_history_time ON assignment_status_history (assignment_id, changed_at);
CREATE INDEX idx_route_steps_node ON dispatch_route_steps (node_id);

-- Account risk, misuse investigation & audit queries
CREATE INDEX idx_account_risk_level_review ON account_risk (risk_level, review_status);
CREATE INDEX idx_misuse_user_decision_date ON misuse_records (user_id, decision, review_date);
CREATE INDEX idx_misuse_case ON misuse_records (case_id);
CREATE INDEX idx_audit_entity_time ON audit_logs (entity_type, entity_id, created_at);
CREATE INDEX idx_audit_actor_time ON audit_logs (actor_user_id, created_at);

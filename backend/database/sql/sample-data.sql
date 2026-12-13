-- Classroom logins share the demo password bubt1234. SYSTEM-AUTO cannot sign in.
USE ers_control_center;

-- 1. Roles
INSERT INTO roles (role_id, role_name, description) VALUES
(1, 'PUBLIC_USER', 'Registered citizen able to submit and track app ambulance requests'),
(2, 'CALL_OPERATOR', 'Hotline operator registering telephone emergency cases'),
(4, 'AMBULANCE_PERSONNEL', 'Combined ambulance driver and paramedic operational crew'),
(5, 'ADMIN', 'System administrator managing accounts, fleet, hospitals and risk investigations')
ON DUPLICATE KEY UPDATE description = VALUES(description);

INSERT INTO users (user_id,full_name,phone,email,password_hash,role_id,account_status) VALUES
(1, 'Shaharia', '01700000001', 'shaharia@gmail.com', '$2a$12$GUyqR4JMCTn5bQcVbYd8se5zVIGL.YQqVKwuOHobPi3i8F6gNxAFK', 5, 'ACTIVE'),
(2, 'Inteshar', '01700000002', 'inteshar@gmail.com', '$2a$12$GUyqR4JMCTn5bQcVbYd8se5zVIGL.YQqVKwuOHobPi3i8F6gNxAFK', 1, 'ACTIVE'),
(4, 'Biplob', '01700000004', 'biplob@gmail.com', '$2a$12$GUyqR4JMCTn5bQcVbYd8se5zVIGL.YQqVKwuOHobPi3i8F6gNxAFK', 2, 'ACTIVE'),
(21, 'User 1', '01700000021', 'user1@gmail.com', '$2a$12$GUyqR4JMCTn5bQcVbYd8se5zVIGL.YQqVKwuOHobPi3i8F6gNxAFK', 1, 'ACTIVE'),
(22, 'User 2', '01700000022', 'user2@gmail.com', '$2a$12$GUyqR4JMCTn5bQcVbYd8se5zVIGL.YQqVKwuOHobPi3i8F6gNxAFK', 1, 'ACTIVE'),
(23, 'User 3', '01700000023', 'user3@gmail.com', '$2a$12$GUyqR4JMCTn5bQcVbYd8se5zVIGL.YQqVKwuOHobPi3i8F6gNxAFK', 1, 'ACTIVE'),
(24, 'User 4', '01700000024', 'user4@gmail.com', '$2a$12$GUyqR4JMCTn5bQcVbYd8se5zVIGL.YQqVKwuOHobPi3i8F6gNxAFK', 1, 'ACTIVE'),
(25, 'User 5', '01700000025', 'user5@gmail.com', '$2a$12$GUyqR4JMCTn5bQcVbYd8se5zVIGL.YQqVKwuOHobPi3i8F6gNxAFK', 1, 'ACTIVE'),
(31, 'Operator 1', '01700000031', 'operator1@gmail.com', '$2a$12$GUyqR4JMCTn5bQcVbYd8se5zVIGL.YQqVKwuOHobPi3i8F6gNxAFK', 2, 'ACTIVE'),
(32, 'Operator 2', '01700000032', 'operator2@gmail.com', '$2a$12$GUyqR4JMCTn5bQcVbYd8se5zVIGL.YQqVKwuOHobPi3i8F6gNxAFK', 2, 'ACTIVE'),
(33, 'Operator 3', '01700000033', 'operator3@gmail.com', '$2a$12$GUyqR4JMCTn5bQcVbYd8se5zVIGL.YQqVKwuOHobPi3i8F6gNxAFK', 2, 'ACTIVE'),
(34, 'Operator 4', '01700000034', 'operator4@gmail.com', '$2a$12$GUyqR4JMCTn5bQcVbYd8se5zVIGL.YQqVKwuOHobPi3i8F6gNxAFK', 2, 'ACTIVE'),
(35, 'Operator 5', '01700000035', 'operator5@gmail.com', '$2a$12$GUyqR4JMCTn5bQcVbYd8se5zVIGL.YQqVKwuOHobPi3i8F6gNxAFK', 2, 'ACTIVE'),
(41, 'Ambulance 1', '01700000041', 'ambulance1@gmail.com', '$2a$12$GUyqR4JMCTn5bQcVbYd8se5zVIGL.YQqVKwuOHobPi3i8F6gNxAFK', 4, 'ACTIVE'),
(42, 'Ambulance 2', '01700000042', 'ambulance2@gmail.com', '$2a$12$GUyqR4JMCTn5bQcVbYd8se5zVIGL.YQqVKwuOHobPi3i8F6gNxAFK', 4, 'ACTIVE'),
(43, 'Ambulance 3', '01700000043', 'ambulance3@gmail.com', '$2a$12$GUyqR4JMCTn5bQcVbYd8se5zVIGL.YQqVKwuOHobPi3i8F6gNxAFK', 4, 'ACTIVE'),
(44, 'Ambulance 4', '01700000044', 'ambulance4@gmail.com', '$2a$12$GUyqR4JMCTn5bQcVbYd8se5zVIGL.YQqVKwuOHobPi3i8F6gNxAFK', 4, 'ACTIVE'),
(45, 'Ambulance 5', '01700000045', 'ambulance5@gmail.com', '$2a$12$GUyqR4JMCTn5bQcVbYd8se5zVIGL.YQqVKwuOHobPi3i8F6gNxAFK', 4, 'ACTIVE'),
(14, 'Automatic assignment', 'SYSTEM-AUTO', NULL, '!', 1, 'DEACTIVATED');

INSERT INTO account_risk (user_id) VALUES
(2),
(21),
(22),
(23),
(24),
(25);

-- 4. Hospitals
INSERT INTO hospitals (hospital_id, hospital_name, operational_zone, address, contact_number, hospital_type, active_status) VALUES
(1, 'Dhaka Medical College Hospital',         'DHAKA_METRO', 'Secretariat Rd, Shahbagh, Dhaka 1000', '01711551650', 'GOVERNMENT', TRUE),
(2, 'Square Hospital Emergency Unit',         'DHAKA_METRO', '18/F Bir Uttam Qazi Nuruzzaman Sarak, Panthapath', '01713814440', 'PRIVATE', TRUE),
(3, 'National Heart Foundation Hospital',     'MIRPUR',      'Plot 7/2, Section 2, Mirpur, Dhaka 1216', '01711580547', 'CARDIAC_SPECIALTY', TRUE),
(4, 'Shaheed Suhrawardy Medical College',     'DHAKA_METRO', 'Sher-e-Bangla Nagar, Dhaka 1207', '01711913080', 'TRAUMA_CENTER', TRUE),
(5, 'Enam Medical College & Hospital',        'SAVAR',       '9/3 Parboti Nagar, Thana Stand, Savar', '01716358146', 'GENERAL', TRUE);

INSERT INTO ambulance_personnel (personnel_id,user_id,employee_code,contact_number,qualification_level) VALUES
(1, 41, 'EMP-AMB-101', '01700000041', 'CRITICAL_CARE'),
(2, 42, 'EMP-AMB-102', '01700000042', 'PARAMEDIC'),
(3, 43, 'EMP-AMB-103', '01700000043', 'BASIC_EMT'),
(4, 44, 'EMP-AMB-104', '01700000044', 'PARAMEDIC'),
(5, 45, 'EMP-AMB-105', '01700000045', 'BASIC_EMT');

-- 6. Ambulances
INSERT INTO ambulances (ambulance_id, registration_number, ambulance_type, operational_zone, operational_status, assigned_personnel_id, notes, active_status) VALUES
(1, 'DM-AMB-01', 'ICU_CARDIAC',            'DHAKA_METRO', 'AVAILABLE',            1, 'Ventilator, defibrillator, oxygen bank', TRUE),
(2, 'DM-AMB-02', 'ADVANCED_LIFE_SUPPORT',  'DHAKA_METRO', 'AVAILABLE',             2, 'Trauma & ALS kit equipped', TRUE),
(3, 'MP-AMB-03', 'BASIC_LIFE_SUPPORT',     'MIRPUR',      'AVAILABLE',            3, 'Mirpur Sector 10 rapid response unit', TRUE),
(4, 'SV-AMB-04', 'ADVANCED_LIFE_SUPPORT',  'SAVAR',       'AVAILABLE',            4, 'Savar highway trauma standby unit', TRUE),
(5, 'DM-AMB-05', 'PATIENT_TRANSPORT',      'DHAKA_METRO', 'AVAILABLE',            5, 'Transport unit', TRUE);

-- App and phone cases. The scheduler assigns available crews at startup.
INSERT INTO emergency_cases (case_code,requester_user_id,operator_user_id,source_type,caller_name,
    caller_phone,patient_name,requested_for_other,emergency_category,condition_description,
    severity_level,operational_zone,location,landmark,created_at) VALUES
('DEMO-001',21,NULL,'APP','User 1','01700000021','User 1',0,'CARDIAC','Demo: unresponsive',5,'DHAKA_METRO','Dhanmondi 27','Hub',NOW()-INTERVAL 7 MINUTE),
('DEMO-002',NULL,31,'PHONE','Demo caller A','01800000001','Rafi',1,'RESPIRATORY','Demo: worsening',4,'DHAKA_METRO','Panthapath','Square Hospital',NOW()-INTERVAL 6 MINUTE),
('DEMO-003',22,NULL,'APP','User 2','01700000022','User 2',0,'TRAUMA_ACCIDENT','Demo: multiple people',3,'MIRPUR','Mirpur 10','Circle',NOW()-INTERVAL 5 MINUTE),
('DEMO-004',NULL,4,'PHONE','Demo caller B','01800000002','Maya',1,'STROKE_NEURO','Demo: unresponsive',5,'SAVAR','Savar Thana Stand','Enam Medical',NOW()-INTERVAL 4 MINUTE),
('DEMO-005',23,NULL,'APP','User 3','01700000023','User 3',0,'BURN','Demo: worsening',3,'DHAKA_METRO','Motijheel','Shapla Chattar',NOW()-INTERVAL 3 MINUTE),
('DEMO-006',NULL,32,'PHONE','Demo caller C','01800000003','Arif',1,'GENERAL_MEDICAL','Demo: assistance requested',1,'MIRPUR','Pallabi','Metro',NOW()-INTERVAL 2 MINUTE),
('DEMO-007',24,NULL,'APP','User 4','01700000024','User 4',0,'PEDIATRIC','Demo: assistance requested',2,'SAVAR','Hemayetpur','Bus stand',NOW()-INTERVAL 1 MINUTE);

INSERT INTO case_status_history (case_id,to_status,to_severity,changed_by_user_id,change_note,changed_at)
SELECT case_id,'SUBMITTED',severity_level,COALESCE(requester_user_id,operator_user_id),'Demo request',created_at
FROM emergency_cases WHERE case_code LIKE 'DEMO-%';

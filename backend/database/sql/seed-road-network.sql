-- ============================================================================
-- Emergency Response & Ambulance Dispatch Management System
-- Idempotent Road Network Seed for Dijkstra Shortest Path Routing
-- Executed both on fresh DB bootstrap and automatic schema upgrade.
-- ============================================================================

USE ers_control_center;

-- 1. Road Graph Nodes across Dhaka Metro, Mirpur, and Savar
INSERT IGNORE INTO road_nodes (node_id, node_code, node_name, operational_zone, node_type, hospital_id) VALUES
(1,  'DM-HUB',         'Dhanmondi 27 Hub',                     'DHAKA_METRO', 'ZONE_HUB',      NULL),
(2,  'DM-SHAHBAGH',    'Shahbagh / DMCH Gate',                 'DHAKA_METRO', 'HOSPITAL_GATE', 1),
(3,  'DM-PANTHAPATH',  'Panthapath / Square Hospital',         'DHAKA_METRO', 'HOSPITAL_GATE', 2),
(4,  'DM-SHEREBANGLA', 'Sher-e-Bangla Nagar / Suhrawardy',     'DHAKA_METRO', 'HOSPITAL_GATE', 4),
(5,  'DM-KALABAGAN',   'Kalabagan / Green Road',               'DHAKA_METRO', 'INTERSECTION',  NULL),
(6,  'DM-MOTIJHEEL',   'Motijheel Shapla Chattar',             'DHAKA_METRO', 'INTERSECTION',  NULL),
(7,  'DM-MOHAKHALI',   'Mohakhali Crossing',                   'DHAKA_METRO', 'INTERSECTION',  NULL),
(8,  'MP-HUB',         'Mirpur 10 Circle Hub',                 'MIRPUR',      'ZONE_HUB',      NULL),
(9,  'MP-NHF',         'Mirpur Sec 2 / Heart Foundation',      'MIRPUR',      'HOSPITAL_GATE', 3),
(10, 'MP-PALLABI',     'Mirpur 12 Pallabi Metro',              'MIRPUR',      'INTERSECTION',  NULL),
(11, 'DM-SHYAMOLI',    'Shyamoli Square',                      'DHAKA_METRO', 'INTERSECTION',  NULL),
(12, 'SV-GABTOLI',     'Gabtoli / Aminbazar Bridge',           'SAVAR',       'INTERSECTION',  NULL),
(13, 'SV-HEMAYETPUR',  'Hemayetpur Highway Stand',             'SAVAR',       'INTERSECTION',  NULL),
(14, 'SV-HUB',         'Savar Thana Stand / Enam Medical',     'SAVAR',       'HOSPITAL_GATE', 5);

-- 2. Bidirectional Directed Weighted Road Edges (2NF composite key uk_road_edge_pair)
INSERT IGNORE INTO road_edges (from_node_id, to_node_id, road_name, distance_km, travel_time_minutes, traffic_status) VALUES
-- Dhanmondi <-> Kalabagan <-> Panthapath <-> Shahbagh
(1,  5,  'Mirpur Road South',          1.60, 4.00,  'CLEAR'),
(5,  1,  'Mirpur Road South',          1.60, 4.00,  'CLEAR'),
(1,  2,  'Satmasjid-Nilkhet Link',     3.80, 10.50, 'MODERATE'),
(2,  1,  'Satmasjid-Nilkhet Link',     3.80, 10.50, 'MODERATE'),
(1,  4,  'Manik Mia Avenue',           2.30, 5.50,  'CLEAR'),
(4,  1,  'Manik Mia Avenue',           2.30, 5.50,  'CLEAR'),
(5,  3,  'Green Road - Panthapath',    1.20, 3.50,  'CLEAR'),
(3,  5,  'Green Road - Panthapath',    1.20, 3.50,  'CLEAR'),
(5,  2,  'Elephant Road Corridor',     2.50, 6.00,  'CLEAR'),
(2,  5,  'Elephant Road Corridor',     2.50, 6.00,  'CLEAR'),
(3,  2,  'Kazi Nazrul Islam Ave',      2.40, 6.50,  'CLEAR'),
(2,  3,  'Kazi Nazrul Islam Ave',      2.40, 6.50,  'CLEAR'),
(3,  4,  'Farmgate - Khamarbari Link', 3.10, 8.50,  'MODERATE'),
(4,  3,  'Farmgate - Khamarbari Link', 3.10, 8.50,  'MODERATE'),
(2,  6,  'Paltan - Motijheel Road',    3.60, 10.00, 'MODERATE'),
(6,  2,  'Paltan - Motijheel Road',    3.60, 10.00, 'MODERATE'),
(3,  7,  'Tejgaon Industrial Link',    4.80, 13.00, 'MODERATE'),
(7,  3,  'Tejgaon Industrial Link',    4.80, 13.00, 'MODERATE'),
(6,  7,  'Moghbazar Flyover Corridor', 6.20, 14.00, 'CLEAR'),
(7,  6,  'Moghbazar Flyover Corridor', 6.20, 14.00, 'CLEAR'),

-- Sher-e-Bangla Nagar <-> Shyamoli <-> Mirpur
(4,  11, 'Mirpur Road Central',        2.10, 5.00,  'CLEAR'),
(11, 4,  'Mirpur Road Central',        2.10, 5.00,  'CLEAR'),
(11, 8,  'Begum Rokeya Sarani South',  4.50, 11.50, 'MODERATE'),
(8,  11, 'Begum Rokeya Sarani South',  4.50, 11.50, 'MODERATE'),
(11, 9,  'Technical - Zoo Road Link',  3.90, 9.00,  'CLEAR'),
(9,  11, 'Technical - Zoo Road Link',  3.90, 9.00,  'CLEAR'),
(8,  9,  'Mirpur Sec 2 Connector',     1.80, 4.50,  'CLEAR'),
(9,  8,  'Mirpur Sec 2 Connector',     1.80, 4.50,  'CLEAR'),
(8,  10, 'Begum Rokeya Sarani North',  3.40, 8.00,  'CLEAR'),
(10, 8,  'Begum Rokeya Sarani North',  3.40, 8.00,  'CLEAR'),
(7,  8,  'Kafrul - Mirpur 14 Link',    5.50, 14.00, 'MODERATE'),
(8,  7,  'Kafrul - Mirpur 14 Link',    5.50, 14.00, 'MODERATE'),

-- Shyamoli / Mirpur <-> Gabtoli <-> Hemayetpur <-> Savar
(11, 12, 'Gabtoli Approach Road',      3.80, 10.00, 'CONGESTED'),
(12, 11, 'Gabtoli Approach Road',      3.80, 10.00, 'CONGESTED'),
(9,  12, 'Mazar Road Link',            3.20, 7.50,  'CLEAR'),
(12, 9,  'Mazar Road Link',            3.20, 7.50,  'CLEAR'),
(12, 13, 'Dhaka-Aricha Highway East',  6.50, 13.00, 'MODERATE'),
(13, 12, 'Dhaka-Aricha Highway East',  6.50, 13.00, 'MODERATE'),
(13, 14, 'Dhaka-Aricha Highway West',  4.20, 7.50,  'CLEAR'),
(14, 13, 'Dhaka-Aricha Highway West',  4.20, 7.50,  'CLEAR');

-- 3. Map Seeded Ambulances and Cases to Base/Nearest Graph Nodes
UPDATE ambulances SET base_node_id = 1  WHERE ambulance_id = 1 AND base_node_id IS NULL;
UPDATE ambulances SET base_node_id = 3  WHERE ambulance_id = 2 AND base_node_id IS NULL;
UPDATE ambulances SET base_node_id = 8  WHERE ambulance_id = 3 AND base_node_id IS NULL;
UPDATE ambulances SET base_node_id = 14 WHERE ambulance_id = 4 AND base_node_id IS NULL;
UPDATE ambulances SET base_node_id = 6  WHERE ambulance_id = 5 AND base_node_id IS NULL;

UPDATE emergency_cases SET nearest_node_id = CASE case_code
    WHEN 'DEMO-001' THEN 1 WHEN 'DEMO-002' THEN 3 WHEN 'DEMO-003' THEN 8
    WHEN 'DEMO-004' THEN 14 WHEN 'DEMO-005' THEN 6 WHEN 'DEMO-006' THEN 10 WHEN 'DEMO-007' THEN 13
    ELSE nearest_node_id END
WHERE case_code LIKE 'DEMO-%' AND nearest_node_id IS NULL;

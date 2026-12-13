package com.emergency;

import java.sql.SQLException;
import java.util.*;

final class Routes {
    record Road(long to, double minutes, double km) {}
    record Stop(long node, double minutes, double km, Stop previous) {}
    private final Map<Long, List<Road>> roads = new HashMap<>();

    Routes(Database db) throws SQLException {
        for (var edge : db.rows("SELECT * FROM road_edges WHERE traffic_status <> 'BLOCKED' ORDER BY edge_id")) {
            double factor = switch (edge.text("traffic_status")) {
                case "MODERATE" -> 1.35;
                case "CONGESTED" -> 1.85;
                default -> 1;
            };
            var road = new Road(edge.id("to_node_id"), factor * edge.number("travel_time_minutes"),
                    edge.number("distance_km"));
            roads.computeIfAbsent(edge.id("from_node_id"), key -> new ArrayList<>()).add(road);
        }
    }

    // Dijkstra visits the quickest remaining stop first. A stop remembers how we got there.
    static final Comparator<Stop> FASTEST = Comparator.comparingDouble(Stop::minutes)
            .thenComparingDouble(Stop::km);

    Stop shortest(long from, long to) {
        var queue = new PriorityQueue<>(FASTEST);
        var visited = new HashSet<Long>();
        queue.add(new Stop(from, 0, 0, null));
        while (!queue.isEmpty()) {
            Stop current = queue.remove();
            if (!visited.add(current.node())) continue;
            if (current.node() == to) return current;
            for (Road road : roads.getOrDefault(current.node(), List.of())) {
                queue.add(new Stop(road.to(), current.minutes() + road.minutes(),
                        current.km() + road.km(), current));
            }
        }
        return null;
    }

    void save(Database db, long assignment, long origin, Stop scene, Stop hospital) throws SQLException {
        double km = scene.km() + (hospital == null ? 0 : hospital.km());
        double minutes = scene.minutes() + (hospital == null ? 0 : hospital.minutes());
        long route = db.execute("""
                INSERT INTO dispatch_routes(assignment_id,origin_node_id,scene_node_id,hospital_node_id,
                    total_distance_km,estimated_minutes) VALUES(?,?,?,?,?,?)
                """, assignment, origin, scene.node(), hospital == null ? null : hospital.node(), km, minutes);
        int order = 0;
        for (Stop end : new Stop[]{scene, hospital}) {
            var steps = new ArrayDeque<Stop>();
            for (Stop step = end; step != null; step = step.previous()) steps.push(step);
            for (Stop step : steps) {
                boolean second = end == hospital;
                db.execute("""
                        INSERT INTO dispatch_route_steps(route_id,step_order,leg_type,node_id,
                            cumulative_distance_km,cumulative_minutes) VALUES(?,?,?,?,?,?)
                        """, route, ++order, second ? "TO_HOSPITAL" : "TO_SCENE", step.node(),
                        step.km() + (second ? scene.km() : 0), step.minutes() + (second ? scene.minutes() : 0));
            }
        }
    }
}

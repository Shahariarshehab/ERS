package com.emergency;

import com.emergency.Database.Row;
import javafx.geometry.Point2D;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Tooltip;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import java.sql.SQLException;
import java.util.*;

// Schematic layout of the 14 sample junctions, not GPS coordinates.
final class RoadMap extends Canvas {
    private static final Map<String,Point2D> POINTS = Map.ofEntries(
            Map.entry("SV-HUB",new Point2D(46,80)),
            Map.entry("SV-HEMAYETPUR",new Point2D(132,137)),
            Map.entry("SV-GABTOLI",new Point2D(219,169)),
            Map.entry("MP-PALLABI",new Point2D(333,42)),
            Map.entry("MP-NHF",new Point2D(238,89)),
            Map.entry("MP-HUB",new Point2D(382,89)),
            Map.entry("DM-SHYAMOLI",new Point2D(298,190)),
            Map.entry("DM-SHEREBANGLA",new Point2D(406,155)),
            Map.entry("DM-MOHAKHALI",new Point2D(534,99)),
            Map.entry("DM-HUB",new Point2D(309,286)),
            Map.entry("DM-KALABAGAN",new Point2D(396,231)),
            Map.entry("DM-PANTHAPATH",new Point2D(504,193)),
            Map.entry("DM-SHAHBAGH",new Point2D(472,288)),
            Map.entry("DM-MOTIJHEEL",new Point2D(593,262)));

    private final GraphicsContext pen = getGraphicsContext2D();

    RoadMap(Database db, List<Row> steps) throws SQLException {
        super(660,330);
        pen.setFill(Color.web("#12293a"));
        pen.fillRoundRect(0,0,660,330,20,20);
        Map<Long,Point2D> nodes = new HashMap<>();
        for (var node : db.rows("SELECT node_id,node_code FROM road_nodes")) {
            nodes.put(node.id("node_id"),POINTS.get(node.text("node_code")));
        }
        for (var road : db.rows("SELECT * FROM road_edges")) {
            var a = nodes.get(road.id("from_node_id"));
            var b = nodes.get(road.id("to_node_id"));
            if (a == null || b == null) continue;
            String color = switch (road.text("traffic_status")) {
                case "BLOCKED" -> "#ff7575";
                case "CONGESTED" -> "#dc955d";
                case "MODERATE" -> "#978869";
                default -> "#456071";
            };
            line(a,b,color,2);
        }
        Point2D previous = null;
        for (var step : steps) {
            Point2D point = nodes.get(step.id("node_id"));
            if (point != null && previous != null) {
                line(previous,point,step.text("leg").equals("TO_SCENE") ? "#51e0ce" : "#99baff",5);
            }
            previous = point;
        }
        pen.setFont(Font.font("Segoe UI",11));
        for (var entry : POINTS.entrySet()) {
            Point2D point = entry.getValue();
            pen.setFill(Color.web("#e1f1fb"));
            pen.fillOval(point.getX()-4,point.getY()-4,8,8);
            String name = switch (entry.getKey()) {
                case "SV-HUB" -> "SAVAR";
                case "MP-HUB" -> "MIRPUR";
                case "DM-HUB" -> "DHANMONDI";
                default -> entry.getKey().substring(3);
            };
            pen.fillText(name,point.getX()-name.length()*3,point.getY()-10);
        }
        Tooltip.install(this,new Tooltip("Illustrative network • see the table for directed road details"));
    }

    private void line(Point2D a, Point2D b, String color, int width) {
        pen.setStroke(Color.web(color));
        pen.setLineWidth(width);
        pen.strokeLine(a.getX(),a.getY(),b.getX(),b.getY());
    }
}

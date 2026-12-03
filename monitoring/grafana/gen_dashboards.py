"""Generates Grafana dashboards for the real-estate microservices."""
import json
import sys
from pathlib import Path

OUT = Path(sys.argv[1])
DS = {"type": "prometheus", "uid": "prometheus"}
SEL = 'application=~"$application"'


def variable():
    return {
        "name": "application",
        "label": "Service",
        "type": "query",
        "datasource": DS,
        "query": {"query": "label_values(jvm_info, application)", "refId": "app"},
        "definition": "label_values(jvm_info, application)",
        "refresh": 2,
        "multi": True,
        "includeAll": True,
        "current": {"selected": True, "text": ["All"], "value": ["$__all"]},
        "sort": 1,
    }


class Board:
    def __init__(self, uid, title, tags):
        self.uid, self.title, self.tags = uid, title, tags
        self.panels, self.y, self.next_id = [], 0, 1

    def _add(self, panel, w, h, x):
        panel["id"] = self.next_id
        self.next_id += 1
        panel["gridPos"] = {"x": x, "y": self.y, "w": w, "h": h}
        panel["datasource"] = DS
        self.panels.append(panel)

    def row(self, title):
        self._add({"type": "row", "title": title, "collapsed": False, "panels": []}, 24, 1, 0)
        self.y += 1

    def line(self, cells, h=8):
        x = 0
        for w, panel in cells:
            self._add(panel, w, h, x)
            x += w
        self.y += h

    def json(self):
        return {
            "uid": self.uid,
            "title": self.title,
            "tags": self.tags,
            "timezone": "browser",
            "schemaVersion": 41,
            "version": 1,
            "editable": False,
            "graphTooltip": 1,
            "refresh": "10s",
            "time": {"from": "now-1h", "to": "now"},
            "templating": {"list": [variable()]},
            "links": [{"type": "dashboards", "tags": ["real-estate"], "asDropdown": False,
                       "includeVars": True, "keepTime": True, "title": "Dashboards"}],
            "panels": self.panels,
        }


def targets(*exprs):
    return [{"refId": chr(65 + i), "expr": e, "legendFormat": l, "datasource": DS}
            for i, (e, l) in enumerate(exprs)]


def ts(title, unit, *exprs, stack=False, desc=None, min0=True):
    custom = {"lineWidth": 2, "fillOpacity": 15 if stack else 8, "showPoints": "never",
              "spanNulls": True, "stacking": {"mode": "normal" if stack else "none"}}
    defaults = {"unit": unit, "custom": custom}
    if min0:
        defaults["min"] = 0
    p = {"type": "timeseries", "title": title, "targets": targets(*exprs),
         "fieldConfig": {"defaults": defaults, "overrides": []},
         "options": {"legend": {"displayMode": "table", "placement": "bottom",
                                "calcs": ["lastNotNull", "max"]},
                     "tooltip": {"mode": "multi", "sort": "desc"}}}
    if desc:
        p["description"] = desc
    return p


def stat(title, unit, expr, legend, thresholds=None, mappings=None, desc=None, decimals=None):
    steps = thresholds or [{"color": "green", "value": None}]
    defaults = {"unit": unit, "thresholds": {"mode": "absolute", "steps": steps},
                "mappings": mappings or []}
    if decimals is not None:
        defaults["decimals"] = decimals
    p = {"type": "stat", "title": title, "targets": targets((expr, legend)),
         "fieldConfig": {"defaults": defaults, "overrides": []},
         "options": {"colorMode": "background", "graphMode": "none", "textMode": "value_and_name",
                     "justifyMode": "center", "orientation": "vertical",
                     "reduceOptions": {"calcs": ["lastNotNull"], "fields": "", "values": False}}}
    if desc:
        p["description"] = desc
    return p


def table(title, expr, unit, desc=None):
    return {"type": "table", "title": title, "description": desc or "",
            "targets": [{"refId": "A", "expr": expr, "format": "table", "instant": True, "datasource": DS}],
            "fieldConfig": {"defaults": {"unit": unit}, "overrides": [
                {"matcher": {"id": "byName", "options": "Value"},
                 "properties": [{"id": "displayName", "value": "value"},
                                {"id": "custom.cellOptions", "value": {"type": "color-background"}},
                                {"id": "thresholds", "value": {"mode": "absolute", "steps": [
                                    {"color": "transparent", "value": None}, {"color": "orange", "value": 0.01}]}}]}]},
            "transformations": [{"id": "organize", "options": {
                "excludeByName": {"Time": True, "__name__": True, "instance": True, "job": True},
                "indexByName": {"application": 0, "method": 1, "uri": 2, "status": 3, "Value": 4}}}],
            "options": {"showHeader": True, "sortBy": [{"displayName": "value", "desc": True}]}}


RED_YELLOW_GREEN = [{"color": "green", "value": None}, {"color": "orange", "value": 0.01},
                    {"color": "red", "value": 0.05}]
HTTP = f'http_server_requests_seconds{{{SEL}, uri!~"/actuator.*"}}'.replace("seconds{", "seconds_{}{")


def http(metric):
    return f'http_server_requests_seconds_{metric}{{{SEL}, uri!~"/actuator.*"}}'


# ---------------------------------------------------------------- overview
o = Board("re-overview", "Services overview", ["real-estate"])
o.row("Health")
o.line([
    (6, stat("Up", "none", f'up{{job="real-estate"}} * on(instance) group_left(application) '
                          f'max by (instance, application) (jvm_info{{{SEL}}})', "{{application}}",
             thresholds=[{"color": "red", "value": None}, {"color": "green", "value": 1}],
             mappings=[{"type": "value", "options": {"0": {"text": "DOWN"}, "1": {"text": "UP"}}}],
             desc="Prometheus scrape status. DOWN = service not reachable (crash loop, 502)")),
    (6, stat("Uptime", "s", f'process_uptime_seconds{{{SEL}}}', "{{application}}",
             thresholds=[{"color": "orange", "value": None}, {"color": "green", "value": 300}],
             desc="Small value that keeps resetting = restart loop")),
    (6, stat("Error rate (5xx)", "percentunit",
             f'(sum by (application) (rate({http("count")[:-1]}, status=~"5.."}}[$__rate_interval])) '
             f'or 0 * sum by (application) (rate({http("count")}[$__rate_interval]))) '
             f'/ clamp_min(sum by (application) (rate({http("count")}[$__rate_interval])), 1e-9)',
             "{{application}}", thresholds=RED_YELLOW_GREEN, decimals=2)),
    (6, stat("ERROR log lines / 5m", "short",
             f'sum by (application) (increase(logback_events_total{{{SEL}, level="error"}}[5m]))',
             "{{application}}", thresholds=[{"color": "green", "value": None}, {"color": "red", "value": 1}])),
], h=5)

o.row("HTTP")
o.line([
    (12, ts("Requests / s", "reqps",
            (f'sum by (application) (rate({http("count")}[$__rate_interval]))', "{{application}}"), stack=True)),
    (12, ts("Responses by status", "reqps",
            (f'sum by (application, status) (rate({http("count")}[$__rate_interval]))',
             "{{application}} {{status}}"))),
])
o.line([
    (12, ts("Avg latency", "s",
            (f'sum by (application) (rate({http("sum")}[$__rate_interval])) '
             f'/ sum by (application) (rate({http("count")}[$__rate_interval]))', "{{application}}"))),
    (12, ts("Max latency", "s",
            (f'max by (application) ({http("max")})', "{{application}}"),
            desc="Slowest request within the last ~2 minutes (Micrometer max window)")),
])
o.line([
    (12, table("Top endpoints by request rate",
               f'topk(15, sum by (application, method, uri) (rate({http("count")}[5m])))', "reqps")),
    (12, table("Endpoints with errors (4xx/5xx)",
               f'sum by (application, method, uri, status) (rate({http("count")[:-1]}, status=~"[45].."}}[5m])) > 0',
               "reqps", desc="Rate over the last 5 minutes")),
], h=9)

o.row("Logs")
o.line([
    (24, ts("Log events by level", "short",
            (f'sum by (application, level) (increase(logback_events_total{{{SEL}, level=~"error|warn"}}[$__rate_interval]))',
             "{{application}} {{level}}"),
            desc="Use `docker-compose logs -f <service>` for the actual messages")),
], h=7)

# ---------------------------------------------------------------- JVM
j = Board("re-jvm", "JVM", ["real-estate"])
j.row("Memory")
j.line([
    (12, ts("Heap used", "bytes",
            (f'sum by (application) (jvm_memory_used_bytes{{{SEL}, area="heap"}})', "{{application}} used"),
            (f'sum by (application) (jvm_memory_max_bytes{{{SEL}, area="heap"}})', "{{application}} max"))),
    (12, ts("Non-heap used", "bytes",
            (f'sum by (application) (jvm_memory_used_bytes{{{SEL}, area="nonheap"}})', "{{application}}"))),
])
j.line([
    (12, ts("Heap usage after GC", "percentunit",
            (f'max by (application) (jvm_memory_usage_after_gc{{{SEL}}})', "{{application}}"),
            desc="Steadily growing value = possible memory leak")),
    (12, ts("Allocation rate", "Bps",
            (f'sum by (application) (rate(jvm_gc_memory_allocated_bytes_total{{{SEL}}}[$__rate_interval]))',
             "{{application}}"))),
])
j.row("GC / CPU / threads")
j.line([
    (8, ts("GC pause time / s", "s",
           (f'sum by (application) (rate(jvm_gc_pause_seconds_sum{{{SEL}}}[$__rate_interval]))', "{{application}}"))),
    (8, ts("Process CPU", "percentunit",
           (f'process_cpu_usage{{{SEL}}}', "{{application}}"))),
    (8, ts("Live threads", "short",
           (f'jvm_threads_live_threads{{{SEL}}}', "{{application}}"))),
])
j.line([
    (12, ts("Thread states", "short",
            (f'sum by (state) (jvm_threads_states_threads{{{SEL}}})', "{{state}}"), stack=True)),
    (12, ts("Loaded classes", "short",
            (f'jvm_classes_loaded_classes{{{SEL}}}', "{{application}}"))),
])

# ---------------------------------------------------------------- infra
i = Board("re-infra", "Database & messaging", ["real-estate"])
i.row("Database connection pool (HikariCP)")
i.line([
    (8, ts("Active / idle connections", "short",
           (f'sum by (application) (hikaricp_connections_active{{{SEL}}})', "{{application}} active"),
           (f'sum by (application) (hikaricp_connections_idle{{{SEL}}})', "{{application}} idle"))),
    (8, ts("Pending threads", "short",
           (f'sum by (application) (hikaricp_connections_pending{{{SEL}}})', "{{application}}"),
           desc="Threads waiting for a connection. >0 for long = pool exhausted")),
    (8, ts("Connection acquire time (avg)", "s",
           (f'sum by (application) (rate(hikaricp_connections_acquire_seconds_sum{{{SEL}}}[$__rate_interval])) '
            f'/ sum by (application) (rate(hikaricp_connections_acquire_seconds_count{{{SEL}}}[$__rate_interval]))',
            "{{application}}"))),
])
i.line([
    (12, ts("Connection usage time (avg)", "s",
            (f'sum by (application) (rate(hikaricp_connections_usage_seconds_sum{{{SEL}}}[$__rate_interval])) '
             f'/ sum by (application) (rate(hikaricp_connections_usage_seconds_count{{{SEL}}}[$__rate_interval]))',
             "{{application}}"), desc="How long a connection is held = transaction duration")),
    (12, ts("Connection timeouts", "short",
            (f'sum by (application) (increase(hikaricp_connections_timeout_total{{{SEL}}}[$__rate_interval]))',
             "{{application}}"))),
])
i.row("RabbitMQ (rental-ms, payment-ms)")
i.line([
    (12, ts("Published / consumed per second", "ops",
            (f'sum by (application) (rate(rabbitmq_published_total{{{SEL}}}[$__rate_interval]))', "{{application}} published"),
            (f'sum by (application) (rate(rabbitmq_consumed_total{{{SEL}}}[$__rate_interval]))', "{{application}} consumed"),
            (f'sum by (application) (rate(rabbitmq_acknowledged_total{{{SEL}}}[$__rate_interval]))', "{{application}} acked"))),
    (12, ts("Problems: rejected / requeued / failed / unrouted", "ops",
            (f'sum by (application) (rate(rabbitmq_rejected_total{{{SEL}}}[$__rate_interval]))', "{{application}} rejected"),
            (f'sum by (application) (rate(rabbitmq_requeued_total{{{SEL}}}[$__rate_interval]))', "{{application}} requeued"),
            (f'sum by (application) (rate(rabbitmq_failed_to_publish_total{{{SEL}}}[$__rate_interval]))', "{{application}} publish failed"),
            (f'sum by (application) (rate(rabbitmq_unrouted_published_total{{{SEL}}}[$__rate_interval]))', "{{application}} unrouted"),
            (f'sum by (application) (rate(rabbitmq_not_acknowledged_published_total{{{SEL}}}[$__rate_interval]))', "{{application}} nacked by broker"))),
])
i.line([
    (12, ts("Listener processing time (avg)", "s",
            (f'sum by (application, queue) (rate(spring_rabbitmq_listener_seconds_sum{{{SEL}}}[$__rate_interval])) '
             f'/ sum by (application, queue) (rate(spring_rabbitmq_listener_seconds_count{{{SEL}}}[$__rate_interval]))',
             "{{application}} {{queue}}"))),
    (12, ts("Listener failures", "ops",
            (f'sum by (application, queue) (rate(spring_rabbitmq_listener_seconds_count{{{SEL}, result="failure"}}[$__rate_interval]))',
             "{{application}} {{queue}}"))),
])
i.row("Scheduled tasks")
i.line([
    (12, ts("Executions / s", "ops",
            (f'sum by (application, code_function) (rate(tasks_scheduled_execution_seconds_count{{{SEL}}}[$__rate_interval]))',
             "{{application}} {{code_function}}"))),
    (12, ts("Execution time (max)", "s",
            (f'max by (application, code_function) (tasks_scheduled_execution_seconds_max{{{SEL}}})',
             "{{application}} {{code_function}}"))),
])

OUT.mkdir(parents=True, exist_ok=True)
for name, board in [("services-overview", o), ("jvm", j), ("database-messaging", i)]:
    (OUT / f"{name}.json").write_text(json.dumps(board.json(), indent=2) + "\n")
    print("wrote", OUT / f"{name}.json", len(board.panels), "panels")

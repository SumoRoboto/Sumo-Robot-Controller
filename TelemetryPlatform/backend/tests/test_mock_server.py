import os
import sys
from unittest.mock import MagicMock

import pytest

BACKEND_DIR = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
if BACKEND_DIR not in sys.path:
    sys.path.insert(0, BACKEND_DIR)

import mock_server  # noqa: E402


@pytest.fixture()
def client(tmp_path, monkeypatch):
    """Isolated Flask test client backed by a fresh temporary SQLite database."""
    test_db = str(tmp_path / "test_telemetry.db")
    monkeypatch.setattr(mock_server, "DB_PATH", test_db)

    with mock_server.sim_lock:
        mock_server.simulator_running = False
        mock_server.current_sim_session_id = None
        mock_server.current_sim_start_time = None
        mock_server.last_sim_step_time = 0.0
        mock_server.sim_battery_ocv = 8.35
        mock_server.combat_ticks = 0
        mock_server.robot_state.clear()
        mock_server.robot_state.update(
            {
                "mode": "MANUAL",
                "state": "STOP",
                "bat": 8.4,
                "s1": 35,
                "s2": 42,
                "s3": 0,
                "pwmA": 0,
                "pwmB": 0,
                "last_alert": None,
                "last_message": None,
                "path": "COLD",
            }
        )

    mock_server.init_db()
    mock_server.app.config["TESTING"] = True

    with mock_server.app.test_client() as test_client:
        yield test_client

    with mock_server.sim_lock:
        mock_server.simulator_running = False
        mock_server.current_sim_session_id = None
        mock_server.current_sim_start_time = None


# ---------------------------------------------------------------------------
# 1. Health & JSON Error Handling
# ---------------------------------------------------------------------------


def test_health_endpoints(client):
    for route in ("/", "/api/health"):
        resp = client.get(route)
        assert resp.status_code == 200
        body = resp.get_json()
        assert body == {"status": "ok", "service": "sumo_telemetry_server"}


def test_error_handlers_return_json(client):
    resp_404 = client.get("/api/nonexistent")
    assert resp_404.status_code == 404
    assert resp_404.get_json()["status"] == "error"

    resp_405 = client.get("/api/command")
    assert resp_405.status_code == 405
    assert resp_405.get_json()["status"] == "error"


# ---------------------------------------------------------------------------
# 2. SQLite Schema, WAL, Indexes & Foreign Key Cascade
# ---------------------------------------------------------------------------


def test_init_db_tables_seed_wal_and_indexes(client):
    with mock_server.get_db_connection() as conn:
        cursor = conn.cursor()

        tables = {
            row[0]
            for row in cursor.execute(
                "SELECT name FROM sqlite_master WHERE type='table'"
            ).fetchall()
        }
        assert {
            "system_config",
            "telemetry_logs",
            "safety_events",
            "sessions",
            "telemetry_points",
        }.issubset(tables)

        config = dict(
            cursor.execute("SELECT config_key, config_value FROM system_config").fetchall()
        )
        assert config == {
            "BATTERY_CRITICAL_MIN": 6.4,
            "BATTERY_WARNING_MIN": 6.8,
            "OBSTACLE_CRITICAL_CM": 5.0,
            "MOTOR_PWM_MAX": 255.0,
        }

        journal_mode = cursor.execute("PRAGMA journal_mode").fetchone()[0]
        assert str(journal_mode).lower() == "wal"

        fk_enabled = cursor.execute("PRAGMA foreign_keys").fetchone()[0]
        assert fk_enabled == 1

        indexes = {
            row[0]
            for row in cursor.execute(
                "SELECT name FROM sqlite_master WHERE type='index'"
            ).fetchall()
        }
        assert {
            "idx_telemetry_logs_timestamp",
            "idx_safety_events_timestamp",
            "idx_telemetry_points_session_rel",
        }.issubset(indexes)


def test_foreign_key_on_delete_cascade(client):
    payload = {
        "session_type": "MATCH",
        "created_at": "2026-11-23T12:00:00Z",
        "duration_ms": 2000,
        "start_vbat": 8.2,
        "end_vbat": 8.0,
        "notes": "Cascade test",
        "points": [
            {"rel_time_ms": 100, "vbat": 8.2, "dist_l": 30, "dist_r": 35, "line_l": 0, "line_r": 0, "pwm_l": 120, "pwm_r": 120},
            {"rel_time_ms": 200, "vbat": 8.0, "dist_l": 25, "dist_r": 30, "line_l": 0, "line_r": 0, "pwm_l": 140, "pwm_r": 140},
        ],
    }
    resp = client.post("/api/sessions", json=payload)
    assert resp.status_code == 201
    session_id = resp.get_json()["session_id"]

    with mock_server.get_db_connection() as conn:
        cur = conn.cursor()
        assert cur.execute("SELECT COUNT(*) FROM telemetry_points WHERE session_id = ?", (session_id,)).fetchone()[0] == 2
        cur.execute("DELETE FROM sessions WHERE id = ?", (session_id,))

    with mock_server.get_db_connection() as conn:
        cur = conn.cursor()
        assert cur.execute("SELECT COUNT(*) FROM telemetry_points WHERE session_id = ?", (session_id,)).fetchone()[0] == 0


# ---------------------------------------------------------------------------
# 3. Battery Percentage Calculation (BatteryState.kt parity)
# ---------------------------------------------------------------------------


@pytest.mark.parametrize(
    "voltage,expected",
    [
        (9.0, 100),
        (8.4, 100),
        (7.9, 75),
        (7.4, 50),
        (6.7, 25),
        (6.0, 0),
        (5.2, 0),
    ],
)
def test_calculate_battery_percent_curve(voltage, expected):
    assert mock_server.calculate_battery_percent(voltage) == expected


# ---------------------------------------------------------------------------
# 4. Data-Driven Rule Engine (Hot Path / Cold Path)
# ---------------------------------------------------------------------------


def test_rule_engine_cold_path_normal_sample(client):
    with mock_server.get_db_connection() as conn:
        cur = conn.cursor()
        path, rule, msg = mock_server.evaluate_and_route(
            cur,
            {"bat": 7.8, "s1": 30, "s2": 40, "s3": 35, "pwmA": 120, "pwmB": 120, "state": "ROAMING"},
            "2026-11-23 12:00:00",
        )
        assert (path, rule, msg) == ("COLD", None, None)
        assert cur.execute("SELECT COUNT(*) FROM telemetry_logs").fetchone()[0] == 1
        assert cur.execute("SELECT COUNT(*) FROM safety_events").fetchone()[0] == 0


def test_rule_engine_hot_path_battery_critical(client):
    with mock_server.get_db_connection() as conn:
        cur = conn.cursor()
        path, rule, msg = mock_server.evaluate_and_route(
            cur,
            {"bat": 6.4, "s1": 30, "s2": 40, "pwmA": 200, "pwmB": 200, "state": "COMBAT_PUSH"},
            "2026-11-23 12:00:01",
        )
        assert path == "HOT"
        assert rule == "BATTERY_CRITICAL"
        assert "6.4V" in msg
        assert cur.execute("SELECT COUNT(*) FROM safety_events").fetchone()[0] == 1
        assert cur.execute("SELECT COUNT(*) FROM telemetry_logs").fetchone()[0] == 0


def test_rule_engine_hot_path_obstacle_collision(client):
    with mock_server.get_db_connection() as conn:
        cur = conn.cursor()
        path, rule, msg = mock_server.evaluate_and_route(
            cur,
            {"bat": 7.9, "s1": 18, "s2": 4, "pwmA": 240, "pwmB": 240, "state": "COMBAT_PUSH"},
            "2026-11-23 12:00:02",
            prefix="Session #7: ",
        )
        assert path == "HOT"
        assert rule == "OBSTACLE_COLLISION"
        assert msg.startswith("Session #7: ")
        assert "4cm" in msg
        assert cur.execute("SELECT COUNT(*) FROM safety_events").fetchone()[0] == 1
        assert cur.execute("SELECT COUNT(*) FROM telemetry_logs").fetchone()[0] == 0


def test_rule_engine_battery_priority_over_obstacle(client):
    with mock_server.get_db_connection() as conn:
        cur = conn.cursor()
        path, rule, _ = mock_server.evaluate_and_route(
            cur,
            {"bat": 6.2, "s1": 3, "s2": 3, "pwmA": 255, "pwmB": 255, "state": "COMBAT_PUSH"},
            "2026-11-23 12:00:03",
        )
        assert path == "HOT"
        assert rule == "BATTERY_CRITICAL"


def test_rule_engine_data_driven_threshold_update(client):
    with mock_server.get_db_connection() as conn:
        cur = conn.cursor()
        cur.execute(
            "UPDATE system_config SET config_value = 7.2 WHERE config_key = 'BATTERY_CRITICAL_MIN'"
        )
        path, rule, _ = mock_server.evaluate_and_route(
            cur,
            {"bat": 7.0, "s1": 40, "s2": 40, "pwmA": 100, "pwmB": 100, "state": "ROAMING"},
            "2026-11-23 12:00:04",
        )
        assert path == "HOT"
        assert rule == "BATTERY_CRITICAL"


# ---------------------------------------------------------------------------
# 5. Live Telemetry & Hybrid 1:1 Simulator
# ---------------------------------------------------------------------------


def test_telemetry_idle_snapshot_does_not_write_db(client):
    resp = client.get("/api/telemetry")
    assert resp.status_code == 200
    data = resp.get_json()

    for key in (
        "mode",
        "state",
        "bat",
        "bat_pct",
        "s1",
        "s2",
        "s3",
        "pwmA",
        "pwmB",
        "path",
        "last_alert",
        "last_message",
        "is_simulating",
    ):
        assert key in data

    assert data["is_simulating"] is False
    assert data["bat_pct"] == 100

    with mock_server.get_db_connection() as conn:
        cur = conn.cursor()
        assert cur.execute("SELECT COUNT(*) FROM telemetry_logs").fetchone()[0] == 0
        assert cur.execute("SELECT COUNT(*) FROM safety_events").fetchone()[0] == 0


def test_simulator_start_1_to_1_polling_and_stop(client, monkeypatch):
    # Prevent background fallback thread from racing during deterministic 1:1 polling assertion
    monkeypatch.setattr(mock_server, "simulator_fallback_worker", lambda: None)

    start_resp = client.post("/api/simulator/start")
    assert start_resp.status_code == 200
    session_id = start_resp.get_json()["session_id"]
    assert session_id == 1

    # Second start call while running should be idempotent
    dup_resp = client.post("/api/simulator/start")
    assert dup_resp.status_code == 200
    assert dup_resp.get_json()["session_id"] == session_id
    assert dup_resp.get_json()["message"] == "Már fut."

    steps = 6
    for _ in range(steps):
        tel_resp = client.get("/api/telemetry")
        assert tel_resp.status_code == 200
        tel = tel_resp.get_json()
        assert tel["is_simulating"] is True
        assert tel["s3"] > 0
        assert tel["path"] in ("HOT", "COLD")

    with mock_server.get_db_connection() as conn:
        cur = conn.cursor()
        cold_cnt = cur.execute("SELECT COUNT(*) FROM telemetry_logs").fetchone()[0]
        hot_cnt = cur.execute("SELECT COUNT(*) FROM safety_events").fetchone()[0]
        pts_cnt = cur.execute(
            "SELECT COUNT(*) FROM telemetry_points WHERE session_id = ?", (session_id,)
        ).fetchone()[0]
        assert cold_cnt + hot_cnt == steps
        assert pts_cnt == steps

    stop_resp = client.post("/api/simulator/stop")
    assert stop_resp.status_code == 200
    assert f"Session #{session_id}" in stop_resp.get_json()["message"]

    after_stop = client.get("/api/telemetry").get_json()
    assert after_stop["is_simulating"] is False


# ---------------------------------------------------------------------------
# 6. Robot Control (POST /api/command)
# ---------------------------------------------------------------------------


@pytest.mark.parametrize(
    "cmd,expected_state,expected_a,expected_b",
    [
        ("F", "FORWARD", 255, 255),
        ("B", "BACKWARD", 200, 200),
        ("L", "LEFT", 90, 220),
        ("R", "RIGHT", 220, 90),
        ("S", "STOP", 0, 0),
    ],
)
def test_command_movement_directions(client, cmd, expected_state, expected_a, expected_b):
    resp = client.post("/api/command", json={"command": cmd})
    assert resp.status_code == 200
    body = resp.get_json()
    assert body["command"] == cmd
    assert body["robot_state"]["state"] == expected_state
    assert body["robot_state"]["pwmA"] == expected_a
    assert body["robot_state"]["pwmB"] == expected_b


def test_command_mode_and_validation(client):
    resp_auto = client.post("/api/command", json={"mode": "AUTO"})
    assert resp_auto.status_code == 200
    assert resp_auto.get_json()["robot_state"]["mode"] == "AUTO"

    resp_combined = client.post("/api/command", json={"mode": "MANUAL", "cmd": "f"})
    assert resp_combined.status_code == 200
    assert resp_combined.get_json()["robot_state"]["mode"] == "MANUAL"
    assert resp_combined.get_json()["robot_state"]["state"] == "FORWARD"

    assert client.post("/api/command", json={"mode": "INVALID"}).status_code == 400
    assert client.post("/api/command", json={"command": "X"}).status_code == 400
    assert client.post("/api/command", json={}).status_code == 400
    assert client.post("/api/command", json=["F"]).status_code == 400


# ---------------------------------------------------------------------------
# 7. Android Sessions Contract (POST/GET /api/sessions, /points)
# ---------------------------------------------------------------------------


def test_android_session_upload_and_retrieval(client):
    # Matches Application/app/src/test/java/com/example/sumoroboto/SessionModelsTest.kt
    payload = {
        "session_type": "MATCH",
        "created_at": "2026-10-28T16:00:00Z",
        "duration_ms": 4500,
        "start_vbat": 8.1,
        "end_vbat": 6.3,
        "notes": "Test Match 1",
        "points": [
            {"rel_time_ms": 300, "vbat": 6.3, "dist_l": 15, "dist_r": 40, "line_l": 0, "line_r": 1, "pwm_l": 200, "pwm_r": -150},
            {"rel_time_ms": 120, "vbat": 7.92, "dist_l": 20, "dist_r": 40, "line_l": 0, "line_r": 0, "pwm_l": 180, "pwm_r": 180},
            {"rel_time_ms": 240, "vbat": 7.5, "dist_l": 4, "dist_r": 30, "line_l": 1, "line_r": 0, "pwm_l": 255, "pwm_r": 255},
        ],
    }

    upload_resp = client.post("/api/sessions", json=payload)
    assert upload_resp.status_code == 201
    body = upload_resp.get_json()
    assert body["status"] == "success"
    assert body["session_id"] == 1
    assert body["saved_points"] == 3

    sessions_resp = client.get("/api/sessions")
    assert sessions_resp.status_code == 200
    sessions = sessions_resp.get_json()
    assert len(sessions) == 1
    assert sessions[0]["id"] == 1
    assert sessions[0]["session_type"] == "MATCH"
    assert sessions[0]["point_count"] == 3
    assert sessions[0]["notes"] == "Test Match 1"

    points_resp = client.get("/api/sessions/1/points")
    assert points_resp.status_code == 200
    pts_body = points_resp.get_json()
    assert pts_body["session_id"] == 1
    assert [p["rel_time_ms"] for p in pts_body["points"]] == [120, 240, 300]

    # Verify Rule Engine routed 1 normal (COLD) and 2 critical (HOT: battery + obstacle)
    cold = client.get("/api/history?type=cold").get_json()["items"]
    hot = client.get("/api/history?type=hot").get_json()["items"]
    assert len(cold) == 1
    assert len(hot) == 2
    assert {item["rule_broken"] for item in hot} == {"BATTERY_CRITICAL", "OBSTACLE_COLLISION"}
    assert all(item["message"].startswith("Session #1: ") for item in hot)


def test_session_points_not_found_returns_404(client):
    resp = client.get("/api/sessions/999/points")
    assert resp.status_code == 404
    assert resp.get_json()["status"] == "error"


@pytest.mark.parametrize(
    "bad_payload",
    [
        ["not", "a", "dict"],
        {"session_type": "MATCH", "points": "not-a-list"},
        {"session_type": "MATCH", "duration_ms": -50, "points": []},
        {"session_type": "MATCH", "points": [{"vbat": "not-a-float"}]},
        {"session_type": "MATCH", "points": ["not-a-dict"]},
    ],
)
def test_session_upload_validation_errors(client, bad_payload):
    resp = client.post("/api/sessions", json=bad_payload)
    assert resp.status_code == 400
    assert resp.get_json()["status"] == "error"
    assert client.get("/api/sessions").get_json() == []


# ---------------------------------------------------------------------------
# 8. History Filtering, Search & Mixed Timestamp Sorting
# ---------------------------------------------------------------------------


def test_history_filtering_search_and_validation(client):
    with mock_server.get_db_connection() as conn:
        cur = conn.cursor()
        mock_server.evaluate_and_route(
            cur,
            {"bat": 7.9, "s1": 40, "s2": 45, "pwmA": 100, "pwmB": 100, "state": "ROAMING"},
            "2026-11-23 15:00:00",
        )
        mock_server.evaluate_and_route(
            cur,
            {"bat": 6.2, "s1": 30, "s2": 30, "pwmA": 220, "pwmB": 220, "state": "COMBAT_PUSH"},
            "2026-11-23T14:00:00Z",
            prefix="Session #1: ",
        )
        mock_server.evaluate_and_route(
            cur,
            {"bat": 7.6, "s1": 3, "s2": 20, "pwmA": 250, "pwmB": 250, "state": "COMBAT_PUSH"},
            "2026-11-23T16:00:00Z",
            prefix="Session #2: ",
        )

    all_items = client.get("/api/history?type=all").get_json()["items"]
    assert len(all_items) == 3
    # Normalized descending chronological order across ISO-8601 and space-separated timestamps
    assert [i["timestamp"] for i in all_items] == [
        "2026-11-23T16:00:00Z",
        "2026-11-23 15:00:00",
        "2026-11-23T14:00:00Z",
    ]

    limited = client.get("/api/history?type=all&limit=2").get_json()["items"]
    assert len(limited) == 2

    q_hot = client.get("/api/history?type=hot&q=BATTERY_CRITICAL").get_json()["items"]
    assert len(q_hot) == 1
    assert q_hot[0]["rule_broken"] == "BATTERY_CRITICAL"

    q_cold = client.get("/api/history?type=cold&q=ROAMING").get_json()["items"]
    assert len(q_cold) == 1
    assert q_cold[0]["type"] == "COLD"

    bad_type = client.get("/api/history?type=unknown")
    assert bad_type.status_code == 400


# ---------------------------------------------------------------------------
# 9. Database Clear & Remote Shutdown
# ---------------------------------------------------------------------------


def test_database_clear_resets_data_and_preserves_config(client):
    client.post(
        "/api/sessions",
        json={
            "session_type": "FREE_ROAM",
            "duration_ms": 1000,
            "start_vbat": 8.0,
            "end_vbat": 6.2,
            "points": [
                {"rel_time_ms": 0, "vbat": 8.0, "dist_l": 40, "dist_r": 40, "line_l": 0, "line_r": 0, "pwm_l": 100, "pwm_r": 100},
                {"rel_time_ms": 500, "vbat": 6.2, "dist_l": 40, "dist_r": 40, "line_l": 0, "line_r": 0, "pwm_l": 100, "pwm_r": 100},
            ],
        },
    )

    clear_resp = client.delete("/api/database/clear")
    assert clear_resp.status_code == 200
    assert clear_resp.get_json()["status"] == "ok"

    assert client.get("/api/sessions").get_json() == []
    assert client.get("/api/history?type=all").get_json()["items"] == []

    # Autoincrement reset verified: next inserted session gets id == 1
    next_resp = client.post(
        "/api/sessions",
        json={"session_type": "MATCH", "duration_ms": 500, "start_vbat": 8.3, "end_vbat": 8.2, "points": []},
    )
    assert next_resp.status_code == 201
    assert next_resp.get_json()["session_id"] == 1

    # system_config thresholds must remain untouched
    with mock_server.get_db_connection() as conn:
        cfg_count = conn.execute("SELECT COUNT(*) FROM system_config").fetchone()[0]
        assert cfg_count == 4


def test_server_shutdown_endpoint_schedules_exit(client, monkeypatch):
    mock_thread_instance = MagicMock()
    mock_thread_cls = MagicMock(return_value=mock_thread_instance)
    monkeypatch.setattr(mock_server.threading, "Thread", mock_thread_cls)

    resp = client.post("/api/server/shutdown")
    assert resp.status_code == 200
    assert resp.get_json()["status"] == "ok"
    mock_thread_cls.assert_called_once()
    assert mock_thread_cls.call_args.kwargs.get("daemon") is True
    mock_thread_instance.start.assert_called_once()

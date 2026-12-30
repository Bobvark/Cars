import os
import sqlite3
import time
from pathlib import Path
from typing import Any, Dict, List, Optional

from fastapi import Depends, FastAPI, Header, HTTPException
from fastapi.responses import FileResponse
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel

DB_PATH = Path(os.environ.get("DB_PATH", "./data/garage.db"))
DB_PATH.parent.mkdir(parents=True, exist_ok=True)
SYNC_TOKEN = os.environ.get("SYNC_TOKEN", "").strip()

app = FastAPI(title="4Car Garage Server", version="1.0.0")


def get_conn() -> sqlite3.Connection:
    conn = sqlite3.connect(DB_PATH)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA foreign_keys = ON;")
    return conn


def init_db() -> None:
    with get_conn() as conn:
        conn.executescript(
            """
            CREATE TABLE IF NOT EXISTS vehicles (
                id INTEGER PRIMARY KEY,
                nickname TEXT NOT NULL,
                year INTEGER NOT NULL,
                make TEXT NOT NULL,
                model TEXT NOT NULL,
                engine TEXT NOT NULL,
                vin TEXT NOT NULL DEFAULT '',
                licensePlate TEXT NOT NULL DEFAULT '',
                paintCode TEXT NOT NULL DEFAULT '',
                trimCode TEXT NOT NULL DEFAULT '',
                buildDate TEXT NOT NULL DEFAULT '',
                gvwr TEXT NOT NULL DEFAULT '',
                currentOdometer INTEGER NOT NULL DEFAULT 0,
                obdMacAddress TEXT NOT NULL DEFAULT '',
                diyNotes TEXT NOT NULL DEFAULT '',
                isArchived INTEGER NOT NULL DEFAULT 0,
                createdAt INTEGER NOT NULL DEFAULT 0,
                updatedAt INTEGER NOT NULL DEFAULT 0
            );

            CREATE TABLE IF NOT EXISTS vehicle_specs (
                vehicleId INTEGER PRIMARY KEY,
                oilWeight TEXT NOT NULL DEFAULT '',
                oilCapacityQuarts TEXT NOT NULL DEFAULT '',
                oilFilterPart TEXT NOT NULL DEFAULT '',
                drainPlugWasherPart TEXT NOT NULL DEFAULT '',
                drainPlugSizeMm TEXT NOT NULL DEFAULT '',
                drainPlugTorqueFtLbs TEXT NOT NULL DEFAULT '',
                wiperDriverInches TEXT NOT NULL DEFAULT '',
                wiperPassengerInches TEXT NOT NULL DEFAULT '',
                wiperRearInches TEXT NOT NULL DEFAULT '',
                wiperConnectorType TEXT NOT NULL DEFAULT '',
                engineAirFilterPart TEXT NOT NULL DEFAULT '',
                cabinAirFilterPart TEXT NOT NULL DEFAULT '',
                cabinFilterLocationNote TEXT NOT NULL DEFAULT '',
                brakeFluidType TEXT NOT NULL DEFAULT '',
                coolantType TEXT NOT NULL DEFAULT '',
                tireSizeAndPsi TEXT NOT NULL DEFAULT '',
                lastFetchedAt INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY(vehicleId) REFERENCES vehicles(id) ON DELETE CASCADE
            );

            CREATE TABLE IF NOT EXISTS maintenance_tasks (
                id INTEGER PRIMARY KEY,
                vehicleId INTEGER NOT NULL,
                title TEXT NOT NULL,
                taskType TEXT NOT NULL DEFAULT 'CUSTOM',
                intervalMiles INTEGER,
                intervalDays INTEGER,
                lastCompletedOdometer INTEGER,
                lastCompletedDate INTEGER,
                customAlarmEpochMillis INTEGER,
                toolsNeeded TEXT NOT NULL DEFAULT '',
                torqueSpecs TEXT NOT NULL DEFAULT '',
                quickNotes TEXT NOT NULL DEFAULT '',
                consumablePartNumber TEXT,
                consumableQuantityUsed INTEGER NOT NULL DEFAULT 1,
                nextcloudUid TEXT,
                snoozedUntilEpochMillis INTEGER,
                FOREIGN KEY(vehicleId) REFERENCES vehicles(id) ON DELETE CASCADE
            );

            CREATE TABLE IF NOT EXISTS service_logs (
                id INTEGER PRIMARY KEY,
                vehicleId INTEGER NOT NULL,
                taskId INTEGER,
                taskTitle TEXT NOT NULL,
                completedDate INTEGER NOT NULL,
                odometer INTEGER NOT NULL,
                partsCost REAL NOT NULL DEFAULT 0.0,
                notes TEXT NOT NULL DEFAULT '',
                photoUri TEXT,
                FOREIGN KEY(vehicleId) REFERENCES vehicles(id) ON DELETE CASCADE
            );

            CREATE TABLE IF NOT EXISTS diagnostic_snapshots (
                id INTEGER PRIMARY KEY,
                vehicleId INTEGER NOT NULL,
                timestamp INTEGER NOT NULL,
                storedCodes TEXT NOT NULL DEFAULT '',
                pendingCodes TEXT NOT NULL DEFAULT '',
                rpm INTEGER,
                coolantTempC INTEGER,
                speedKmh INTEGER,
                shortTermFuelTrimPct REAL,
                longTermFuelTrimPct REAL,
                batteryVoltage REAL,
                imReadinessReady INTEGER,
                imReadinessSummary TEXT NOT NULL DEFAULT '',
                aiDiagnosisSummary TEXT,
                aiRecommendedParts TEXT,
                wasCleared INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY(vehicleId) REFERENCES vehicles(id) ON DELETE CASCADE
            );

            CREATE TABLE IF NOT EXISTS parts_inventory (
                partNumber TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                category TEXT NOT NULL,
                quantity INTEGER NOT NULL DEFAULT 0,
                lowStockThreshold INTEGER NOT NULL DEFAULT 1,
                unitCost REAL NOT NULL DEFAULT 0.0,
                notes TEXT NOT NULL DEFAULT ''
            );
            """
        )


init_db()


def require_auth(authorization: Optional[str] = Header(default=None)) -> None:
    if not SYNC_TOKEN:
        return
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="Missing Bearer token")
    token = authorization.removeprefix("Bearer ").strip()
    if token != SYNC_TOKEN:
        raise HTTPException(status_code=403, detail="Invalid sync token")


class SyncBundle(BaseModel):
    schemaVersion: int = 1
    exportedAt: int = 0
    vehicles: List[Dict[str, Any]] = []
    specs: List[Dict[str, Any]] = []
    tasks: List[Dict[str, Any]] = []
    serviceLogs: List[Dict[str, Any]] = []
    diagnosticSnapshots: List[Dict[str, Any]] = []
    partsInventory: List[Dict[str, Any]] = []


def export_bundle(conn: sqlite3.Connection) -> Dict[str, Any]:
    vehicles = []
    for row in conn.execute("SELECT * FROM vehicles ORDER BY id ASC"):
        d = dict(row)
        d["isArchived"] = bool(d["isArchived"])
        vehicles.append(d)

    specs = [dict(r) for r in conn.execute("SELECT * FROM vehicle_specs")]
    tasks = [dict(r) for r in conn.execute("SELECT * FROM maintenance_tasks ORDER BY id ASC")]
    logs = [dict(r) for r in conn.execute("SELECT * FROM service_logs ORDER BY completedDate DESC")]

    snapshots = []
    for row in conn.execute("SELECT * FROM diagnostic_snapshots ORDER BY timestamp DESC"):
        d = dict(row)
        if d["imReadinessReady"] is not None:
            d["imReadinessReady"] = bool(d["imReadinessReady"])
        d["wasCleared"] = bool(d["wasCleared"])
        snapshots.append(d)

    inventory = [dict(r) for r in conn.execute("SELECT * FROM parts_inventory ORDER BY category ASC, name ASC")]

    return {
        "schemaVersion": 1,
        "exportedAt": int(time.time() * 1000),
        "vehicles": vehicles,
        "specs": specs,
        "tasks": tasks,
        "serviceLogs": logs,
        "diagnosticSnapshots": snapshots,
        "partsInventory": inventory,
    }


def merge_bundle(conn: sqlite3.Connection, bundle: SyncBundle) -> None:
    # Merge vehicles by id using latest updatedAt
    for v in bundle.vehicles:
        existing = conn.execute("SELECT updatedAt FROM vehicles WHERE id = ?", (v["id"],)).fetchone()
        incoming_updated = int(v.get("updatedAt") or 0)
        if existing is None or incoming_updated >= int(existing["updatedAt"] or 0):
            conn.execute(
                """
                INSERT OR REPLACE INTO vehicles (
                    id, nickname, year, make, model, engine, vin, licensePlate,
                    paintCode, trimCode, buildDate, gvwr, currentOdometer,
                    obdMacAddress, diyNotes, isArchived, createdAt, updatedAt
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    v["id"],
                    v.get("nickname", ""),
                    int(v.get("year", 2018)),
                    v.get("make", ""),
                    v.get("model", ""),
                    v.get("engine", ""),
                    v.get("vin", ""),
                    v.get("licensePlate", ""),
                    v.get("paintCode", ""),
                    v.get("trimCode", ""),
                    v.get("buildDate", ""),
                    v.get("gvwr", ""),
                    int(v.get("currentOdometer", 0)),
                    v.get("obdMacAddress", ""),
                    v.get("diyNotes", ""),
                    1 if v.get("isArchived") else 0,
                    int(v.get("createdAt") or 0),
                    incoming_updated,
                ),
            )

    for s in bundle.specs:
        existing = conn.execute(
            "SELECT lastFetchedAt FROM vehicle_specs WHERE vehicleId = ?", (s["vehicleId"],)
        ).fetchone()
        incoming_ts = int(s.get("lastFetchedAt") or 0)
        if existing is None or incoming_ts >= int(existing["lastFetchedAt"] or 0):
            conn.execute(
                """
                INSERT OR REPLACE INTO vehicle_specs (
                    vehicleId, oilWeight, oilCapacityQuarts, oilFilterPart,
                    drainPlugWasherPart, drainPlugSizeMm, drainPlugTorqueFtLbs,
                    wiperDriverInches, wiperPassengerInches, wiperRearInches,
                    wiperConnectorType, engineAirFilterPart, cabinAirFilterPart,
                    cabinFilterLocationNote, brakeFluidType, coolantType,
                    tireSizeAndPsi, lastFetchedAt
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    s["vehicleId"],
                    s.get("oilWeight", ""),
                    s.get("oilCapacityQuarts", ""),
                    s.get("oilFilterPart", ""),
                    s.get("drainPlugWasherPart", ""),
                    s.get("drainPlugSizeMm", ""),
                    s.get("drainPlugTorqueFtLbs", ""),
                    s.get("wiperDriverInches", ""),
                    s.get("wiperPassengerInches", ""),
                    s.get("wiperRearInches", ""),
                    s.get("wiperConnectorType", ""),
                    s.get("engineAirFilterPart", ""),
                    s.get("cabinAirFilterPart", ""),
                    s.get("cabinFilterLocationNote", ""),
                    s.get("brakeFluidType", ""),
                    s.get("coolantType", ""),
                    s.get("tireSizeAndPsi", ""),
                    incoming_ts,
                ),
            )

    for t in bundle.tasks:
        conn.execute(
            """
            INSERT OR REPLACE INTO maintenance_tasks (
                id, vehicleId, title, taskType, intervalMiles, intervalDays,
                lastCompletedOdometer, lastCompletedDate, customAlarmEpochMillis,
                toolsNeeded, torqueSpecs, quickNotes, consumablePartNumber,
                consumableQuantityUsed, nextcloudUid, snoozedUntilEpochMillis
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                t["id"],
                t["vehicleId"],
                t.get("title", ""),
                t.get("taskType", "CUSTOM"),
                t.get("intervalMiles"),
                t.get("intervalDays"),
                t.get("lastCompletedOdometer"),
                t.get("lastCompletedDate"),
                t.get("customAlarmEpochMillis"),
                t.get("toolsNeeded", ""),
                t.get("torqueSpecs", ""),
                t.get("quickNotes", ""),
                t.get("consumablePartNumber"),
                int(t.get("consumableQuantityUsed", 1)),
                t.get("nextcloudUid"),
                t.get("snoozedUntilEpochMillis"),
            ),
        )

    for l in bundle.serviceLogs:
        conn.execute(
            """
            INSERT OR REPLACE INTO service_logs (
                id, vehicleId, taskId, taskTitle, completedDate,
                odometer, partsCost, notes, photoUri
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                l["id"],
                l["vehicleId"],
                l.get("taskId"),
                l.get("taskTitle", ""),
                int(l.get("completedDate", 0)),
                int(l.get("odometer", 0)),
                float(l.get("partsCost", 0.0)),
                l.get("notes", ""),
                l.get("photoUri"),
            ),
        )

    for d in bundle.diagnosticSnapshots:
        im_ready = d.get("imReadinessReady")
        im_int = None if im_ready is None else (1 if im_ready else 0)
        conn.execute(
            """
            INSERT OR REPLACE INTO diagnostic_snapshots (
                id, vehicleId, timestamp, storedCodes, pendingCodes, rpm,
                coolantTempC, speedKmh, shortTermFuelTrimPct, longTermFuelTrimPct,
                batteryVoltage, imReadinessReady, imReadinessSummary,
                aiDiagnosisSummary, aiRecommendedParts, wasCleared
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                d["id"],
                d["vehicleId"],
                int(d.get("timestamp", 0)),
                d.get("storedCodes", ""),
                d.get("pendingCodes", ""),
                d.get("rpm"),
                d.get("coolantTempC"),
                d.get("speedKmh"),
                d.get("shortTermFuelTrimPct"),
                d.get("longTermFuelTrimPct"),
                d.get("batteryVoltage"),
                im_int,
                d.get("imReadinessSummary", ""),
                d.get("aiDiagnosisSummary"),
                d.get("aiRecommendedParts"),
                1 if d.get("wasCleared") else 0,
            ),
        )

    for p in bundle.partsInventory:
        conn.execute(
            """
            INSERT OR REPLACE INTO parts_inventory (
                partNumber, name, category, quantity, lowStockThreshold, unitCost, notes
            ) VALUES (?, ?, ?, ?, ?, ?, ?)
            """,
            (
                p["partNumber"],
                p.get("name", ""),
                p.get("category", ""),
                int(p.get("quantity", 0)),
                int(p.get("lowStockThreshold", 1)),
                float(p.get("unitCost", 0.0)),
                p.get("notes", ""),
            ),
        )


@app.get("/api/health")
def health() -> Dict[str, Any]:
    return {"status": "ok", "app": "4Car Garage Server", "authRequired": bool(SYNC_TOKEN)}


@app.get("/api/sync", dependencies=[Depends(require_auth)])
def get_sync() -> Dict[str, Any]:
    with get_conn() as conn:
        return export_bundle(conn)


@app.post("/api/sync", dependencies=[Depends(require_auth)])
def post_sync(bundle: SyncBundle) -> Dict[str, Any]:
    with get_conn() as conn:
        merge_bundle(conn, bundle)
        conn.commit()
        return export_bundle(conn)


@app.put("/api/vehicles/{vehicle_id}", dependencies=[Depends(require_auth)])
def update_vehicle(vehicle_id: int, payload: Dict[str, Any]) -> Dict[str, Any]:
    now = int(time.time() * 1000)
    with get_conn() as conn:
        row = conn.execute("SELECT * FROM vehicles WHERE id = ?", (vehicle_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Vehicle not found")
        merged = dict(row)
        merged.update(payload)
        merged["updatedAt"] = now
        conn.execute(
            """
            UPDATE vehicles SET
                nickname=?, year=?, make=?, model=?, engine=?, vin=?,
                licensePlate=?, paintCode=?, trimCode=?, buildDate=?, gvwr=?,
                currentOdometer=?, obdMacAddress=?, diyNotes=?, isArchived=?, updatedAt=?
            WHERE id=?
            """,
            (
                merged["nickname"],
                int(merged["year"]),
                merged["make"],
                merged["model"],
                merged["engine"],
                merged.get("vin", ""),
                merged.get("licensePlate", ""),
                merged.get("paintCode", ""),
                merged.get("trimCode", ""),
                merged.get("buildDate", ""),
                merged.get("gvwr", ""),
                int(merged.get("currentOdometer", 0)),
                merged.get("obdMacAddress", ""),
                merged.get("diyNotes", ""),
                1 if merged.get("isArchived") else 0,
                now,
                vehicle_id,
            ),
        )
        conn.commit()
        return {"ok": True}


@app.post("/api/tasks/{task_id}/complete", dependencies=[Depends(require_auth)])
def complete_task(task_id: int, payload: Dict[str, Any]) -> Dict[str, Any]:
    now = int(time.time() * 1000)
    with get_conn() as conn:
        task = conn.execute("SELECT * FROM maintenance_tasks WHERE id = ?", (task_id,)).fetchone()
        if not task:
            raise HTTPException(status_code=404, detail="Task not found")
        odometer = int(payload.get("odometer") or task["lastCompletedOdometer"] or 0)
        parts_cost = float(payload.get("partsCost") or 0.0)
        notes = str(payload.get("notes") or "")

        conn.execute(
            "UPDATE maintenance_tasks SET lastCompletedDate=?, lastCompletedOdometer=?, snoozedUntilEpochMillis=NULL WHERE id=?",
            (now, odometer, task_id),
        )
        conn.execute(
            """
            INSERT INTO service_logs (vehicleId, taskId, taskTitle, completedDate, odometer, partsCost, notes)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """,
            (task["vehicleId"], task_id, task["title"], now, odometer, parts_cost, notes),
        )
        conn.execute(
            "UPDATE vehicles SET currentOdometer = MAX(currentOdometer, ?), updatedAt = ? WHERE id = ?",
            (odometer, now, task["vehicleId"]),
        )
        part_num = task["consumablePartNumber"]
        if part_num:
            qty_used = int(task["consumableQuantityUsed"] or 1)
            conn.execute(
                "UPDATE parts_inventory SET quantity = MAX(0, quantity - ?) WHERE partNumber = ?",
                (qty_used, part_num),
            )
        conn.commit()
        return {"ok": True}


@app.put("/api/inventory/{part_number}", dependencies=[Depends(require_auth)])
def update_inventory(part_number: str, payload: Dict[str, Any]) -> Dict[str, Any]:
    with get_conn() as conn:
        conn.execute(
            """
            INSERT OR REPLACE INTO parts_inventory (partNumber, name, category, quantity, lowStockThreshold, unitCost, notes)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """,
            (
                part_number,
                payload.get("name", part_number),
                payload.get("category", "General"),
                int(payload.get("quantity", 0)),
                int(payload.get("lowStockThreshold", 1)),
                float(payload.get("unitCost", 0.0)),
                payload.get("notes", ""),
            ),
        )
        conn.commit()
        return {"ok": True}


static_dir = Path(__file__).parent / "static"
app.mount("/static", StaticFiles(directory=static_dir), name="static")


@app.get("/")
def index() -> FileResponse:
    return FileResponse(static_dir / "index.html")

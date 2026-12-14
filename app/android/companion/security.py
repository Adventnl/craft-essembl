"""Owner-only administration and device authorization for the companion."""
import argparse
import base64
from contextlib import contextmanager
import hashlib
import json
import os
from pathlib import Path
import re
import secrets
import sqlite3
import stat
import time

from cryptography.exceptions import InvalidSignature, UnsupportedAlgorithm
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec

CLOCK_SKEW = 90
PAIR_TTL = 300
HEX_ID = r"[0-9a-f]{64}"
CODE = r"[0-9a-f]{32}"


def digest(value):
    return hashlib.sha256(value).hexdigest()


def verify(key_bytes, signature, message):
    try:
        key = serialization.load_der_public_key(key_bytes)
        if not isinstance(key, ec.EllipticCurvePublicKey) or not isinstance(key.curve, ec.SECP256R1):
            return False
        if key.public_bytes(serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo) != key_bytes:
            return False
        key.verify(signature, message, ec.ECDSA(hashes.SHA256()))
        return True
    except (ValueError, InvalidSignature, UnsupportedAlgorithm):
        return False


def decode(value, limit):
    if not isinstance(value, str) or len(value) > limit:
        raise ValueError("Invalid encoding")
    return base64.b64decode(value, validate=True)


def envelope(headers, path, payload, now):
    names = ("X-Device", "X-Timestamp", "X-Nonce", "X-Signature")
    values = [headers.get_all(name, []) for name in names]
    if any(len(field) != 1 for field in values):
        return None
    device, timestamp, nonce, encoded = (field[0] for field in values)
    if not (re.fullmatch(HEX_ID, device) and re.fullmatch(r"[1-9][0-9]{0,11}", timestamp)
            and re.fullmatch(CODE, nonce) and abs(now - int(timestamp)) <= CLOCK_SKEW):
        return None
    try:
        signature = decode(encoded, 104)
    except ValueError:
        return None
    message = f"fitting-room-v1\nPOST\n{path}\n{device}\n{timestamp}\n{nonce}\n{digest(payload)}".encode("ascii")
    return device, int(timestamp), nonce, signature, message


class Store:
    def __init__(self, directory):
        directory.mkdir(mode=0o700, exist_ok=True)
        info = directory.lstat()
        if not stat.S_ISDIR(info.st_mode) or info.st_uid != os.getuid() or info.st_mode & 0o077:
            raise ValueError("Companion state directory must be owner-only (chmod 700).")
        self.path = directory / "security.sqlite3"
        try:
            fd = os.open(self.path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
        except FileExistsError:
            info = self.path.lstat()
            if not stat.S_ISREG(info.st_mode) or info.st_uid != os.getuid() or info.st_mode & 0o077:
                raise ValueError("Companion database must be owner-only (chmod 600).")
        else:
            os.close(fd)
        with self.transaction() as db:
            db.execute("CREATE TABLE IF NOT EXISTS pairing (id INTEGER PRIMARY KEY CHECK(id=1), hash TEXT, expires INTEGER)")
            db.execute("CREATE TABLE IF NOT EXISTS devices (id TEXT PRIMARY KEY, key BLOB, paired INTEGER, revoked INTEGER)")
            db.execute("CREATE TABLE IF NOT EXISTS nonces (device TEXT, nonce TEXT, expires INTEGER, PRIMARY KEY(device, nonce))")
            db.execute("CREATE INDEX IF NOT EXISTS nonce_expiration ON nonces(expires)")
            db.execute("CREATE TABLE IF NOT EXISTS usage (device TEXT, at INTEGER, route TEXT)")
            db.execute("CREATE INDEX IF NOT EXISTS usage_time ON usage(at)")
            db.execute("CREATE TABLE IF NOT EXISTS shutdown (id INTEGER PRIMARY KEY CHECK(id=1))")
            db.execute("CREATE TABLE IF NOT EXISTS throttle (minute INTEGER PRIMARY KEY, attempts INTEGER)")

    @contextmanager
    def transaction(self):
        db = sqlite3.connect(self.path, isolation_level="IMMEDIATE", timeout=5)
        try:
            with db:
                db.execute("BEGIN IMMEDIATE")
                yield db
        finally:
            db.close()

    def issue(self, now):
        code = secrets.token_hex(16)
        with self.transaction() as db:
            db.execute("INSERT OR REPLACE INTO pairing VALUES (1, ?, ?)", (digest(code.encode()), now + PAIR_TTL))
        return code

    def pair(self, code, key, request, now):
        device, _, _, signature, message = request
        with self.transaction() as db:
            minute = now // 60
            db.execute("DELETE FROM throttle WHERE minute < ?", (minute,))
            attempts = db.execute(
                "INSERT INTO throttle VALUES (?, 1) ON CONFLICT(minute) DO UPDATE SET attempts=attempts+1 RETURNING attempts",
                (minute,),
            ).fetchone()[0]
            if attempts > 30:
                return 429
            pending = db.execute("SELECT hash FROM pairing WHERE id=1 AND expires > ?", (now,)).fetchone()
            if not pending or not secrets.compare_digest(pending[0], digest(code.encode())):
                return 401
            if digest(key) != device or not verify(key, signature, message):
                return 401
            db.execute("INSERT OR REPLACE INTO devices VALUES (?, ?, ?, NULL)", (device, key, now))
            db.execute("DELETE FROM pairing WHERE id=1")
            return 200

    def active_key(self, device):
        with self.transaction() as db:
            row = db.execute("SELECT key FROM devices WHERE id=? AND revoked IS NULL", (device,)).fetchone()
        return row[0] if row else None

    def admit(self, request, path, now, per_minute, per_day, slot):
        device, timestamp, nonce, _, _ = request
        with self.transaction() as db:
            if abs(now - timestamp) > CLOCK_SKEW or not db.execute(
                "SELECT 1 FROM devices WHERE id=? AND revoked IS NULL", (device,),
            ).fetchone():
                return 401
            db.execute("DELETE FROM nonces WHERE expires < ?", (now,))
            added = db.execute("INSERT OR IGNORE INTO nonces VALUES (?, ?, ?)", (device, nonce, timestamp + CLOCK_SKEW))
            if not added.rowcount:
                return 401
            if path == "/status":
                return 200 if slot else 429
            if db.execute("SELECT 1 FROM shutdown").fetchone():
                return 503
            db.execute("DELETE FROM usage WHERE at <= ?", (now - 86400,))
            minute, day = db.execute(
                "SELECT count(CASE WHEN at > ? THEN 1 END), count(*) FROM usage", (now - 60,),
            ).fetchone()
            if not slot or minute >= per_minute or day >= per_day:
                return 429
            db.execute("INSERT INTO usage VALUES (?, ?, ?)", (device, now, path))
            return 200

    def revoke(self, device, now):
        with self.transaction() as db:
            revoked = db.execute("UPDATE devices SET revoked=? WHERE id=? AND revoked IS NULL", (now, device))
            if revoked.rowcount:
                db.execute("DELETE FROM pairing WHERE id=1")
            return bool(revoked.rowcount)

    def set_shutdown(self, disabled):
        with self.transaction() as db:
            if disabled:
                db.execute("INSERT OR IGNORE INTO shutdown VALUES (1)")
            else:
                db.execute("DELETE FROM shutdown")

    def report(self, now):
        with self.transaction() as db:
            return {
                "ai_enabled": not bool(db.execute("SELECT 1 FROM shutdown").fetchone()),
                "devices": [dict(id=device, paired_at=paired, revoked_at=revoked)
                            for device, paired, revoked in db.execute("SELECT id, paired, revoked FROM devices")],
                "requests_last_24h": [dict(device=device, route=route, count=count) for device, route, count in
                                      db.execute("SELECT device, route, count(*) FROM usage WHERE at > ? GROUP BY device, route",
                                                 (now - 86400,))],
            }


def default_store():
    return Store(Path(os.environ.get("FITTING_ROOM_STATE", Path.home() / ".fitting-room")).absolute())


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=("pair", "status", "revoke", "disable", "enable"))
    parser.add_argument("device", nargs="?")
    args = parser.parse_args()
    if args.command == "revoke":
        if not args.device or not re.fullmatch(HEX_ID, args.device):
            parser.error("revoke requires the full device ID from status")
    elif args.device:
        parser.error("only revoke accepts a device ID")
    store, now = default_store(), int(time.time())
    if args.command == "pair":
        print(store.issue(now))
    elif args.command == "status":
        print(json.dumps(store.report(now), indent=2))
    elif args.command == "revoke":
        if not store.revoke(args.device, now):
            raise SystemExit("No active device with that ID.")
    else:
        store.set_shutdown(args.command == "disable")

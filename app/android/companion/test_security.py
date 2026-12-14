import base64
from datetime import datetime, timedelta, timezone
from concurrent.futures import ThreadPoolExecutor
import http.client
import json
import ipaddress
from pathlib import Path
import secrets
import ssl
import tempfile
from threading import Event, Thread
import time
import unittest
from unittest.mock import patch

from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec

from security import PAIR_TTL, Store, digest
from server import Companion, InvalidPhoto, decode_photo


class Device:
    def __init__(self):
        self.key = ec.generate_private_key(ec.SECP256R1())
        self.public = self.key.public_key().public_bytes(
            serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo,
        )
        self.id = digest(self.public)

    def signed(self, path, value, timestamp=None, nonce=None, device=None):
        body = json.dumps(value).encode()
        timestamp = int(time.time()) if timestamp is None else timestamp
        nonce = secrets.token_hex(16) if nonce is None else nonce
        device = self.id if device is None else device
        message = f"fitting-room-v1\nPOST\n{path}\n{device}\n{timestamp}\n{nonce}\n{digest(body)}".encode()
        signature = self.key.sign(message, ec.ECDSA(hashes.SHA256()))
        headers = {
            "Content-Type": "application/json",
            "X-Device": device, "X-Timestamp": str(timestamp), "X-Nonce": nonce,
            "X-Signature": base64.b64encode(signature).decode(),
        }
        return body, headers

    def pairing(self, code, public=None):
        return self.signed("/pair", {"code": code, "key": base64.b64encode(public or self.public).decode()})


class CompanionSecurityTest(unittest.TestCase):
    image = {"image": "/9j/"}

    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.directory = Path(temp.name) / "state"
        self.store = Store(self.directory)
        self.server = Companion(self.store, "/unused", ("127.0.0.1", 0), concurrency=1, per_minute=3, per_day=5)
        thread = Thread(target=self.server.serve_forever, kwargs={"poll_interval": 0.01}, daemon=True)
        thread.start()
        self.addCleanup(self.server.server_close)
        self.addCleanup(thread.join, 3)
        self.addCleanup(self.server.shutdown)
        self.model = self.enterContext(patch("server.run_inference", return_value={"ok": True}))
        self.phone = Device()
        self.copy = Device()

    def post(self, path, request):
        body, headers = request
        conn = http.client.HTTPConnection("127.0.0.1", self.server.server_port, timeout=4)
        try:
            conn.request("POST", path, body, headers)
            response = conn.getresponse()
            response.read()
            return response.status
        finally:
            conn.close()

    def pair(self, device=None):
        code = self.store.issue(int(time.time()))
        self.assertEqual(self.post("/pair", (device or self.phone).pairing(code)), 200)
        return code

    def test_unregistered_copied_app_and_legacy_token(self):
        self.pair()
        self.assertEqual(self.post("/check", self.copy.signed("/check", self.image)), 401)
        self.assertEqual(self.post("/check", self.copy.signed("/check", self.image, device=self.phone.id)), 401)
        self.assertEqual(self.post("/check", (b"{}", {"Authorization": "Bearer old-token"})), 401)
        self.model.assert_not_called()

    def test_pair_code_expiration_single_use_and_proof(self):
        expired = self.store.issue(int(time.time()) - PAIR_TTL)
        self.assertEqual(self.post("/pair", self.phone.pairing(expired)), 401)
        code = self.store.issue(int(time.time()))
        self.assertEqual(self.post("/pair", self.copy.pairing(code, self.phone.public)), 401)
        with ThreadPoolExecutor(2) as pool:
            statuses = list(pool.map(lambda device: self.post("/pair", device.pairing(code)), (self.phone, self.copy)))
        self.assertEqual(sorted(statuses), [200, 401])
        self.assertEqual(self.post("/pair", self.phone.pairing(code)), 401)
        self.model.assert_not_called()

    def test_signature_binds_endpoint_body_time_and_nonce(self):
        self.pair()
        body, headers = self.phone.signed("/check", self.image)
        self.assertEqual(self.post("/label", (body, headers)), 401)
        self.assertEqual(self.post("/check", (b'{"image":"tampered"}', headers)), 401)
        self.assertEqual(self.post("/check", (body, dict(headers, **{"X-Nonce": "ab" * 16}))), 401)
        self.assertEqual(self.post("/check", (body, dict(headers, **{"X-Timestamp": str(int(headers["X-Timestamp"]) + 1)}))), 401)
        for offset in (-180, 180):
            request = self.phone.signed("/check", self.image, timestamp=int(time.time()) + offset)
            self.assertEqual(self.post("/check", request), 401)
        self.assertEqual(self.post("/check", (body, headers)), 200)
        self.assertEqual(self.post("/check", (body, headers)), 401)
        self.model.assert_called_once()

    def test_persistence_replay_and_revocation(self):
        self.pair()
        request = self.phone.signed("/label", self.image)
        self.assertEqual(self.post("/label", request), 200)
        admin = Store(self.directory)
        self.server.store = Store(self.directory)
        self.assertEqual(self.post("/label", request), 401)
        self.assertEqual(self.post("/label", self.phone.signed("/label", self.image)), 200)
        pending = admin.issue(int(time.time()))
        self.assertTrue(admin.revoke(self.phone.id, int(time.time())))
        self.assertEqual(self.post("/pair", self.phone.pairing(pending)), 401)
        self.assertEqual(self.post("/label", self.phone.signed("/label", self.image)), 401)
        self.assertEqual(self.model.call_count, 2)

    def test_concurrency_limits_shutdown_and_monitoring(self):
        self.pair()
        started, finish = Event(), Event()

        def inference(*_):
            started.set()
            finish.wait(3)
            return {"ok": True}

        self.model.side_effect = inference
        with ThreadPoolExecutor(1) as pool:
            pending = pool.submit(self.post, "/check", self.phone.signed("/check", self.image))
            try:
                self.assertTrue(started.wait(2))
                self.assertEqual(self.post("/check", self.phone.signed("/check", self.image)), 429)
            finally:
                finish.set()
            self.assertEqual(pending.result(), 200)
        self.store.set_shutdown(True)
        self.assertEqual(self.post("/check", self.phone.signed("/check", self.image)), 503)
        self.store.set_shutdown(False)
        for _ in range(2):
            self.assertEqual(self.post("/check", self.phone.signed("/check", self.image)), 200)
        self.assertEqual(self.post("/check", self.phone.signed("/check", self.image)), 429)
        self.server.per_minute = 10
        for _ in range(2):
            self.assertEqual(self.post("/check", self.phone.signed("/check", self.image)), 200)
        self.assertEqual(self.post("/check", self.phone.signed("/check", self.image)), 429)
        self.assertEqual(self.model.call_count, 5)
        self.assertEqual(self.store.report(int(time.time()))["requests_last_24h"], [
            {"device": self.phone.id, "route": "/check", "count": 5},
        ])

    def test_input_validation_and_public_transport(self):
        self.pair()
        for body in ([], {"image": None}, {"image": "test", "tool": "unknown"}):
            self.assertEqual(self.post("/inspect", self.phone.signed("/inspect", body)), 400)
        self.assertEqual(self.post("/pair", self.phone.signed("/pair", {"code": "x" * 2000})), 413)
        with self.assertRaisesRegex(ValueError, "TLS"):
            Companion(self.store, "/unused", ("0.0.0.0", 0))
        with self.assertRaises(InvalidPhoto):
            decode_photo(self.image["image"])
        self.model.assert_not_called()

    def test_current_android_ideas_payload(self):
        self.pair()
        profile = {key: [] for key in ("styles", "colors", "fits", "silhouettes", "avoids")}
        idea = {
            "profile": profile, "look_feedback": [], "occasion": "Everyday", "weather": "Mild", "pin": "1",
            "wardrobe": [{"id": "1", "name": "Shirt", "category": "Tops", "color": "Blue", "occasion": "",
                          "brand": "", "fit": "", "warmth": "", "formal": False, "tags": [], "favorite": False,
                          "appearance": "Linen weave"}],
        }
        self.assertEqual(self.post("/ideas", self.phone.signed("/ideas", idea)), 200)
        idea["wardrobe"][0]["formal"] = "invalid"
        self.assertEqual(self.post("/ideas", self.phone.signed("/ideas", idea)), 400)
        self.model.assert_called_once()

    def test_tls_rejects_plaintext_and_requires_trust(self):
        key = ec.generate_private_key(ec.SECP256R1())
        name = x509.Name([x509.NameAttribute(x509.NameOID.COMMON_NAME, "Local TLS fixture")])
        now = datetime.now(timezone.utc)
        certificate = (x509.CertificateBuilder().subject_name(name).issuer_name(name).public_key(key.public_key())
                       .serial_number(x509.random_serial_number()).not_valid_before(now - timedelta(minutes=1))
                       .not_valid_after(now + timedelta(minutes=5)).add_extension(x509.SubjectAlternativeName(
                           [x509.IPAddress(ipaddress.ip_address("127.0.0.1"))]), critical=False)
                       .sign(key, hashes.SHA256()))
        certificate_path = self.directory / "test.crt"
        certificate_path.write_bytes(certificate.public_bytes(serialization.Encoding.PEM))
        key_path = self.directory / "test.key"
        key_path.write_bytes(key.private_bytes(serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8,
                                               serialization.NoEncryption()))
        tls = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        tls.minimum_version = ssl.TLSVersion.TLSv1_2
        tls.load_cert_chain(certificate_path, key_path)
        self.server.tls = tls
        with self.assertRaises(OSError):
            self.post("/check", self.phone.signed("/check", self.image))
        for context, trusted in (
            (ssl.create_default_context(), False),
            (ssl.create_default_context(cafile=str(certificate_path)), True),
        ):
            conn = http.client.HTTPSConnection("127.0.0.1", self.server.server_port, context=context, timeout=3)
            try:
                if trusted:
                    body, headers = self.phone.pairing(self.store.issue(int(time.time())))
                    conn.request("POST", "/pair", body, headers)
                    with conn.getresponse() as response:
                        self.assertEqual(response.status, 200)
                        response.read()
                else:
                    with self.assertRaises(ssl.SSLCertVerificationError):
                        conn.connect()
            finally:
                conn.close()

    def test_concurrent_replay_admits_once(self):
        self.pair()
        request = self.phone.signed("/check", self.image)
        with ThreadPoolExecutor(2) as pool:
            statuses = list(pool.map(lambda _: self.post("/check", request), range(2)))
        self.assertEqual(sorted(statuses), [200, 401])
        self.model.assert_called_once()


if __name__ == "__main__":
    unittest.main()

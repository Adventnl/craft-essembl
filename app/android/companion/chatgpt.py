"""Sign in with ChatGPT on the companion host."""
import base64
from contextlib import contextmanager
import fcntl
import hashlib
from http.client import HTTPException, HTTPSConnection
from http.server import BaseHTTPRequestHandler, HTTPServer
import json
import os
from pathlib import Path
import re
import secrets
import ssl
import sys
import tempfile
import time
from urllib.error import HTTPError
from urllib.parse import parse_qs, urlencode, urlsplit
from urllib.request import HTTPSHandler, HTTPRedirectHandler, Request, build_opener
import uuid
import webbrowser

import jwt

ISSUER = "https://auth.openai.com"
RESOURCE = "https://api.openai.com/v1"
TOKEN_ENDPOINT = ISSUER + "/api/accounts/oauth/token"
REVOKE_ENDPOINT = ISSUER + "/api/accounts/oauth/revoke"
APP_NAME = "Fitting Room"
SCOPES = "openid profile email offline_access resource.invoke chatgpt.tokens.use.direct"
PLAN_SCOPES = {"resource.invoke", "chatgpt.tokens.use.direct"}
CLIENT_ID = re.compile(r"oaiapp_[a-zA-Z0-9_-]{1,200}")
SIGN_IN_MESSAGE = "On your Mac, sign in to ChatGPT for Fitting Room and allow plan usage."


class SignInRequired(Exception):
    pass


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


class OpenAIConnection(HTTPSConnection):
    def connect(self):
        # Retry a dropped TLS handshake before sending a single-use code or refresh token.
        for delay in (0.2, 0.5, 1, None):
            try:
                return super().connect()
            except ssl.SSLEOFError:
                if self.sock is not None:
                    self.sock.close()
                    self.sock = None
                if delay is None:
                    raise
                time.sleep(delay)


class OpenAIHTTPS(HTTPSHandler):
    def https_open(self, request):
        return self.do_open(OpenAIConnection, request, context=self._context)


def request_json(url, form=None):
    headers = {"Accept": "application/json"}
    request = Request(url, data=urlencode(form).encode() if form is not None else None, headers=headers)
    try:
        with build_opener(OpenAIHTTPS(), NoRedirect()).open(request, timeout=10) as response:
            payload = response.read(1_000_001)
            if len(payload) > 1_000_000:
                raise ValueError("OpenAI response exceeded its limit.")
            return json.loads(payload) if payload else None
    except HTTPException as error:
        raise OSError("OpenAI connection closed unexpectedly.") from error


def read(path):
    try:
        return json.loads(path.read_text())
    except FileNotFoundError:
        return {}


def write(path, data):
    with tempfile.NamedTemporaryFile(mode="w", dir=path.parent, delete=False) as file:
        temporary = Path(file.name)
        try:
            json.dump(data, file)
            file.flush()
            os.fsync(file.fileno())
            temporary.replace(path)
        finally:
            temporary.unlink(missing_ok=True)


def token_record(payload, previous=None):
    scopes = payload.get("scope", "").split()
    if not PLAN_SCOPES.issubset(scopes):
        raise SignInRequired("Allow Fitting Room to use your ChatGPT plan during sign-in.")
    if (payload.get("token_type", "").lower() != "bearer"
            or not all(isinstance(payload.get(key), str) and payload[key]
                       for key in ("access_token", "refresh_token"))
            or type(payload.get("expires_in")) is not int or payload["expires_in"] <= 0):
        raise ValueError("OpenAI returned an incomplete token response.")
    record = dict(previous or {})
    record.update(access_token=payload["access_token"], refresh_token=payload["refresh_token"],
                  scopes=scopes, expires_at=time.time() + payload["expires_in"])
    return record


class ChatGPTPlan:
    def __init__(self, directory):
        self.directory = directory
        self.path = directory / "chatgpt.json"

    @contextmanager
    def locked(self):
        self.directory.mkdir(mode=0o700, parents=True, exist_ok=True)
        fd = os.open(self.directory / "chatgpt.lock", os.O_RDWR | os.O_CREAT, 0o600)
        with os.fdopen(fd, "rb") as file:
            fcntl.flock(file, fcntl.LOCK_EX)
            yield

    def credentials(self):
        with self.locked():
            record = read(self.path)
            if not record.get("refresh_token") or not PLAN_SCOPES.issubset(record.get("scopes", [])):
                raise SignInRequired(SIGN_IN_MESSAGE)
            if record["expires_at"] > time.time() + 90:
                return record
            try:
                payload = request_json(TOKEN_ENDPOINT, {
                    "grant_type": "refresh_token", "client_id": record["client_id"],
                    "refresh_token": record["refresh_token"], "resource": RESOURCE,
                })
                updated = token_record(payload, record)
            except HTTPError as error:
                if error.code in (400, 401, 403):
                    raise SignInRequired(SIGN_IN_MESSAGE) from error
                raise
            write(self.path, updated)
            return updated

    def sign_out(self):
        with self.locked():
            record = read(self.path)
            if not record.get("refresh_token"):
                return
            request_json(REVOKE_ENDPOINT, {"token": record["refresh_token"], "token_type_hint": "refresh_token",
                                           "client_id": record["client_id"]})
            write(self.path, {key: record[key] for key in ("client_id", "subject")})

    def sign_in(self):
        with self.locked():
            previous = read(self.path)
            host_path = self.directory / "chatgpt-host.json"
            host_id = read(host_path).get("id")
            if not host_id:
                host_id = f"urn:uuid:{uuid.uuid4()}"
                write(host_path, {"id": host_id})

        state, nonce, verifier = (secrets.token_urlsafe(32) for _ in range(3))
        challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).decode().rstrip("=")
        result = None
        failure = None

        def exchange(query):
            if query.get("error"):
                raise SignInRequired("ChatGPT sign-in was declined. Start sign-in again when ready.")
            client = query.get("client_id", previous.get("client_id", ""))
            if not CLIENT_ID.fullmatch(client) or (previous.get("client_id") and client != previous["client_id"]):
                raise ValueError("OpenAI did not return the expected Fitting Room client.")
            code = query.get("code")
            if not code:
                raise ValueError("OpenAI did not return an authorization code.")
            payload = request_json(TOKEN_ENDPOINT, {
                "grant_type": "authorization_code", "client_id": client, "code": code,
                "code_verifier": verifier, "redirect_uri": redirect, "resource": RESOURCE,
            })
            id_token = payload["id_token"]
            keys = jwt.PyJWKSet.from_dict(request_json(ISSUER + "/.well-known/jwks.json"))
            key = keys[jwt.get_unverified_header(id_token)["kid"]]
            claims = jwt.decode(id_token, key.key, algorithms=["RS256"], issuer=ISSUER, audience=client,
                                options={"require": ["sub", "exp", "iat", "nonce"]})
            if claims["nonce"] != nonce or previous.get("subject", claims["sub"]) != claims["sub"]:
                raise ValueError("The ChatGPT sign-in did not match this session.")
            record = token_record(payload, {"client_id": client, "subject": claims["sub"]})
            with self.locked():
                current = read(self.path)
                if (current.get("client_id") != previous.get("client_id")
                        or current.get("subject") != previous.get("subject")
                        or bool(current.get("refresh_token")) != bool(previous.get("refresh_token"))):
                    raise ValueError("The active ChatGPT connection changed. Start sign-in again.")
                write(self.path, record)
            return True

        class Callback(BaseHTTPRequestHandler):
            def setup(self):
                super().setup()
                self.connection.settimeout(3)

            def do_GET(self):
                nonlocal result, failure
                url = urlsplit(self.path)
                try:
                    params = parse_qs(url.query, max_num_fields=24) if url.path == "/auth/callback" else {}
                except ValueError:
                    params = {}
                if not all(len(values) == 1 for values in params.values()) or params.get("state") != [state]:
                    self.send_error(400, "Invalid Fitting Room sign-in callback")
                    return
                try:
                    result = exchange({key: value[0] for key, value in params.items()})
                    status, message = 200, "Fitting Room is connected to your ChatGPT plan. You can close this tab."
                except SignInRequired as error:
                    failure = str(error)
                    status, message = 403, failure
                except (OSError, KeyError, ValueError, jwt.PyJWTError, TypeError) as error:
                    detail = f"HTTP {error.code}" if isinstance(error, HTTPError) else type(error).__name__
                    print(f"Fitting Room sign-in failed ({detail}).", file=sys.stderr, flush=True)
                    failure = "Fitting Room couldn’t finish sign-in. Start sign-in again on your Mac."
                    status, message = 502, failure
                self.send_response(status)
                self.send_header("Content-Type", "text/plain; charset=utf-8")
                self.send_header("Cache-Control", "no-store")
                self.send_header("Referrer-Policy", "no-referrer")
                self.end_headers()
                try:
                    self.wfile.write(message.encode())
                except OSError:
                    pass

            def log_message(self, _format, *_args):
                pass

        with HTTPServer(("127.0.0.1", 0), Callback) as server:
            redirect = f"http://127.0.0.1:{server.server_port}/auth/callback"
            query = {"client_id": previous.get("client_id", "dynamic_agent_client"),
                     "ext_agent_host_id": host_id, "response_type": "code", "redirect_uri": redirect,
                     "scope": SCOPES, "resource": RESOURCE, "state": state, "nonce": nonce,
                     "code_challenge_method": "S256", "code_challenge": challenge}
            if not previous.get("client_id"):
                query["agent_name_hint"] = APP_NAME
            print("Opening ChatGPT to authorize Fitting Room.", flush=True)
            if not webbrowser.open(ISSUER + "/api/accounts/authorize?" + urlencode(query)):
                raise SignInRequired("Couldn’t open your browser. Open it and start sign-in again.")
            deadline = time.monotonic() + 600
            server.timeout = 1
            while not result and not failure and time.monotonic() < deadline:
                server.handle_request()
        if not result:
            raise SignInRequired(failure or "ChatGPT sign-in timed out. Start sign-in again.")


if __name__ == "__main__":
    import argparse
    from security import default_store

    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=("sign-in", "sign-out"))
    plan = ChatGPTPlan(default_store().path.parent)
    try:
        if parser.parse_args().action == "sign-in":
            plan.sign_in()
            print("Fitting Room is connected to your ChatGPT plan.")
        else:
            plan.sign_out()
            print("Fitting Room signed out of ChatGPT.")
    except SignInRequired as error:
        parser.exit(1, f"{error}\n")
    except (OSError, ValueError):
        parser.exit(1, "Couldn’t reach ChatGPT. Check your connection and try again.\n")

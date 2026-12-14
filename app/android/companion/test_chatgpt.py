import json
from pathlib import Path
import tempfile
from threading import Thread
import time
import unittest
from unittest.mock import patch
from urllib.error import HTTPError
from urllib.parse import parse_qs, urlencode, urlsplit
from urllib.request import urlopen

import jwt
from cryptography.hazmat.primitives.asymmetric import rsa

from chatgpt import ChatGPTPlan, ISSUER, SCOPES, SignInRequired, TOKEN_ENDPOINT, read, write


class ChatGPTPlanTest(unittest.TestCase):
    def setUp(self):
        directory = self.enterContext(tempfile.TemporaryDirectory())
        self.plan = ChatGPTPlan(Path(directory))
        self.client_id = "oaiapp_fitting_test"
        self.key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
        self.requested = {}
        self.callback_status = None

    def authorize(self, url):
        self.requested = {name: values[0] for name, values in parse_qs(urlsplit(url).query).items()}
        params = {"state": self.requested["state"], "client_id": self.client_id, "code": "test-code"}

        def callback():
            try:
                with urlopen(self.requested["redirect_uri"] + "?" + urlencode(params), timeout=3) as reply:
                    self.callback_status = reply.status
            except HTTPError as error:
                self.callback_status = error.code
                error.close()

        thread = Thread(target=callback)
        thread.start()
        self.addCleanup(thread.join, 3)
        return True

    def exchange(self, url, form=None, scope=SCOPES, nonce=None):
        if url != TOKEN_ENDPOINT:
            key = json.loads(jwt.algorithms.RSAAlgorithm.to_jwk(self.key.public_key()))
            return {"keys": [{**key, "kid": "test-key"}]}
        self.assertEqual(form["client_id"], self.client_id)
        self.assertEqual(form["code"], "test-code")
        self.assertEqual(form["redirect_uri"], self.requested["redirect_uri"])
        now = int(time.time())
        token = jwt.encode({"iss": ISSUER, "aud": self.client_id, "iat": now, "exp": now + 60,
                            "sub": "test-user", "nonce": nonce or self.requested["nonce"]},
                           self.key, algorithm="RS256", headers={"kid": "test-key"})
        return {"access_token": "test-access", "refresh_token": "test-refresh", "id_token": token,
                "token_type": "Bearer", "scope": scope, "expires_in": 3600}

    def test_dynamic_registration_and_plan_scope(self):
        with patch("chatgpt.webbrowser.open", self.authorize), patch("chatgpt.request_json", self.exchange):
            self.plan.sign_in()
            credentials = self.plan.credentials()
            self.assertEqual(credentials["client_id"], self.client_id)
            self.assertEqual(credentials["access_token"], "test-access")
            self.assertEqual(self.plan.path.stat().st_mode & 0o777, 0o600)
            self.assertEqual(self.requested["client_id"], "dynamic_agent_client")
            self.assertEqual(self.requested["agent_name_hint"], "Fitting Room")
            host_id = self.requested["ext_agent_host_id"]
            self.plan.sign_in()
            self.assertEqual(self.requested["client_id"], self.client_id)
            self.assertNotIn("agent_name_hint", self.requested)
            self.assertEqual(self.requested["ext_agent_host_id"], host_id)

    def test_refuses_identity_only_grant_and_invalid_nonce(self):
        with patch("chatgpt.webbrowser.open", self.authorize):
            with patch("chatgpt.request_json", lambda *args: self.exchange(*args, scope="openid email")):
                with self.assertRaisesRegex(SignInRequired, "Allow Fitting Room"):
                    self.plan.sign_in()
            with patch("chatgpt.request_json", lambda *args: self.exchange(*args, nonce="wrong-nonce")):
                with self.assertRaises(SignInRequired):
                    self.plan.sign_in()
        self.assertFalse(self.plan.path.exists())

    def test_refresh_replaces_rotating_tokens(self):
        original = {"client_id": self.client_id, "subject": "test-user", "access_token": "expired",
                    "refresh_token": "first", "scopes": SCOPES.split(), "expires_at": 0}
        write(self.plan.path, original)
        new = {"access_token": "new", "refresh_token": "second", "token_type": "Bearer",
               "scope": SCOPES, "expires_in": 3600}
        with patch("chatgpt.request_json", return_value=new) as post:
            self.assertEqual(self.plan.credentials()["access_token"], "new")
            self.assertEqual(read(self.plan.path)["refresh_token"], "second")
            self.assertEqual(post.call_args.args[1]["refresh_token"], "first")
            self.assertEqual(self.plan.credentials()["access_token"], "new")
            post.assert_called_once()

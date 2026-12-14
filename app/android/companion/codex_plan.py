"""Run a single structured Codex turn with Fitting Room's ChatGPT authorization."""
from contextlib import closing
import json
import os
from pathlib import Path
import selectors
import subprocess
import tempfile
import time

from chatgpt import APP_NAME, RESOURCE, SignInRequired, SIGN_IN_MESSAGE

MAX_EVENT = 2_000_000
MAX_ANSWER = 65_536
PROVIDER = "openai_chatgpt_plan"


class AssistantUnavailable(Exception):
    pass


class UsageLimit(Exception):
    pass


def check_error(error):
    info = error.get("codexErrorInfo")
    if info == "usageLimitExceeded":
        raise UsageLimit
    if info == "unauthorized":
        raise SignInRequired(SIGN_IN_MESSAGE)
    details = info.values() if isinstance(info, dict) else ()
    for value in details:
        if isinstance(value, dict):
            status = value.get("httpStatusCode")
            if status == 429:
                raise UsageLimit
            if status in (401, 403):
                raise SignInRequired(SIGN_IN_MESSAGE)
    raise AssistantUnavailable


def read_messages(stream, deadline):
    buffer = b""
    with selectors.DefaultSelector() as selector:
        selector.register(stream, selectors.EVENT_READ)
        while (remaining := deadline - time.monotonic()) > 0 and selector.select(remaining):
            data = os.read(stream.fileno(), 65536)
            if not data:
                break
            lines = (buffer + data).split(b"\n")
            buffer = lines.pop()
            for line in lines:
                if len(line) > MAX_EVENT:
                    raise AssistantUnavailable
                if line:
                    yield json.loads(line)
            if len(buffer) > MAX_EVENT:
                raise AssistantUnavailable
    raise AssistantUnavailable


def structured_turn(process, prompt, images, schema, directory, model):
    def send(method, params, request_id=None, **result):
        message = {"jsonrpc": "2.0"}
        if request_id is not None:
            message["id"] = request_id
        if method:
            message.update(method=method, params=params)
        message.update(result)
        process.stdin.write(json.dumps(message).encode() + b"\n")
        process.stdin.flush()

    send("initialize", {"clientInfo": {"name": APP_NAME, "title": APP_NAME, "version": "1.0.0"}}, 1)
    thread_id, turn_id = None, None
    answer = None
    with closing(read_messages(process.stdout, time.monotonic() + 115)) as messages:
        for message in messages:
            method, request_id = message.get("method"), message.get("id")
            params = message.get("params", {})
            if method and request_id is not None:
                send(None, None, request_id, error={"code": -32601, "message": "Tools are disabled."})
            elif request_id == 1:
                if "result" not in message:
                    check_error(message.get("error", {}))
                send("initialized", {})
                send("thread/start", {"approvalPolicy": "never", "sandbox": "read-only", "cwd": str(directory),
                                      "model": model, "modelProvider": PROVIDER, "ephemeral": True}, 2)
            elif request_id == 2:
                if "result" not in message:
                    check_error(message.get("error", {}))
                thread_id = message["result"]["thread"]["id"]
                inputs = [{"type": "text", "text": prompt}, *images]
                send("turn/start", {"threadId": thread_id, "effort": "low", "input": inputs,
                                    "outputSchema": schema}, 3)
            elif request_id == 3:
                if "result" not in message:
                    check_error(message.get("error", {}))
                turn_id = message["result"]["turn"]["id"]
            elif thread_id and params.get("threadId") == thread_id:
                if method == "item/completed" and params.get("turnId") == turn_id:
                    item = params["item"]
                    if item.get("type") == "agentMessage":
                        answer = item["text"]
                elif method == "turn/completed" and params["turn"]["id"] == turn_id:
                    turn = params["turn"]
                    if turn.get("status") != "completed":
                        check_error(turn.get("error") or {})
                    if answer is None or len(answer.encode()) > MAX_ANSWER:
                        raise AssistantUnavailable
                    return json.loads(answer)
    raise AssistantUnavailable


def run_codex(cli, access_token, prompt, photos, schema):
    with tempfile.TemporaryDirectory(prefix="fitting-room-") as temp:
        directory = Path(temp)
        codex_directory = directory / "codex"
        codex_directory.mkdir()
        inputs = []
        for index, photo in enumerate(photos):
            image = directory / f"photo-{index + 1}.jpg"
            image.write_bytes(photo)
            inputs.append({"type": "localImage", "path": str(image)})
        command = [
            cli, "app-server", "--listen", "stdio://", "--disable", "shell_tool", "--disable", "plugins",
            "--disable", "remote_plugin", "--enable", "skip_host_skill_discovery",
            "-c", 'web_search="disabled"',
            "-c", f'model_provider="{PROVIDER}"',
            "-c", f'model_providers.{PROVIDER}.name="ChatGPT plan"',
            "-c", f'model_providers.{PROVIDER}.base_url="{RESOURCE}"',
            "-c", f'model_providers.{PROVIDER}.env_key="FITTING_ROOM_ACCESS_TOKEN"',
            "-c", f'model_providers.{PROVIDER}.wire_api="responses"',
            "-c", f'model_providers.{PROVIDER}.requires_openai_auth=false',
            "-c", f'model_providers.{PROVIDER}.supports_websockets=false',
            "-c", f'model_providers.{PROVIDER}.request_max_retries=0',
            "-c", f'model_providers.{PROVIDER}.stream_max_retries=0',
        ]
        environment = {"PATH": os.defpath, "CODEX_HOME": str(codex_directory), "FITTING_ROOM_ACCESS_TOKEN": access_token}
        if path := os.environ.get("PATH"):
            environment["PATH"] = path
        model = os.environ.get("FITTING_ROOM_MODEL", "gpt-6.1-sol")
        with subprocess.Popen(command, cwd=directory, env=environment, stdin=subprocess.PIPE,
                              stdout=subprocess.PIPE, stderr=subprocess.DEVNULL) as process:
            try:
                return structured_turn(process, prompt, inputs, schema, directory, model)
            finally:
                if process.poll() is None:
                    process.kill()

#!/usr/bin/env python3
"""Production pipeline check: LLM -> phone workspace (MCP) -> tests -> git sync state.

Run after pairing a fresh Share ID through the session daemon.
Writes the ai-adventure source into ai-adventure/ inside the paired phone
workspace via file_edit, verifies with file_tree/code_grep, runs the core
tests in the disposable compute runtime, and reports git state.
Push to GitHub stays on the server shell (gh auth there); no token ever
enters the phone workspace or the compute runtime.
"""
import json
import socket
import subprocess
import hashlib
import sys
from pathlib import Path

SOCKET_PATH = "/tmp/triforce-mcp.sock"
SRC = Path(__file__).resolve().parent.parent
FILES = [
    "app/src/main/java/me/ailinux/adventure/GithubUpdater.java",
    "app/src/main/java/me/ailinux/adventure/CuratedCatalog.java",
    "app/src/main/java/me/ailinux/adventure/LeaderboardClient.java",
    "app/src/main/java/me/ailinux/adventure/RunRandom.java",
    "app/src/main/java/me/ailinux/adventure/SaveTransfer.java",
    "app/src/main/java/me/ailinux/adventure/SnapshotStore.java",
    "app/src/main/java/me/ailinux/adventure/UpdateApkProvider.java",
    "app/src/main/java/me/ailinux/adventure/UpdateInfo.java",
    "server/leaderboard.py", "tests/EquipmentTest.java", "tests/SnapshotTest.java", "tests/test_leaderboard.py",
    "tools/release_metadata.py", "tools/prepare_release.sh",
    "README.md", "STATUS.md", ".gitignore", "docs/ASSETS.md",
    "app/src/main/java/me/ailinux/adventure/GameAudio.java",
    "build.gradle", "settings.gradle",
    "app/build.gradle", "app/src/main/AndroidManifest.xml",
    "app/src/main/java/me/ailinux/adventure/MainActivity.java",
    "app/src/main/java/me/ailinux/adventure/GameState.java",
    "app/src/main/java/me/ailinux/adventure/Provider.java",
    "app/src/main/java/me/ailinux/adventure/FallbackProvider.java",
    "app/src/main/java/me/ailinux/adventure/LlmProvider.java",
    "app/src/main/java/me/ailinux/adventure/Dungeon.java",
    "app/src/main/java/me/ailinux/adventure/Journal.java",
    "core/engine.py", "core/dungeon.py", "tests/test_engine.py",
    "docs/BRAINSTORM.md", "docs/DUNGEON_SCHEMA.md",
    "tools/phone_pipeline.py",
    "tests/CombatIntegrityTest.java",
    "tools/test_java.sh",
    ".github/workflows/build-apk.yml",
]


def call(name, arguments):
    with socket.socket(socket.AF_UNIX, socket.SOCK_STREAM) as sock:
        sock.settimeout(180)
        sock.connect(SOCKET_PATH)
        sock.sendall((json.dumps({"name": name, "arguments": arguments}) + "\n").encode())
        data = b""
        while not data.endswith(b"\n"):
            chunk = sock.recv(65536)
            if not chunk:
                break
            data += chunk
    reply = json.loads(data)
    if not reply.get("ok"):
        raise RuntimeError(f"{name}: {reply.get('error')}")
    result = reply["result"]
    if result.get("isError"):
        raise RuntimeError(f"{name} error: {json.dumps(result)[:500]}")
    return result.get("structuredContent") or result


def main():
    tracked = set(subprocess.check_output(["git", "ls-files"], cwd=SRC, text=True).splitlines())
    binary = {p for p in tracked if p.startswith("app/src/main/res/raw/") and p.endswith(".ogg")}
    tracked -= binary
    print("Binary audio assets require a Git checkout:", len(binary))
    if tracked != set(FILES):
        raise RuntimeError(f"Sync manifest differs: missing={tracked-set(FILES)}, extra={set(FILES)-tracked}")
    print("== workspace_info")
    print(json.dumps(call("workspace_info", {}), ensure_ascii=False)[:800])

    print("== file_tree (before)")
    print(json.dumps(call("file_tree", {"path": ".", "max_depth": 2}), ensure_ascii=False)[:800])

    print("== writing source into phone workspace ai-adventure/")
    for rel in FILES:
        content = (SRC / rel).read_text(encoding="utf-8")
        result = call("file_edit", {
            "path": f"ai-adventure/{rel}",
            "operation": "write",
            "content": content,
        })
        if result.get("ok") is False:
            raise RuntimeError(f"Write failed: {rel}")
        read = call("file_read", {"path": f"ai-adventure/{rel}"})
        if read.get("text", "").rstrip("\n") != content.rstrip("\n"):
            raise RuntimeError(f"Read-back mismatch: {rel}")
        print("  verified", rel, hashlib.sha256(content.encode()).hexdigest()[:12])

    print("== verify: code_grep companionTurn")
    print(json.dumps(call("code_grep", {
        "pattern": "companionTurn", "path": "ai-adventure",
    }), ensure_ascii=False)[:800])

    print("== compute_execute: core tests in mirrored workspace")
    out = call("aihelper_compute_execute", {
        "command": (
            "set -e; cd ~/workspace/ai-adventure; pwd; "
            "PYTHONDONTWRITEBYTECODE=1 python3 -c \"import sys; sys.path.insert(0,'tests'); sys.path.insert(0,'core'); "
            "import test_engine; names=sorted(n for n in dir(test_engine) if n.startswith('test_')); "
            "[getattr(test_engine,n)() for n in names]; print(len(names),'tests PASS')\""
        ),
        "timeout": 120,
    })
    print(json.dumps(out, ensure_ascii=False)[:1500])
    if out.get("exit_code") != 0:
        raise RuntimeError("Phone sandbox tests failed")

    print("== compute_execute: git state of phone workspace copy")
    out = call("aihelper_compute_execute", {
        "command": (
            "cd ~/workspace/ai-adventure 2>/dev/null || cd ai-adventure; "
            "git status --short --branch 2>&1 | head -20; "
            "git ls-remote https://github.com/derleiti/ai-adventure.git HEAD 2>&1 | head -3"
        ),
        "timeout": 120,
    })
    print(json.dumps(out, ensure_ascii=False)[:1500])
    print("PIPELINE DONE")


if __name__ == "__main__":
    sys.exit(main())

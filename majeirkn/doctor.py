"""Diagnóstico local sem imprimir caminhos ou prompts."""
import hashlib
import json
import os
import platform
import shutil
import socket
import subprocess
from pathlib import Path

from . import config, __version__
from .client import ChatClient
from .server import find_llama_server


def integrity(path):
    if not path.is_file():
        return "ausente: bash scripts/download_model.sh"
    catalog = json.loads(Path(__file__).with_name("ui").joinpath("catalog.json").read_text())
    item = next((m for m in catalog["models"] if m["name"] == path.name), None)
    if not item:
        return "fora do catálogo"
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1048576), b""):
            digest.update(block)
    return "OK" if digest.hexdigest() == item["sha256"] else "SHA incorreto: confira o download"


def report(cfg, model):
    binary = find_llama_server()
    host, port = cfg["host"], cfg["port"]
    client = ChatClient(f"http://{host}:{port}")
    with socket.socket() as sock:
        sock.settimeout(1)
        busy = sock.connect_ex((host, port)) == 0
    info = dict(versao=__version__, arquitetura=platform.machine(), porta=port, ocupada=busy,
                servidor=bool(busy and client.health() and client.props().get("model_path")),
                memoria_livre_MiB=config.available_memory_mb(), disco_livre_MiB=shutil.disk_usage(Path.home()).free >> 20,
                escrita=os.access(Path.home(), os.W_OK), leitura=os.access(model, os.R_OK),
                executavel="ausente: bash scripts/install.sh")
    try:
        info["GGUF"] = integrity(model)
        if model.exists() and config.memory_warning(cfg, model):
            info["alerta"] = "Pouca memória. Feche outros aplicativos."
        if binary:
            for arg in ("--version", "--help"):
                result = subprocess.run([binary, arg], capture_output=True, text=True, timeout=10)
                output = result.stdout + result.stderr
                if result.returncode:
                    info["executavel"] = "Falha ao carregar bibliotecas. Recompile o servidor."
                    break
                if arg == "--version":
                    import re
                    info["executavel"] = "llama-server: bibliotecas carregadas"
                    info["build"] = re.findall(r"build (\d+)", output)
                else:
                    info["opcoes_ausentes"] = [x for x in ("--path", "--reasoning-budget", "--flash-attn", "--slot-save-path") if x not in output]
    except (OSError, subprocess.TimeoutExpired):
        info["erro"] = "Verifique permissões e executável."
    print(json.dumps(info, ensure_ascii=False, indent=2))
    return 0

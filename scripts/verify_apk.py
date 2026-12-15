"""Confere APK gerado, sem instalar. Execute depois do Gradle."""
import argparse
import hashlib
import json
from pathlib import Path
from zipfile import ZipFile

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser()
parser.add_argument("apk", type=Path)
parser.add_argument("--offline", action="store_true")
args = parser.parse_args()
ui = root/"majeirkn/ui"
with ZipFile(args.apk) as apk:
    def verify(test, message):
        if not test:
            raise SystemExit(message)
    for file in ui.rglob("*"):
        if file.is_file():
            verify(apk.read("assets/webui/"+file.relative_to(ui).as_posix())==file.read_bytes(), str(file))
    paths = apk.namelist()
    verify("lib/arm64-v8a/libllama-server.so" in paths,"Servidor ausente")
    verify(any(p.startswith('lib/arm64-v8a/libggml-cpu-') for p in paths),"CPU ausente")
    verify(not any(p.startswith("assets/arm64-v8a/") for p in paths),"Runtime antigo")
    models = [p for p in paths if p.endswith(".gguf")]
    model = json.loads((ui/"catalog.json").read_text())["models"][0]
    verify(models == (["assets/"+model["name"]] if args.offline else []), "Pesos inesperados")
    for name in models:
        with apk.open(name) as stream:
            verify(hashlib.file_digest(stream,"sha256").hexdigest()==model["sha256"], "GGUF inválido")
print("APK, assets, runtime e seleção de pesos OK")

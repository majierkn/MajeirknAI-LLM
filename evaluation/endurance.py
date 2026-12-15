"""Teste real isolado, sem reutilizar sessões pessoais. Executar com python -m evaluation.endurance."""
from pathlib import Path
import json
from tempfile import TemporaryDirectory
import time
from majeirkn.config import load_config, resolve_model_path, sampling_params
from majeirkn.doctor import integrity
from majeirkn.server import LlamaServer, find_llama_server
from majeirkn.client import ChatClient
from majeirkn.context import prepare
import contextlib
import sys


def run(cache=None):
    cfg=load_config()
    if cache is not None:
        cfg["extra_args"]=["--cache-ram",str(int(cache))]
    model=resolve_model_path(cfg)
    start=time.monotonic()
    if integrity(model)!="OK":
        raise ValueError("Modelo não verificado")
    validation=time.monotonic()-start
    with TemporaryDirectory() as td:
        cfg.update(data_dir=td,use_slot_cache=False)
        server=LlamaServer(cfg,model,find_llama_server(),public_path=Path("majeirkn/ui").resolve())
        server.start()
        try:
            client=ChatClient(server.base_url)
            params=dict(sampling_params(cfg),max_tokens=16,seed=42)
            system={"role":"system","content":cfg["system_prompt"]}
            histories={"A":[],"B":[]}
            for turn in range(20):
                for name,number in [("A","147"),("B","829")]:
                    history=histories[name]
                    question=f"Guarde o código {number}. Diga só OK." if not turn else (
                        "Qual é o código inicial? Responda apenas o número." if turn==19 else
                        f"Quanto é {turn}+1? Só o resultado.")
                    history.append({"role":"user","content":question})
                    begin=time.monotonic()
                    with contextlib.redirect_stdout(sys.stderr):
                        rows=prepare(client,cfg,params,system,history)
                    result=dict(turn=turn+1,project=name,validation=validation,load=server.startup_seconds)
                    answer=""
                    for event in client.chat_stream(rows,params):
                        if event["type"]=="delta":
                            result.setdefault("ttft",time.monotonic()-begin)
                            answer+=event["text"]
                        if event["type"]=="done":
                            result["tokens"]=event["usage"].get("prompt_tokens")
                    result.update(answer=answer,elapsed=time.monotonic()-begin,peak=server.peak_rss_mb())
                    if turn==19:
                        result["recall"]=answer.strip()==number
                    print(json.dumps(result,ensure_ascii=False),flush=True)
                    history.append({"role":"assistant","content":answer})
        finally:
            server.stop()

if __name__=="__main__":
    run(sys.argv[1] if len(sys.argv)>1 else None)

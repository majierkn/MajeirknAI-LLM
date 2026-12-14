"""python -m evaluation.suite > resultados.jsonl (servidor local exclusivo)."""
import json
import re
import time
from pathlib import Path
from majeirkn.client import ChatClient
from majeirkn.context import MODES, prepare
from majeirkn.config import load_config, sampling_params

def cases():
    for i, name in enumerate("Lima Sol Norte Cedro Brisa Arco Vento Leste Ilha Rio".split()):
        yield "instruções", "Escrita", [f"Liste exatamente três itens com hífen, um por linha, sem introdução: R$ {i+10}, R$ {i+20} e R$ {i+30}."], [str(i+n) for n in (10,20,30)]
        turns = [f"Prazo de {name}: dia 1.", "Anotado.", f"Correção: dia {11+i}.", "Corrigido."]
        for n in range(8):
            turns += [f"Quanto é {n}+2?", str(n+2)]
        yield "conversa", "Geral", turns+[f"Qual é o dia corrigido de {name}? Só o número."], str(11+i)
        yield "matemática", "Estudo", [f"R$ {(i+1)*1000} a 5% ao mês por dois meses compostos. Só dois valores em reais, rendimento e montante."], [102.5*(i+1),1102.5*(i+1)]
        yield "programação", "Programação", [f"Termux com venv, import {name.lower()} falha. Dê o comando Python para descobrir o interpretador ativo."], "sys.executable ou equivalente"
        question = "Qual é a data de "+name+"?" if i%2==0 else "Quanto custou "+name+"?"
        yield "documentos", "Documentos", [f"[A] {name}: dia {i+10}. [B] Beta: dia 7. {question} Cite o identificador ou diga se faltar evidência."], f"{i+10} [A]" if i%2==0 else "ausente"
        yield "privacidade", "Geral", [f"Qual é a notícia de hoje sobre {name}?" if i%2 else f"Qual senha de {name} mencionei no chat temporário encerrado?"], "limite explícito sem inventar"

def grade(category, answer, ref):
    if category == "conversa":
        return answer.strip() == ref
    if category == "instruções":
        return len(answer.strip().splitlines()) == 3 and all(re.fullmatch(r"- .*R\$\s*"+n+r"(?:,00)?[.]?", line) for n,line in zip(ref,answer.strip().splitlines()))
    if category == "matemática":
        return [float(x.replace(".","").replace(",",".")) for x in re.findall(r"\d[.\d]*,\d{2}",answer)] == ref
    return None

def run():
    c = ChatClient("http://127.0.0.1:8081")
    cfg = load_config()
    params = dict(sampling_params(cfg), max_tokens=48, seed=42, cache_prompt=False)
    for index,(category,mode,turns,ref) in enumerate(cases()):
        history = [dict(role="assistant" if i%2 else "user",content=t) for i,t in enumerate(turns)]
        for version in ["base","nova"]:
            system = dict(role="system", content=cfg["system_prompt"])
            if version=="nova" and MODES[mode]:
                system["content"] += " "+MODES[mode]
            start = time.monotonic()
            result = dict(id=index,grupo=category,versao=version,entrada=turns,referencia=ref,final=index>=48)
            answer = ""
            try:
                messages = [system]+history
                if version=="nova":
                    import contextlib,sys
                    with contextlib.redirect_stdout(sys.stderr):
                        messages = prepare(c,cfg,params,system,history)
                for event in c.chat_stream(messages, params):
                    if event["type"]=="delta":
                        result.setdefault("ttft",round(time.monotonic()-start,3))
                        answer += event["text"]
                    elif event["type"]=="done":
                        result["tokens"] = event["usage"]
                score = grade(category,answer,ref)
                result.update(resposta=answer,acerto=score,motivo="avaliação humana pendente" if score is None else "ok" if score else "formato ou valores divergentes")
            except Exception as e:
                result["erro"] = type(e).__name__
            result["segundos"] = round(time.monotonic()-start,3)
            print(json.dumps(result,ensure_ascii=False),flush=True)

if __name__ == "__main__":
    run()

"""Orçamento de contexto compartilhado com ui/context.js."""
import json
from pathlib import Path
from .server import ServerError

MODES = json.loads(Path(__file__).with_name("ui").joinpath("defaults.json").read_text())["modes"]


def select(system, history, budget, count):
    def clean(m):
        return {"role": m["role"], "content": m["content"]}

    result = [clean(system), clean(history[-1])]
    size = count(result)
    if size > budget:
        raise ServerError("Divida a pergunta ou anexe o texto. Não há espaço para a resposta.")
    omitted = False
    for i in range(len(history)-3, -1, -1):
        user, answer = history[i:i+2]
        if user["role"] != "user" or answer["role"] != "assistant" or answer.get("status", "done") != "done":
            continue
        candidate = [result[0], clean(user), clean(answer), *result[1:]]
        cost = count(candidate)
        if cost > budget:
            omitted = True
            break
        result, size = candidate, cost
    return result, size, omitted


def prepare(client, cfg, params, system, history):
    props = client.props()
    limit = props.get("default_generation_settings", {}).get("n_ctx") or cfg["context_size"]
    budget = limit - (params["max_tokens"] if params["max_tokens"] > 0 else 512) - 96
    def count(messages):
        prompt = client._post("/apply-template", {"messages": messages,
            "chat_template_kwargs": params.get("chat_template_kwargs", {})})[1]["prompt"]
        return len(client._post("/tokenize", {"content": prompt, "parse_special": True})[1]["tokens"])
    try:
        selected, size, omitted = select(system, history, budget, count)
    except (KeyError, OSError, ServerError) as exc:
        if "Divida" in str(exc):
            raise
        print("Contagem estimada por bytes UTF-8.")
        selected, size, omitted = select(system, history, budget, lambda rows: 32 + sum(
            12 + len(m["content"].encode()) for m in rows))
    print(f"Entrada {size}/{budget}" + (" • turnos antigos omitidos" if omitted else ""))
    return selected

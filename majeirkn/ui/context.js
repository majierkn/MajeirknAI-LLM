async function selectContext(system, history, budget, count) {
  const clean = ({role, content}) => ({role, content});
  let messages = [clean(system), clean(history[history.length - 1])];
  let size = await count(messages);
  if (size > budget) throw new RangeError("Divida a pergunta ou anexe o texto. Não há espaço para a resposta.");
  for (let i = history.length - 3; i >= 0; i--) {
    const u = history[i], a = history[i+1];
    if (u.role !== "user" || a.role !== "assistant" || (a.status && a.status !== "done")) continue;
    const candidate = [messages[0], clean(u), clean(a), ...messages.slice(1)];
    const cost = await count(candidate);
    if (cost > budget) return {messages, size, omitted:true};
    messages = candidate;
    size = cost;
  }
  return {messages, size, omitted:false};
}

let serverIdentity;
async function prepareContext(system, history, output, signal) {
  const post = async (path, body) => {
    const response = await fetch(path, {method:"POST", signal, headers:{"Content-Type":"application/json"}, body:JSON.stringify(body)});
    if (!response.ok) throw Error("Tokenizador indisponível");
    return response.json();
  };
  const count = async messages => {
    const {prompt} = await post("/apply-template", {messages, chat_template_kwargs:{enable_thinking:false}});
    if (typeof prompt !== "string") throw Error();
    return (await post("/tokenize", {content:prompt, parse_special:true})).tokens.length;
  };
  const props = await fetch("/props", {signal}).then(r => r.json()).catch(() => ({}));
  if (serverIdentity && props?.model_alias !== serverIdentity)
    throw Error("O servidor mudou. Confira o modelo e recarregue antes de enviar o histórico.");
  serverIdentity = props?.model_alias;
  const limit = props?.default_generation_settings?.n_ctx || defaults.context_size;
  const budget = limit - output - 96;
  let result, estimated = false;
  try { result = await selectContext(system, history, budget, count); }
  catch (error) {
    if (error instanceof RangeError || signal.aborted) throw error;
    estimated = true;
    result = await selectContext(system, history, budget, rows =>
      rows.reduce((sum,m) => sum+12+new TextEncoder().encode(m.content).length,32));
  }
  document.getElementById("budget").textContent =
    (estimated ? "Estimativa " : "Entrada ") + result.size + "/" + budget +
    (result.omitted ? " • turnos antigos omitidos" : "");
  return result.messages;
}

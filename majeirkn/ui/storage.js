/* Uma transação por instantâneo. O legado permanece intacto até exclusão explícita. */
const storage = (() => {
  let db, legacy, persistent = false;
  const warning = message => {
    const box = document.getElementById("warning");
    box.hidden = false;
    box.textContent = message;
  };
  function request(req) {
    return new Promise((ok, fail) => {
      req.onsuccess = () => ok(req.result);
      req.onerror = () => fail(req.error);
    });
  }
  function put(snapshot, backup=false) {
    return new Promise((ok, fail) => {
      const tx = db.transaction("local","readwrite");
      tx.oncomplete = ok;
      tx.onabort = () => fail(tx.error);
      const table = tx.objectStore("local");
      if (backup) table.put(snapshot,"backup");
      table.put(snapshot,"v2");
    });
  }
  const read = key => request(db.transaction("local").objectStore("local").get(key));
  async function load() {
    try {
      const open = indexedDB.open("majeirkn",2);
      open.onupgradeneeded = () => open.result.createObjectStore("local");
      open.onblocked = () => warning("Feche outras abas para liberar o histórico.");
      db = await request(open);
      const saved = await read("v2");
      if (saved) {
        persistent = true;
        return saved;
      }
    } catch { warning("Armazenamento bloqueado. Alterações temporárias. Exporte antes de sair."); }
    try {
      legacy = {convs:JSON.parse(localStorage.getItem("majeirkn.convs.v1") || "[]"),
        settings:JSON.parse(localStorage.getItem("majeirkn.settings.v1") || "{}"),
        currentId:localStorage.getItem("majeirkn.current.v1")};
      if (!Array.isArray(legacy.convs) || !legacy.convs.every(c=>c && typeof c.title==="string" &&
        Array.isArray(c.messages) && c.messages.every(m=>typeof m.content==="string"))) throw Error();
      if (db) {
        await put(legacy,true);
        if (JSON.stringify(await read("v2")) !== JSON.stringify(legacy)) throw Error();
        persistent = true;
      }
      return legacy;
    } catch {
      warning("Migração indisponível. Originais preservados. Exporte antes de sair.");
      return Array.isArray(legacy?.convs) && legacy.convs.every(c=>Array.isArray(c?.messages) &&
        c.messages.every(m=>typeof m?.content==="string") && typeof c.title==="string") ? legacy : {convs:[]};
    }
  }
  async function save({convs,currentId,settings,projects}) {
    if (!persistent) return;
    const normal = convs.filter(c=>!c.temporary);
    try {
      await put({convs:normal, currentId:normal.some(c=>c.id===currentId)?currentId:normal[0]?.id || null,settings,projects});
    } catch { warning("Falha ao salvar. Confira o espaço livre e exporte seus dados."); }
  }
  async function revert() {
    if (!persistent) return;
    const backup = await read("backup");
    if (!backup) return warning("Não há cópia anterior.");
    if (confirm("Exporte as conversas recentes antes de substituir os dados pela cópia inicial. Restaurar?")) {
      await put(backup);
      location.reload();
    }
  }
  async function clearLegacy() {
    if (db) await request(db.transaction("local","readwrite").objectStore("local").delete("backup"));
    for (const k of ["convs","current","settings"]) localStorage.removeItem("majeirkn."+k+".v1");
  }
  return {load,save,revert,clearLegacy,warning};
})();

function exchange(convs) {
  return {version:1, conversations:convs.map(({title,messages})=>({title,messages:messages.map(
    ({role,content,status})=>({role,content,status}))}))};
}
function parseExchange(raw) {
  const data = JSON.parse(raw);
  if (data.version!==1 || !Array.isArray(data.conversations) || data.conversations.length>500) throw Error();
  return data.conversations.map(c=>{
    if (typeof c.title!=="string" || !Array.isArray(c.messages)) throw Error();
    return {id:crypto.randomUUID(),title:c.title.slice(0,200),updated:Date.now(),messages:c.messages.map(m=>{
      if (!["user","assistant"].includes(m.role) || typeof m.content!=="string") throw Error();
      return {role:m.role,content:m.content,status:["done","length","failed","stopped"].includes(m.status)?m.status:"done"};
    })};
  });
}
function downloadText(name, text) {
  if (window.AndroidFiles) return AndroidFiles.postMessage(JSON.stringify({name,text}));
  const link = document.createElement("a");
  link.href = URL.createObjectURL(new Blob([text],{type:"text/plain;charset=utf-8"}));
  link.download = name;
  link.click();
  setTimeout(()=>URL.revokeObjectURL(link.href),30000);
}

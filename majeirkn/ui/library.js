/* Dados locais, sem chamada a serviços externos. */
const library = (() => {
  const words = text => Array.from(new Set(text.toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g,"")
    .match(/[a-z0-9]{2,}/g) || [])).filter(w=>!"qual que uma com para dos das do da de no na em os as arquivo texto".split(" ").includes(w));

  async function read(file, progress, signal) {
    if (!file.size || file.size>2097152 || !/\.(txt|md|py|java|kt|js|ts|json|xml|css|html|c|h|cpp|rs|go|sh|csv)$/i.test(file.name))
      throw Error("Use texto UTF-8, Markdown ou código de até 2 MiB. Para PDF use /doc no terminal com Poppler.");
    const decoder = new TextDecoder("utf-8",{fatal:true});
    const chunks = [], signatures = [];
    let line = 1, rest = "";
    function add(text) {
      if (text.includes("\0")) throw Error("Arquivo binário.");
      for (let i=0;i<text.length;i+=700) {
        if (chunks.length>=8000) throw Error("Muitos trechos. Divida o arquivo.");
        if (text.slice(i,i+700).trim()) chunks.push({line,text:text.slice(i,i+700)});
      }
    }
    for (let offset=0;offset<file.size;offset+=65536) {
      const part=await file.slice(offset,offset+65536).arrayBuffer();
      if (signal.aborted) throw Error("Importação cancelada.");
      signatures.push(new Uint8Array(await crypto.subtle.digest("SHA-256",part)));
      const lines=(rest+decoder.decode(part,{stream:true})).split(/\r?\n/);
      rest=lines.pop();
      for (const text of lines) {add(text); line++;}
      while (rest.length>700) {add(rest.slice(0,700)); rest=rest.slice(700);}
      progress(Math.min(100,Math.ceil((offset+part.byteLength)*100/file.size)));
    }
    add(rest+decoder.decode());
    if (!chunks.length) throw Error("Sem texto legível.");
    const digest=await crypto.subtle.digest("SHA-256",new Uint8Array(signatures.flatMap(b=>Array.from(b))));
    const hash=Array.from(new Uint8Array(digest),b=>b.toString(16).padStart(2,"0")).join("");
    return {name:file.name,id:crypto.randomUUID(),version:file.lastModified,hash,chunks};
  }

  function search(docs, query) {
    const q=words(query), matches=[];
    for (const doc of docs) {
      const title=words(doc.name.replace(/\.[^.]+$/,""));
      for (const [index,part] of doc.chunks.entries()) {
        const terms=words(part.text);
        const score=q.reduce((n,w)=>n+Number(terms.includes(w))+3*Number(title.includes(w)),0);
        if (score) matches.push({score,id:doc.id,index,line:part.line,name:doc.name,text:part.text});
      }
    }
    matches.sort((a,b)=>b.score-a.score);
    return matches.filter(m=>m.score>=matches[0].score*.65).slice(0,3);
  }

  function tool(query) {
    const [cmd,...args]=query.trim().split(/\s+/);
    if (cmd==="/hora") return "Relógio local · "+new Date().toLocaleString("pt-BR");
    if (!["/calc","/converter","/juros"].includes(cmd)) return null;
    const [x,op,y]=args;
    const number=v=>/^-?\d{1,12}([.,]\d{1,8})?$/.test(v)?Number(v.replace(",",".")):NaN;
    const a=number(x), b=number(y);
    let result;
    if (cmd==="/juros") {
      const rate=number(op);
      if (args.length!==3 || !(rate>=0 && rate<=100 && a>0 && Number.isInteger(b) && b>=1 && b<=600))
        throw Error("Use /juros capital taxa períodos. Exemplo: /juros 1000 5 2");
      const total=a*(1+rate/100)**b;
      if (total>1e12) throw Error("Resultado acima do limite.");
      const money=n=>n.toLocaleString("pt-BR",{style:"currency",currency:"BRL"});
      return "Calculadora local · Juros compostos\nRendimento: "+money(total-a)+"\nMontante: "+money(total);
    }
    if (cmd==="/calc") {
      if (op==="+") result=a+b;
      if (op==="-") result=a-b;
      if (op==="*") result=a*b;
      if (op==="/") result=a/b;
    } else {
      for (const units of [{km:1000,m:1,cm:.01,mm:.001},{kg:1000,g:1,mg:.001},{h:3600,min:60,s:1}]) {
        if (Object.hasOwn(units,op) && Object.hasOwn(units,y)) result=a*units[op]/units[y];
      }
    }
    if (args.length!==3 || !Number.isFinite(result) || Math.abs(result)>Number.MAX_SAFE_INTEGER)
      throw Error("Confira os limites. Exemplos: /calc 12 * 4 ou /converter 2 km m");
    return (cmd==="/calc"?"Calculadora":"Conversor")+" local · "+result.toLocaleString("pt-BR",{maximumSignificantDigits:15})+(cmd==="/converter"?" "+y:"");
  }
  return {read,search,tool};
})();

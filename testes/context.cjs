const fs = require("fs"), assert = require("assert");
const select = require("vm").runInNewContext(fs.readFileSync("majeirkn/ui/context.js","utf8")+";selectContext");
(async () => {
  for (const [budget,rows,expected] of require("./context.json")) {
    const data = rows.map(([role,content,status]) => ({role,content,status}));
    let result = null;
    try {
      result = (await select({role:"system",content:"s"},data,budget,ms=>ms.reduce((s,m)=>s+m.content.length,0))).messages.map(m=>m.content);
    } catch(e) { if(e.name!=="RangeError") throw e; }
    assert.deepEqual(result,expected);
  }
})();

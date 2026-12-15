from playwright.sync_api import sync_playwright, expect
import os
with sync_playwright() as pw:
 b=pw.chromium.launch(executable_path=os.getenv('CHROMIUM'))
 p=b.new_page(viewport={'width':360,'height':720},service_workers='block')
 p.set_default_timeout(8000)
 errors=[]
 p.on('pageerror',lambda e: errors.append(str(e)))
 calls=[]
 def chat(r):
  calls.append(r.request.post_data_json['messages'])
  if len(calls)==1: return r.fulfill(status=503,body="ocupado")
  if len(calls)==3: return r.fulfill(status=400,body="exceed_context_size")
  r.fulfill(content_type='text/event-stream',body='data: {"choices":[{"delta":{"content":"Saúde"}}]}\n\ndata: {"choices":[],"usage":{"total_tokens":15}}\n\ndata: [DONE]')
 p.route('**/v1/chat/completions',chat)
 p.route('**/health',lambda r:r.fulfill(json={'status':'ok'}))
 p.route('**/props',lambda r:r.fulfill(json={}))
 p.goto('http://127.0.0.1:8791/')
 expect(p.locator('#status')).to_have_attribute('data-state','ok')
 assert not p.is_visible('#drawer')
 p.fill('#input','primeira')
 p.click('#btn-send')
 p.click('text=Tentar novamente')
 expect(p.locator('.ai:not(.pending)')).to_contain_text('Saúde')
 assert calls[0]==calls[1]
 p.fill('#input','segunda')
 p.press('#input','Enter')
 p.wait_for_selector('.ai:nth-child(4):not(.pending)')
 assert len(calls[-1])==2 and calls[-1][-1]['content']=='segunda'
 p.click('#btn-new')
 expect(p.locator('#conv-list li')).to_have_count(2)
 # A leitura na mesma store aguarda as transações de escrita anteriores.
 saved = p.evaluate("""async () => {
   const read = req => new Promise((resolve,reject) => {
     req.onsuccess = () => resolve(req.result);
     req.onerror = () => reject(req.error);
   });
   const db = await read(indexedDB.open("majeirkn"));
   try {
     const data = await read(db.transaction("local").objectStore("local").get("v2"));
     return data.convs.find(c => c.id === data.currentId).messages.length;
   } finally { db.close(); }
 }""")
 assert saved == 0
 p.reload()
 expect(p.locator('#status')).to_have_attribute('data-state','ok')
 expect(p.locator('#conv-list li.active .m')).to_have_text('0 perguntas')
 expect(p.locator('#empty')).to_be_visible()
 p.click('#btn-menu')
 p.fill('#search','saúde')
 p.click('#conv-list li')
 assert p.locator('.ai').count()==2 and not p.is_visible('#drawer')
 assert not errors,errors
 print('OK',len(calls))
 b.close()

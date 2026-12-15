"""Servidor HTTP simulado envia SSE com UTF-8 dividido em pacotes."""
import os
import time
import threading
from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler
from playwright.sync_api import sync_playwright, expect


class Mock(SimpleHTTPRequestHandler):
    def __init__(self,*args,**kwargs):
        super().__init__(*args,directory="majeirkn/ui",**kwargs)

    def log_message(self,*args):
        pass

    def do_GET(self):
        if self.path not in ('/health','/props'):
            return super().do_GET()
        self.send_response(200)
        self.end_headers()
        self.wfile.write(b'{"model_path":"teste","status":"ok"}')

    def do_POST(self):
        data=self.rfile.read(int(self.headers['Content-Length']))
        if self.path!='/v1/chat/completions':
            return self.send_error(404)
        self.send_response(200)
        self.send_header('Content-Type','text/event-stream')
        self.end_headers()
        try:
            self.wfile.write(b'data: {"choices":[{"delta":{"content":"A\xc3')
            time.sleep(.12)
            self.wfile.write(b'\xa7\xc3\xa3o"}}]}\r\n\r\n')
            if b'cair' in data:
                return
            if b'parar' in data:
                time.sleep(3)
            self.wfile.write(b'data: {"choices":[],"usage":{"total_tokens":7}}\n\ndata: [DONE]')
        except OSError:
            pass


with ThreadingHTTPServer(('127.0.0.1',0),Mock) as server, sync_playwright() as pw:
    threading.Thread(target=server.serve_forever, daemon=True).start()
    b=pw.chromium.launch(executable_path=os.getenv("CHROMIUM"))
    p=b.new_page(service_workers="block")
    p.set_default_timeout(7000)
    origin=f'http://127.0.0.1:{server.server_port}'
    urls=[]
    p.on('request',lambda r:urls.append(r.url))
    p.goto(origin)
    p.wait_for_selector('#conv-list li',state='attached')
    for question,label in [('teste','Concluído'),('cair','Falha de conexão'),('parar','Parado')]:
        p.fill("#input",question)
        p.click("#btn-send")
        if question=='parar':
            p.wait_for_selector(".pending:has-text('Ação')")
            p.click("#btn-stop")
        expect(p.locator('.ai .role').last).to_contain_text(label)
        expect(p.locator('.ai .bubble').last).to_have_text('Ação')
    assert all(url.startswith(origin+'/') for url in urls)
    b.close()
    server.shutdown()
    print("UTF-8 fragmentado, uso vazio, interrupção, cancelamento e origem local OK")

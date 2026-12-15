"""E2E opcional com modelo já instalado, Chromium e tráfego apenas local."""
import os
from pathlib import Path
from tempfile import TemporaryDirectory
from playwright.sync_api import sync_playwright, expect
from majeirkn import config
from majeirkn.history import read_exchange, SessionStore
from majeirkn.server import LlamaServer, find_llama_server, ServerError


def run():
    cfg = config.load_config()
    with TemporaryDirectory() as d, sync_playwright() as pw:
        cfg["data_dir"] = d
        model = config.resolve_model_path(cfg)
        server = LlamaServer(cfg,model,find_llama_server(),public_path=Path("majeirkn/ui").resolve())
        server.start()
        try:
            try:
                LlamaServer(cfg,model,find_llama_server()).start()
                raise AssertionError("Colisão de porta ignorada")
            except ServerError as e:
                assert "ocupada" in str(e)
            b=pw.chromium.launch(executable_path=os.getenv("CHROMIUM"))
            p=b.new_page(viewport={"width":412,"height":850},service_workers="block")
            p.set_default_timeout(12000)
            errors=[]
            external=[]
            p.on("pageerror",lambda e:errors.append(str(e)))
            p.on("request",lambda req:external.append(req.url) if not req.url.startswith(server.base_url+"/") else None)
            p.goto(server.base_url)
            p.wait_for_selector("#conv-list li",state="attached")
            p.click("#attach")
            for name,day in [('Aurora',12),('Bravo',21)]:
                p.set_input_files('#document',{"name":name+".txt","mimeType":"text/plain","buffer":f"Data de {name}: dia {day} de maio".encode()})
                expect(p.locator("#files")).to_contain_text(name)
            p.click("#library form button")
            p.fill("#input","Qual a data de Aurora? Só a data.")
            p.click("#btn-send")
            p.wait_for_selector("#btn-send",timeout=90000)
            answer=p.locator(".ai .bubble").last.inner_text()
            print("Resposta real:",answer[:250])
            assert "12" in answer and "21" not in answer
            dialogs=[]
            def accept(dialog):
                dialogs.append(dialog.message)
                dialog.accept()
            p.on("dialog",accept)
            p.click(".ai button:has-text('Aurora.txt')")
            assert "dia 12" in dialogs[-1]
            p.click("#manage")
            with p.expect_download() as download:
                p.click("button:text-is('JSON')")
            backup=Path(d)/'export.json'
            download.value.save_as(backup)
            (title,rows),=read_exchange(backup)
            store=SessionStore(Path(d)/'sessions')
            session=store.create(title)
            session.messages=rows
            store.save(session)
            store.export(store.load(session.id),backup,'json')
            p.click("#btn-settings")
            p.set_input_files("#import",backup)
            expect(p.locator("#conv-list li")).to_have_count(2)
            assert p.locator(".ai .bubble").last.inner_text()==answer
            assert not external and not errors,(external,errors)
            print("Origem local, colisão, fonte e ida e volta com JSON OK")
            b.close()
        finally:
            server.stop()

if __name__=="__main__":
    run()

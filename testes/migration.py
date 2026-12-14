"""Executar com a interface local na porta 8791."""
from playwright.sync_api import expect
from playwright.sync_api import sync_playwright
import os

url = 'http://127.0.0.1:8791/'
with sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=os.getenv('CHROMIUM'))
    p = browser.new_page(viewport={'width':412,'height':780})
    p.set_default_timeout(6000)
    p.add_init_script("""if (!localStorage.seeded) {
        localStorage.seeded="1";
        localStorage["majeirkn.convs.v1"]=JSON.stringify([{id:"c",title:"Antiga",messages:[{role:"user",content:"Olá"}]}]);
        localStorage["majeirkn.current.v1"]="c";
        localStorage["majeirkn.settings.v1"]='{"temperature":0.55}';
    }""")
    p.goto(url)
    p.wait_for_selector('.msg')
    assert p.locator('.msg').count()==1
    p.fill('#input','rascunho')
    p.evaluate("navigator.serviceWorker.ready.then(()=>true)")
    p.reload()
    expect(p.locator("#input")).to_have_value("rascunho")
    assert p.locator('.msg').count()==1
    p.on('dialog',lambda dialog:dialog.accept())
    p.evaluate('void storage.revert()')
    expect(p.locator("#input")).to_have_value("")
    p.wait_for_selector(".msg")
    p.context.set_offline(True)
    p.reload()
    p.wait_for_selector('.msg')
    assert p.locator('.msg').count()==1
    other=browser.new_page(service_workers='block')
    other.add_init_script('localStorage["majeirkn.convs.v1"]="invalid"')
    other.goto(url)
    other.wait_for_selector('#warning')
    assert other.evaluate('localStorage["majeirkn.convs.v1"]')=='invalid'
    browser.close()
    print("Migração, rascunho, reversão, offline e dados inválidos OK")

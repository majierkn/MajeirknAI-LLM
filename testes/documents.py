import os
from playwright.sync_api import sync_playwright, expect

with sync_playwright() as pw:
    b=pw.chromium.launch(executable_path=os.getenv("CHROMIUM"))
    p=b.new_page(viewport={"width":360,"height":740},service_workers="block")
    p.set_default_timeout(5000)
    errors=[]
    p.on("pageerror",lambda e:errors.append(str(e)))
    seen=[]
    def respond(route):
        seen.append(route.request.post_data_json['messages'][-1]['content'])
        route.fulfill(body='data: {"choices":[{"delta":{"content":"Dia 12 [1]"}}]}\n\ndata: [DONE]\n', content_type='text/event-stream')
    p.route("**/v1/chat/completions",respond)
    p.route("**/health",lambda r:r.fulfill(json={"status":"ok"}))
    p.route("**/props",lambda r:r.fulfill(json={}))
    p.goto("http://127.0.0.1:8791/")
    p.wait_for_selector("#conv-list li",state="attached")
    p.click("#attach")
    for name,day in [('Aurora',12),('Bravo',21)]:
        p.set_input_files('#document',{"name":name+".txt","mimeType":"text/plain","buffer":f"Data de {name}: dia {day}".encode()})
        expect(p.locator("#files")).to_contain_text(name)
    p.click("#library form button")
    def ask(question):
        p.fill("#input",question)
        p.click("#btn-send")
        p.wait_for_selector("#btn-send")
    ask("Data de Aurora?")
    assert "dia 12" in seen[0] and "Bravo" not in seen[0]
    dialogs=[]
    def accept(d):
        dialogs.append(d.message)
        d.accept()
    p.on("dialog",accept)
    p.click(".msg button:has-text('Aurora.txt')")
    assert "dia 12" in dialogs[0]
    ask("Preço do veículo?")
    expect(p.locator(".ai").last).to_contain_text("Não encontrei")
    p.click("#attach")
    p.locator("#files button").first.click()
    p.click("#library form button")
    p.click("#btn-new")
    ask("Aurora?")
    assert len(seen)==1
    ask("/calc 2 * 7")
    expect(p.locator(".ai").last).to_contain_text("14")
    ask("/converter 2 km m")
    expect(p.locator(".ai").last).to_contain_text("2.000")
    p.click("#btn-menu")
    p.click("#temp")
    ask("/calc 15 + 7")
    p.reload()
    p.wait_for_selector(".ai")
    assert "/calc 15" not in p.inner_text("#chat")
    assert not errors,errors
    print("OK: duas fontes, ausência, exclusão, cálculo, conversão e conversa temporária")
    b.close()

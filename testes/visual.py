"""Cria capturas reais do Chromium com conteúdo de teste local."""
import os
from pathlib import Path
from playwright.sync_api import sync_playwright, expect

out=Path(os.getenv("CAPTURES","/tmp/capturas"))
out.mkdir(exist_ok=True)
with sync_playwright() as pw:
    b=pw.chromium.launch(executable_path=os.getenv("CHROMIUM"))
    for width, height in [(360,740),(412,830),(768,920),(1280,850)]:
        p=b.new_page(viewport=dict(width=width,height=height),service_workers="block")
        p.set_default_timeout(6000)
        errors=[]
        p.on("pageerror",lambda e:errors.append(str(e)))
        p.add_init_script("""localStorage.setItem('majeirkn.convs.v1',JSON.stringify([{id:'one',title:'Como conferir um cálculo?',messages:[
          {role:'user',content:'Como conferir um cálculo no Python?'},
          {role:'assistant',content:'## Conferência\\nUse uma asserção local.\\n```python\\n# Verificação sem rede\\nassert 12 + 15 == 27\\nprint("Resultado esperado para a soma de doze e quinze:", 27)\\n```\\n| Item | Valor |\\n| --- | --- |\\n| Total | 27 |\\nConfira o resultado executando o exemplo no Termux.'}
        ]}]))""")
        p.goto("http://127.0.0.1:8791/")
        p.wait_for_selector("#offline")
        p.wait_for_selector("pre")
        for theme in ["light","dark"]:
            p.click("#btn-settings")
            p.select_option("#theme",theme)
            p.select_option("#font","130%" if theme=="dark" else "100%")
            p.click("#btn-close-settings")
            p.evaluate('document.querySelector("#chat").scrollTop=0')
            for name in ["chat","teclado"]:
                p.set_viewport_size(dict(width=width,height=height if name=="chat" else height-310))
                if name=="teclado":
                    p.focus("#input")
                for selector in ["#input","#btn-send","#attach","#mode","#btn-settings"]:
                    rect=p.locator(selector).bounding_box()
                    assert rect and rect["x"]>=0 and rect["x"]+rect["width"]<=width+1 and rect["y"]+rect["height"]<=p.viewport_size["height"]+1,(width,theme,name,selector,rect)
                assert p.evaluate("document.body.scrollWidth<=innerWidth"),(width,theme,name)
                p.screenshot(path=out/f"{width}-{theme}-{name}.png")
            p.set_viewport_size(dict(width=width,height=height))
        assert not errors,errors
        p.close()
    b.close()
    print('16 capturas. Teclado simulado por redução da área útil.')

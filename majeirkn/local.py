"""Ferramentas determinísticas e pesquisa somente em arquivos escolhidos."""
from datetime import datetime
from decimal import Decimal
import hashlib
import operator
from pathlib import Path
import re
import shutil
import subprocess


def tool(cmd, args):
    if cmd == "/hora":
        return "Relógio local · " + datetime.now().astimezone().isoformat(timespec="seconds")
    def number(text):
        if not re.fullmatch(r"-?\d{1,12}([.,]\d{1,8})?",text):
            raise ValueError("Número inválido")
        return Decimal(text.replace(",","."))
    x, op, y = args.split()
    if cmd == "/juros":
        principal,rate,periods = map(number,(x, op, y))
        if not (0<principal and 0<=rate<=100 and 1<=periods<=600 and periods==int(periods)):
            raise ValueError("Confira capital, taxa percentual e períodos.")
        total = principal * (1+rate/100)**int(periods)
        if total>10**12:
            raise ValueError("Resultado acima do limite.")
        return f"Calculadora local · Rendimento R$ {total-principal:.2f} · Montante R$ {total:.2f}".replace(".",",")
    if cmd == "/calc":
        fn = {"+":operator.add, "-":operator.sub, "*":operator.mul, "/":operator.truediv}.get(op)
        if not fn or (op=="/" and not number(y)):
            raise ValueError("Operação inválida")
        value = fn(number(x),number(y))
        if abs(value)>2**53-1:
            raise ValueError("Resultado fora dos limites.")
        return f"Calculadora local · {value}"
    for units in (dict(km=1000000,m=1000,cm=10,mm=1),dict(kg=1000000,g=1000,mg=1),dict(h=3600,min=60,s=1)):
        if op in units and y in units:
            return f"Conversor local · {number(x)*units[op]/units[y]} {y}"
    raise ValueError("Unidades incompatíveis.")


def extract(path, ocr=False):
    path = path.expanduser().resolve(strict=True)
    if not path.is_file() or not 0 < path.stat().st_size <= 8*1024*1024:
        raise ValueError("Escolha arquivo regular de até 8 MiB.")
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda:stream.read(65536),b""):
            digest.update(block)
    version = digest.hexdigest()
    def run(program,*args):
        if not shutil.which(program):
            raise ValueError(f"Instale {program} localmente.")
        return subprocess.check_output([program,*args],timeout=25,stderr=subprocess.DEVNULL).decode("utf8")
    suffix = path.suffix.lower()
    if ocr:
        if suffix not in {".png",".jpg",".jpeg"}:
            raise ValueError("OCR local aceita PNG ou JPEG.")
        yield from split(path.name,version,"imagem",run("tesseract",path,"stdout"))
    elif suffix==".pdf":
        match=re.search(r"Pages:\s*(\d+)",run("pdfinfo",path))
        if not match or not 0<int(match[1])<=60:
            raise ValueError("PDF inválido ou acima de 60 páginas.")
        for page in range(1,int(match[1])+1):
            text=run("pdftotext","-f",str(page),"-l",str(page),path,"-")
            if not text.strip():
                print(f"Página {page} sem texto. Possível digitalização.")
            yield from split(path.name,version,f"página {page}",text)
    elif suffix in {".txt",".md",".py",".kt",".java",".js",".ts",".json",".csv",".c",".cpp",".rs",".sh",".html",".css"}:
        with path.open(encoding="utf-8-sig") as stream:
            for n,line in enumerate(stream,1):
                if "\0" in line:
                    raise ValueError("Arquivo binário.")
                yield from split(path.name,version,f"linha {n}",line)
    else:
        raise ValueError("Tipo não suportado.")


def split(name,version,position,text):
    for start in range(0,len(text),700):
        part=text[start:start+700].strip()
        if part:
            yield (name,version,position,part)


def rank(chunks, query):
    def words(text):
        return set(re.findall(r"\w{3,}",text.casefold()))-{"qual","que","dos","das","para","uma","com"}
    q=words(query)
    hits=[]
    for name,version,pos,text in chunks:
        score=len(q & words(text))+3*len(q & words(Path(name).stem))
        if score:
            hits.append((score,f"{name} ({pos}) {text}"))
    hits.sort(reverse=True)
    return [x for score,x in hits[:3] if score>=hits[0][0]*.65]

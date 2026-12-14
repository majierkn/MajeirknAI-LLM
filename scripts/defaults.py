"""Gera apenas os padrões públicos da interface, sem caminhos ou preferências privadas."""
import json
from pathlib import Path

root = Path(__file__).resolve().parents[1]
ui = root / 'majeirkn/ui'
config = json.loads((root / 'config.json').read_text())
public = {k: config[k] for k in ('system_prompt','context_size','threads','temperature','top_p','top_k','min_p','repeat_penalty','max_tokens','batch_size','ubatch_size')}
public['modes'] = {
    'Geral': '',
    'Estudo': 'Explique em etapas e proponha como conferir o resultado.',
    'Programação': 'Adapte ao ambiente informado. Distinga código sugerido de código realmente testado.',
    'Escrita': 'Preserve fatos e valores. Ajuste o tom ao público.',
    'Documentos': 'Use apenas os trechos fornecidos. Aponte lacunas e divergências. Referencie os identificadores.'
}
(ui/'system.txt').write_text(public['system_prompt']+'\n')
data = json.dumps(public, ensure_ascii=False, indent=2)
(ui/'defaults.js').write_text('const defaults = '+data+';\n')
(ui/'defaults.json').write_text(data+'\n')

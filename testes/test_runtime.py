import unittest
import tempfile
from pathlib import Path
from unittest.mock import patch
from majeirkn.doctor import integrity
from majeirkn.server import find_llama_server
import main


class Runtime(unittest.TestCase):
    def test_invalid(self):
        with tempfile.TemporaryDirectory() as d:
            p = Path(d, 'Qwen3.5-2B-Q4_K_M.gguf')
            self.assertIn('ausente', integrity(p))
            p.write_bytes(b'GGUF')
            self.assertIn('SHA', integrity(p))

    def test_build(self):
        with tempfile.TemporaryDirectory() as d, patch.dict('os.environ', LLAMA_BUILD_DIR=d, LLAMA_SERVER=''):
            p = Path(d, 'current/bin/llama-server')
            p.parent.mkdir(parents=True)
            p.touch(mode=0o700)
            self.assertEqual(find_llama_server(), p)

    @patch('main.run_web', return_value=0)
    @patch('main.SessionStore')
    @patch('main.ChatClient')
    @patch('main.config_mod.resolve_model_path', return_value=Path('absent.gguf'))
    def test_attach(self, path, client, store, web):
        self.assertEqual(main.main(['--web', '--attach']), 0)
        store.assert_not_called()
        client.return_value.health.return_value = False
        self.assertEqual(main.main(['--web', '--attach']), 1)

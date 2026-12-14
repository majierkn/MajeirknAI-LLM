from unittest import TestCase
from tempfile import TemporaryDirectory
from pathlib import Path
from majeirkn.history import SessionStore, read_exchange


class Exchange(TestCase):
    def test_roundtrip(self):
        with TemporaryDirectory() as d:
            store = SessionStore(Path(d))
            chat = store.create('ação')
            chat.messages = [dict(role='user',content='é')]
            path = store.export(chat,Path(d,'out.json'),'json')
            self.assertEqual(read_exchange(path),[(chat.title,chat.messages)])
            path.write_text(path.read_text().replace('"user"', '"system"'))
            with self.assertRaises(ValueError):
                read_exchange(path)

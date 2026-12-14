import unittest
import json
from pathlib import Path
from majeirkn.context import select, ServerError


class Budget(unittest.TestCase):
    def test_examples(self):
        for budget,rows,expected in json.loads(Path(__file__).with_name('context.json').read_text()):
            data = [dict(role=r[0],content=r[1],status=r[2] if len(r)>2 else 'done') for r in rows]
            try:
                selected = select(dict(role='system',content='s'),data,budget,lambda ms:sum(len(m['content']) for m in ms))[0]
                actual = [m['content'] for m in selected]
            except ServerError:
                actual = None
            self.assertEqual(expected, actual)

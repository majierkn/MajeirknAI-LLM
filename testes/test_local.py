import tempfile
import unittest
from pathlib import Path
from majeirkn.local import tool, extract, rank


class Local(unittest.TestCase):
    def test_tools(self):
        self.assertIn("102,50 · Montante R$ 1102,50",tool("/juros","1000 5 2"))
        self.assertIn("14",tool("/calc","7 * 2"))
        self.assertIn("2000",tool("/converter","2 km m"))
        for value in ("1 / 0","2 ** 999","1 + eval()","1 + 999999999999999999"):
            with self.assertRaises(ValueError):
                tool("/calc", value)

    def test_docs(self):
        with tempfile.TemporaryDirectory() as d:
            parts=[]
            for name,date in (("Aurora",12),("Bravo",21)):
                path=Path(d,name+".txt")
                path.write_text(f"Data dia {date}")
                parts.extend(extract(path))
            self.assertEqual(rank(parts,"Data de Aurora?"),["Aurora.txt (linha 1) Data dia 12"])
            self.assertEqual(rank(parts,"Preço?"),[])
            self.assertEqual(rank(parts[1:],"Aurora"),[])

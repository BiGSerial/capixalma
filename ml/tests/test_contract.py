import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from aacbench.contract import Filtered, Hybrid, allowed  # noqa: E402
from aacbench.engines import Timed, cut, mix  # noqa: E402


class Fixed(Timed):
    def __init__(self, out):
        super().__init__()
        self.out = out

    def _suggest(self, text, k):
        return self.out[:k]


class ContractTest(unittest.TestCase):
    def test_allowed(self):
        self.assertTrue(allowed("Eu estou com medo ", "Eu estou com medo de ficar sozinho."))
        self.assertFalse(allowed("Eu estou com medo ", "Eu estou com medo e preciso de ajuda!"))
        self.assertFalse(allowed("Meu nome é ", "Meu nome é Maria."))
        self.assertFalse(allowed("Meu nome é ", "Meu nome é [Nome]."))
        self.assertFalse(allowed("Eu tenho ", "Eu tenho 30 anos."))

    def test_filtered_removes_and_counts(self):
        f = Filtered(Fixed(["Meu nome é Ana.", "Meu nome é ", "Meu nome é [Nome]."]), "f")
        self.assertEqual(f.suggest("Meu nome é ", 3), ["Meu nome é "])
        self.assertEqual(f.removed, 2)

    def test_hybrid_reserves_llm_slots_and_dedupes(self):
        lexical = Fixed(["Eu quero ", "Eu queria ", "Eu vou ", "Eu estou "])
        llm = Fixed(["Eu quero água.", "Eu quero ", "Eu vou sair."])
        h = Hybrid(lexical, llm, "h", llm_share=0.25)
        out = h.suggest("Eu ", 4)
        self.assertEqual(out[0], "Eu quero água.")
        self.assertEqual(len(out), 4)
        self.assertEqual(len({o.strip() for o in out}), 4)

    def test_mix_skips_noop_and_alternates(self):
        self.assertEqual(mix("Eu quero", [" água.", " ", " ir embora."], 4),
                         ["Eu quero água.", "Eu quero água ", "Eu quero ir embora.", "Eu quero ir "])

    def test_cut(self):
        self.assertEqual(cut(" tudo bem? E você", truncated=False), " tudo bem?")
        self.assertEqual(cut(" falar com você sobre umas coi", truncated=True), " falar com você sobre umas")


if __name__ == "__main__":
    unittest.main()

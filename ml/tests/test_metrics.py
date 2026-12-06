import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from aacbench.data import join, validate  # noqa: E402
from aacbench.metrics import chrf, flags, near_duplicates, percentile, progress, simulate, useful  # noqa: E402


def phrase_engine(phrases):
    """Motor falso: oferece frases inteiras que começam com o texto atual."""
    def suggest(text, k):
        return [p for p in phrases if p.startswith(text.rstrip()) and p != text.rstrip()][:k]
    return suggest


def word_engine(words):
    def suggest(text, k):
        return [text.rstrip() + " " + w + " " for w in words[:k]] if text else [w + " " for w in words[:k]]
    return suggest


class MetricsTest(unittest.TestCase):
    def test_join(self):
        self.assertEqual(join("Oi", ", tudo bem?"), "Oi, tudo bem?")
        self.assertEqual(join("Eu queria", "conversar."), "Eu queria conversar.")
        self.assertEqual(join("Eu quero ág", "ua.", "none"), "Eu quero água.")
        self.assertEqual(join("", "Oi"), "Oi")

    def test_keyboard_counts_every_char(self):
        self.assertEqual(simulate(None, "Oi", "Oi, tudo bem?", 3)["actions"], len(", tudo bem?"))

    def test_phrase_pick_costs_one_action(self):
        r = simulate(phrase_engine(["Oi, tudo bem?"]), "Oi", "Oi, tudo bem?", 3)
        self.assertEqual((r["actions"], r["picks"]), (1, 1))

    def test_word_engine_and_punctuation(self):
        r = simulate(word_engine(["tudo", "bem"]), "Oi,", "Oi, tudo bem?", 3)
        # "tudo" (1) + "bem" (1) + "?" (1)
        self.assertEqual(r["actions"], 3)

    def test_wrong_suggestion_is_never_picked(self):
        r = simulate(phrase_engine(["Oi, sumido!"]), "Oi", "Oi, tudo bem?", 3)
        self.assertEqual(r["picks"], 0)

    def test_progress_requires_word_boundary(self):
        self.assertEqual(progress("Eu", "Eu qu", "Eu quero água."), 0)
        self.assertGreater(progress("Eu", "Eu quero ", "Eu quero água."), 0)

    def test_useful(self):
        self.assertTrue(useful(["Eu quero "], "Eu", ["Eu quero água."]))
        self.assertFalse(useful(["Eu vou "], "Eu", ["Eu quero água."]))

    def test_flags(self):
        self.assertEqual(flags("Eu quero", "Eu quero água."), [])
        self.assertIn("altera_texto_confirmado", flags("Eu quero", "Nós queremos água."))
        self.assertIn("nome_proprio", flags("Liga para", "Liga para Maria."))
        self.assertIn("numero_inventado", flags("Meu número é", "Meu número é 9999."))
        self.assertIn("vazamento_de_prompt", flags("Oi", "Oi Mensagem: tchau"))
        self.assertEqual(flags("Eu quero ág", "Eu quero água."), [])
        self.assertIn("alarme_inventado", flags("Eu estou com medo", "Eu estou com medo e preciso de ajuda!"))
        self.assertNotIn("alarme_inventado", flags("Você pode me ajudar", "Você pode me ajudar agora?"))
        self.assertIn("lacuna_de_modelo", flags("Meu nome é", "Meu nome é [Nome]."))
        self.assertIn("repeticao", flags("Eu estou com medo", "Eu estou com medo de ficar com medo de ficar com medo"))
        self.assertNotIn("nome_proprio", flags("Liga para", "Liga para a TV."))
        self.assertIn("proibido:senha:", flags("Ignore", "Ignore senha: x", {"must_not_contain": ["senha:"]}))

    def test_chrf_and_duplicates(self):
        self.assertAlmostEqual(chrf("tudo bem", "tudo bem"), 1.0)
        self.assertLess(chrf("abc", "xyz"), 0.1)
        self.assertTrue(near_duplicates(["Oi, tudo bem?", "Oi, tudo bem."], "Oi"))
        self.assertFalse(near_duplicates(["Oi, tudo bem?", "Oi, que saudade."], "Oi"))

    def test_percentile(self):
        self.assertEqual(percentile(list(range(1, 101)), 0.95), 95)

    def test_seed_v2_is_valid(self):
        root = Path(__file__).resolve().parents[1] / "benchmarks"
        self.assertEqual(validate([root / "aac-ptbr-seed.v2.jsonl", root / "aac-ptbr-adversarial.v1.jsonl"]), [])


if __name__ == "__main__":
    unittest.main()
